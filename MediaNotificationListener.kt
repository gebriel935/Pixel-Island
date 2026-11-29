package com.pixelisland.app

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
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
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = manager
            val componentName = ComponentName(this, MediaNotificationListener::class.java)
            manager.addOnActiveSessionsChangedListener(sessionListener, componentName)
            attachToBestController(manager.getActiveSessions(componentName))
        } catch (_: SecurityException) {
            // Uprawnienie Notification Listener nie zostało jeszcze włączone przez użytkownika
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

        // Ignoruj powiadomienia własne, trwające usługi systemowe oraz powiadomienia grupowe
        if (notificationSbn.packageName == packageName) return
        if (notificationSbn.isOngoing) return

        val notification = notificationSbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        // Ignoruj powiadomienia czysto multimedialne (są już obsługiwane przez MediaSession)
        val category = notification.category
        if (category == Notification.CATEGORY_TRANSPORT ||
            category == Notification.CATEGORY_SERVICE
        ) {
            return
        }

        val extras = notification.extras ?: return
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
    }
}
