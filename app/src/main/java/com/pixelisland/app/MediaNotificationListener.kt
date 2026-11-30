package com.pixelisland.app

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MediaNotificationListener : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val sessionListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            attachToBestController(controllers)
        }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishCurrentMediaState()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishCurrentMediaState()
        }

        override fun onSessionDestroyed() {
            super.onSessionDestroyed()
            activeController = null
            IslandStateRepository.updateMedia(MediaInfo())
            refreshSessionsSafely()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshSessionsSafely()
    }

    private fun refreshSessionsSafely() {
        try {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = manager
            val componentName = ComponentName(this, MediaNotificationListener::class.java)
            manager.removeOnActiveSessionsChangedListener(sessionListener)
            manager.addOnActiveSessionsChangedListener(sessionListener, componentName)
            attachToBestController(manager.getActiveSessions(componentName))
        } catch (_: SecurityException) {
            // Uprawnienie Notification Listener nie zostało jeszcze włączone przez użytkownika
        } catch (_: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
        } catch (_: Exception) {
        }
        activeController?.unregisterCallback(controllerCallback)
        activeController = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val notificationSbn = sbn ?: return

        // Ignoruj powiadomienia własne aplikacji Pixel Island
        if (notificationSbn.packageName == packageName) return

        val notification = notificationSbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val pkg = notificationSbn.packageName
        val category = notification.category

        // 1. Sprawdź, czy powiadomienie dotyczy połączenia przychodzącego lub trwającej rozmowy
        if (isCallNotification(pkg, category, extras)) {
            handleCallNotification(notificationSbn, notification, extras)
            return
        }

        // 2. Sprawdź, czy powiadomienie pochodzi z nawigacji Google Maps (turn-by-turn)
        if (isNavigationNotification(pkg, category, notificationSbn.isOngoing)) {
            handleNavigationNotification(notificationSbn, notification, extras)
            return
        }

        // Dla zwykłych powiadomień ignoruj powiadomienia trwające (isOngoing) oraz usługi/transport
        // Nie odrzucaj automatycznie wszystkich powiadomień ongoing: część komunikatorów
        // może oznaczać swoje wiadomości jako trwające. Kategorie SERVICE/TRANSPORT
        // są filtrowane osobno poniżej.
        if (category == Notification.CATEGORY_TRANSPORT ||
            category == Notification.CATEGORY_SERVICE
        ) {
            return
        }

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            )?.toString().orEmpty()

        if (rawTitle.isBlank() && rawText.isBlank()) return

        val resolvedAppName = resolveAppLabel(pkg)

        IslandStateRepository.postIslandNotification(
            IslandNotificationInfo(
                key = notificationSbn.key,
                appName = resolvedAppName,
                packageName = pkg,
                title = rawTitle.ifBlank { resolvedAppName },
                text = rawText,
                timestamp = notificationSbn.postTime,
                contentIntent = notification.contentIntent,
                showPopup = true
            )
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        val removedKey = sbn?.key ?: return
        IslandStateRepository.onSystemNotificationRemoved(removedKey)
    }

    private fun isCallNotification(
        pkg: String,
        category: String?,
        extras: Bundle
    ): Boolean {
        if (category == Notification.CATEGORY_CALL) return true
        val template = extras.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        if (template.contains("CallStyle", ignoreCase = true)) return true
        if (extras.containsKey("android.callType")) return true
        return pkg in KNOWN_DIALER_PACKAGES && category != Notification.CATEGORY_MESSAGE
    }

    @Suppress("DEPRECATION")
    private fun handleCallNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle
    ) {
        val pkg = sbn.packageName
        val appName = resolveAppLabel(pkg)
        val rawCaller = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawSubtitle = (
            extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            )?.toString().orEmpty()

        // Android 12+ CallStyle przekazuje typ połączenia w "android.callType" (1 = INCOMING, 2 = ONGOING, 3 = SCREENING)
        val callType = extras.getInt("android.callType", -1)

        var answerIntent: PendingIntent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.answerIntent", PendingIntent::class.java)
        } else {
            extras.getParcelable("android.answerIntent")
        }

        var declineOrHangupIntent: PendingIntent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.declineIntent", PendingIntent::class.java)
                ?: extras.getParcelable("android.hangUpIntent", PendingIntent::class.java)
        } else {
            extras.getParcelable<PendingIntent>("android.declineIntent")
                ?: extras.getParcelable("android.hangUpIntent")
        }

        val actions = notification.actions.orEmpty()
        for (action in actions) {
            val title = action.title?.toString()?.lowercase().orEmpty()
            val intent = action.actionIntent ?: continue
            when {
                answerIntent == null && ANSWER_KEYWORDS.any { title.contains(it) } -> {
                    answerIntent = intent
                }
                declineOrHangupIntent == null && DECLINE_OR_END_KEYWORDS.any { title.contains(it) } -> {
                    declineOrHangupIntent = intent
                }
            }
        }

        // Fallback po indeksach akcji jeśli etykiety są nietypowe
        if (answerIntent == null && declineOrHangupIntent == null && actions.isNotEmpty()) {
            if (actions.size >= 2) {
                declineOrHangupIntent = actions[0].actionIntent
                answerIntent = actions[1].actionIntent
            } else {
                declineOrHangupIntent = actions[0].actionIntent
            }
        }

        val isIncoming = when (callType) {
            1, 3 -> true
            2 -> false
            else -> answerIntent != null || (
                notification.fullScreenIntent != null &&
                    !extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
                )
        }

        val status = if (isIncoming) IslandCallStatus.INCOMING else IslandCallStatus.ONGOING
        val initialDurationSec = if (!isIncoming && notification.`when` > 0L) {
            ((System.currentTimeMillis() - notification.`when`) / 1000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        IslandStateRepository.updateCallState(
            CallInfo(
                key = sbn.key,
                status = status,
                callerName = rawCaller.ifBlank { "Połączenie telefoniczne" },
                callerSubtitle = rawSubtitle.ifBlank {
                    if (isIncoming) "Połączenie przychodzące • $appName" else "Trwająca rozmowa • $appName"
                },
                appName = appName,
                packageName = pkg,
                durationSeconds = initialDurationSec,
                contentIntent = notification.contentIntent ?: notification.fullScreenIntent,
                answerIntent = answerIntent,
                declineOrHangupIntent = declineOrHangupIntent,
                isSimulation = false
            )
        )
    }

    private fun isNavigationNotification(
        pkg: String,
        category: String?,
        isOngoing: Boolean
    ): Boolean {
        if (category == Notification.CATEGORY_NAVIGATION) return true
        return pkg == GOOGLE_MAPS_PACKAGE && isOngoing
    }

    private fun handleNavigationNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle
    ) {
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = (
            extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            )?.toString().orEmpty()
        val rawSubText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        if (rawTitle.isBlank() && rawText.isBlank()) return

        // W Google Maps EXTRA_TITLE zawiera zazwyczaj dystans lub nazwę ulicy/manewr,
        // a EXTRA_TEXT uzupełnia drugi z tych parametrów.
        val looksLikeDistanceFirst = rawTitle.length <= 14 && rawTitle.any { it.isDigit() }
        val distanceToTurn = if (looksLikeDistanceFirst) {
            rawTitle
        } else {
            rawText.takeIf { it.length <= 24 }.orEmpty()
        }
        val instruction = if (looksLikeDistanceFirst && rawText.isNotBlank()) {
            rawText
        } else {
            rawTitle.ifBlank { rawText }
        }

        val largeIconBitmap = extractNotificationLargeIconBitmap(notification)

        IslandStateRepository.updateNavigation(
            NavigationInfo(
                key = sbn.key,
                isActive = true,
                instruction = instruction,
                distanceToTurn = distanceToTurn.ifBlank { "Nawigacja" },
                etaSummary = rawSubText.ifBlank {
                    if (!looksLikeDistanceFirst && rawText.length > 24) rawText else "Google Maps • Trasa aktywna"
                },
                packageName = sbn.packageName,
                maneuverIcon = largeIconBitmap,
                contentIntent = notification.contentIntent,
                showTurnPopup = false
            )
        )
    }

    private fun extractNotificationLargeIconBitmap(notification: Notification): Bitmap? {
        return try {
            val icon: Icon = notification.getLargeIcon() ?: return null
            val drawable: Drawable = icon.loadDrawable(this) ?: return null
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                Bitmap.createScaledBitmap(drawable.bitmap, 96, 96, true)
            } else {
                val width = drawable.intrinsicWidth.coerceAtLeast(64).coerceAtMost(128)
                val height = drawable.intrinsicHeight.coerceAtLeast(64).coerceAtMost(128)
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }
    }

    private fun attachToBestController(controllers: List<MediaController>?) {
        activeController?.unregisterCallback(controllerCallback)
        if (controllers.isNullOrEmpty()) {
            activeController = null
            IslandStateRepository.updateMedia(MediaInfo())
            return
        }

        // Priorytetyzuj aktywnie odtwarzającego Spotify, następnie dowolny odtwarzający kontroler
        val chosen = controllers.firstOrNull {
            it.packageName == SPOTIFY_PACKAGE &&
                it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.packageName == SPOTIFY_PACKAGE
        } ?: controllers.first()

        activeController = chosen
        chosen.registerCallback(controllerCallback)
        bindTransportActions(chosen)
        publishCurrentMediaState()
    }

    private fun bindTransportActions(controller: MediaController) {
        IslandStateRepository.onPlayPauseCommand = {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
        }
        IslandStateRepository.onNextCommand = {
            controller.transportControls.skipToNext()
        }
        IslandStateRepository.onPreviousCommand = {
            controller.transportControls.skipToPrevious()
        }
        IslandStateRepository.onSeekToCommand = { targetPositionMs ->
            controller.transportControls.seekTo(targetPositionMs)
        }
    }

    private fun publishCurrentMediaState() {
        val controller = activeController ?: run {
            IslandStateRepository.updateMedia(MediaInfo())
            return
        }

        val metadata = controller.metadata
        val playbackState = controller.playbackState
        val isPlaying = playbackState?.state == PlaybackState.STATE_PLAYING
        val pkg = controller.packageName
        val isSpotify = pkg.contains("spotify", ignoreCase = true)

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val position = playbackState?.position ?: 0L

        val rawBitmap: Bitmap? = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val scaledArt = rawBitmap?.let { bmp ->
            if (bmp.width > 160 || bmp.height > 160) {
                Bitmap.createScaledBitmap(bmp, 160, 160, true)
            } else {
                bmp
            }
        }

        val fallbackSource = if (isSpotify) "Spotify" else pkg.substringAfterLast('.')

        IslandStateRepository.updateMedia(
            MediaInfo(
                isPlaying = isPlaying,
                title = title.ifBlank { if (isSpotify) "Spotify" else "Odtwarzacz multimedialny" },
                artist = artist.ifBlank { fallbackSource },
                album = album,
                packageName = pkg,
                isSpotify = isSpotify,
                albumArt = scaledArt,
                durationMs = duration.coerceAtLeast(0L),
                positionMs = position.coerceAtLeast(0L)
            )
        )
    }

    companion object {
        const val SPOTIFY_PACKAGE = "com.spotify.music"
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

        private val KNOWN_DIALER_PACKAGES = setOf(
            "com.google.android.dialer",
            "com.android.dialer",
            "com.android.incallui",
            "com.android.server.telecom"
        )

        private val ANSWER_KEYWORDS = listOf(
            "odbierz", "answer", "accept", "akceptuj", "połącz"
        )

        private val DECLINE_OR_END_KEYWORDS = listOf(
            "odrzuć", "decline", "reject", "rozłącz", "zakończ", "hang up", "end", "ignoruj"
        )
    }
}
