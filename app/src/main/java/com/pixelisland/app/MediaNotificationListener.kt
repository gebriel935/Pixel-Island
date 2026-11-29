package com.pixelisland.app

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MediaNotificationListener : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private var cachedArtKey: String = ""
    private var cachedArtBitmap: Bitmap? = null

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
            refreshSessionsFromManager()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        IslandStateRepository.onRefreshMediaRequested = {
            refreshSessionsFromManager()
        }
        try {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = manager
            val componentName = ComponentName(this, MediaNotificationListener::class.java)
            manager.addOnActiveSessionsChangedListener(sessionListener, componentName)
            attachToBestController(manager.getActiveSessions(componentName))
        } catch (_: SecurityException) {
            // Uprawnienie Notification Listener nie zostało jeszcze włączone przez użytkownika
        } catch (_: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (IslandStateRepository.onRefreshMediaRequested != null) {
            IslandStateRepository.onRefreshMediaRequested = null
        }
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
        } catch (_: Exception) {
        }
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
    }

    private fun refreshSessionsFromManager() {
        try {
            val manager = mediaSessionManager
                ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
                ?: return
            val componentName = ComponentName(this, MediaNotificationListener::class.java)
            attachToBestController(manager.getActiveSessions(componentName))
        } catch (_: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val notificationSbn = sbn ?: return

        // Ignoruj powiadomienia własne, trwające usługi systemowe oraz powiadomienia grupowe
        if (notificationSbn.packageName == packageName) return
        if (notificationSbn.isOngoing) return

        val notification = notificationSbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        // Ignoruj powiadomienia czysto multimedialne (są już obsługiwane przez MediaSession)
        val category = notification.category
        if (category == Notification.CATEGORY_TRANSPORT ||
            category == Notification.CATEGORY_SERVICE ||
            category == Notification.CATEGORY_PROGRESS
        ) {
            return
        }

        val extras = notification.extras ?: return
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            return
        }

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            )?.toString().orEmpty()

        if (rawTitle.isBlank() && rawText.isBlank()) return

        val resolvedAppName = try {
            val appInfo = packageManager.getApplicationInfo(notificationSbn.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            notificationSbn.packageName.substringAfterLast('.')
        }

        IslandStateRepository.postIslandNotification(
            IslandNotificationInfo(
                key = notificationSbn.key,
                appName = resolvedAppName,
                packageName = notificationSbn.packageName,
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

    private fun attachToBestController(controllers: List<MediaController>?) {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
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
        runCatching { chosen.registerCallback(controllerCallback) }
        bindTransportActions()
        publishCurrentMediaState()
    }

    private fun bindTransportActions() {
        IslandStateRepository.onPlayPauseCommand = {
            val controller = activeController
            if (controller != null) {
                val state = controller.playbackState?.state
                if (state == PlaybackState.STATE_PLAYING) {
                    controller.transportControls.pause()
                } else {
                    controller.transportControls.play()
                }
            } else {
                refreshSessionsFromManager()
            }
        }
        IslandStateRepository.onNextCommand = {
            activeController?.transportControls?.skipToNext()
        }
        IslandStateRepository.onPreviousCommand = {
            activeController?.transportControls?.skipToPrevious()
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
        val duration = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)

        val rawPosition = (playbackState?.position ?: 0L).coerceAtLeast(0L)
        val lastUpdateRealtime = playbackState?.lastPositionUpdateTime?.takeIf { it > 0L }
            ?: SystemClock.elapsedRealtime()
        val speed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1.0f

        val artCacheKey = "$pkg|$title|$artist|$album"
        val rawBitmap: Bitmap? = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val scaledArt: Bitmap? = when {
            rawBitmap == null -> {
                cachedArtKey = ""
                cachedArtBitmap = null
                null
            }
            artCacheKey == cachedArtKey && cachedArtBitmap != null -> cachedArtBitmap
            else -> {
                val created = if (rawBitmap.width > 160 || rawBitmap.height > 160) {
                    runCatching { Bitmap.createScaledBitmap(rawBitmap, 160, 160, true) }
                        .getOrDefault(rawBitmap)
                } else {
                    rawBitmap
                }
                cachedArtKey = artCacheKey
                cachedArtBitmap = created
                created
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
                durationMs = duration,
                positionMs = rawPosition,
                basePositionMs = rawPosition,
                lastPositionUpdateElapsedRealtimeMs = lastUpdateRealtime,
                playbackSpeed = speed
            )
        )
    }

    companion object {
        const val SPOTIFY_PACKAGE = "com.spotify.music"
    }
}
