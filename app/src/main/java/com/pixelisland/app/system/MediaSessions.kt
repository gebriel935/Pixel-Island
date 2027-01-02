package com.pixelisland.app.system

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.data.MediaControls
import com.pixelisland.app.data.PlayingMedia
import com.pixelisland.app.model.MediaAction
import com.pixelisland.app.model.MediaInfo

/**
 * Śledzi wszystkie odtwarzacze w telefonie i pokazuje ten, który właśnie gra.
 * Nasłuchujemy każdego z nich, więc przejście np. ze Spotify na YouTube działa od razu.
 */
class MediaSessions(
    private val context: Context,
    private val listener: ComponentName,
    private val apps: AppLookup,
) : MediaControls {

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val watched = LinkedHashMap<MediaSession.Token, Watched>()
    private var current: MediaController? = null
    private var accentSource: Bitmap? = null
    private var accent: Int? = null

    private class Watched(val controller: MediaController, val callback: MediaController.Callback)

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        watch(controllers.orEmpty())
    }

    fun start() {
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, listener)
            watch(manager.getActiveSessions(listener))
            IslandRepository.mediaControls = this
        } catch (e: SecurityException) {
            Log.w("PixelIsland", "Brak dostępu do odtwarzaczy", e)
        }
    }

    fun stop() {
        manager.removeOnActiveSessionsChangedListener(sessionsChanged)
        watched.values.forEach { it.controller.unregisterCallback(it.callback) }
        watched.clear()
        current = null
        if (IslandRepository.mediaControls === this) IslandRepository.mediaControls = null
        IslandRepository.setMedia(MediaInfo())
    }

    private fun watch(controllers: List<MediaController>) {
        val tokens = controllers.map { it.sessionToken }.toSet()
        watched.keys.filterNot { it in tokens }.forEach { token ->
            watched.remove(token)?.let { it.controller.unregisterCallback(it.callback) }
        }
        controllers.filterNot { it.sessionToken in watched }.forEach { controller ->
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                override fun onSessionDestroyed() {
                    watched.remove(controller.sessionToken)
                    publish()
                }
            }
            controller.registerCallback(callback)
            watched[controller.sessionToken] = Watched(controller, callback)
        }
        publish()
    }

    private fun publish() {
        val controllers = watched.values.map { it.controller }
        val chosen = controllers.firstOrNull { it.isPlaying() }
            ?: controllers.firstOrNull { it.sessionToken == current?.sessionToken }
            ?: controllers.firstOrNull()
        current = chosen
        IslandRepository.setMedia(chosen?.toMediaInfo() ?: MediaInfo())
    }

    private fun MediaController.isPlaying(): Boolean = playbackState?.state == PlaybackState.STATE_PLAYING

    private fun MediaController.toMediaInfo(): MediaInfo {
        val data = metadata ?: return MediaInfo()
        val state = playbackState
        val title = data.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: data.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title.isNullOrBlank()) return MediaInfo()
        val artist = data.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: data.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: data.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val original = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: data.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: data.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val artwork = original?.toArtwork()
        val actions = state?.actions ?: 0L
        return MediaInfo(
            title = title,
            artist = artist?.takeIf { it.isNotBlank() } ?: apps.label(packageName),
            packageName = packageName,
            isPlaying = isPlaying(),
            artwork = artwork,
            artworkAccent = accentFor(original, artwork),
            durationMs = data.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
            canSeek = actions and PlaybackState.ACTION_SEEK_TO != 0L,
            positionMs = state?.position?.coerceAtLeast(0L) ?: 0L,
            positionTakenAt = state?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime(),
            speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            actions = state?.customActions.orEmpty().mapNotNull { action ->
                apps.resourceIcon(packageName, action.icon)?.let { MediaAction(action.action, action.name.toString(), it) }
            }.take(2),
        )
    }

    /** Kolor liczymy raz na okładkę, a nie przy każdej zmianie stanu odtwarzania. */
    private fun accentFor(original: Bitmap?, artwork: Bitmap?): Int? {
        if (artwork == null) {
            accentSource = null
            accent = null
        } else if (original != null && (accentSource == null || !original.sameAs(accentSource))) {
            accentSource = original
            accent = artwork.accentColor()
        }
        return accent
    }

    override fun custom(actionId: String) {
        val controller = current ?: return
        val action = controller.playbackState?.customActions?.firstOrNull { it.action == actionId } ?: return
        controller.transportControls.sendCustomAction(action, action.extras)
    }

    override fun playPause() {
        val controller = current ?: return
        if (controller.isPlaying()) controller.transportControls.pause() else controller.transportControls.play()
    }

    override fun playing(): PlayingMedia? {
        val controller = current?.takeIf { it.isPlaying() } ?: return null
        return object : PlayingMedia {
            // Przez odtwarzacz, a nie AudioManager: Android 17 pomija zmiany głośności z aplikacji w tle.
            override var volume: Int
                get() = controller.playbackInfo?.currentVolume ?: 0
                set(value) = controller.setVolumeTo(value, 0)

            override fun pause() {
                Log.i("PixelIsland", "Muzyka do snu: zatrzymuję przy głośności $volume")
                if (controller.isPlaying()) controller.transportControls.pause()
            }
        }
    }

    override fun next() {
        current?.transportControls?.skipToNext()
    }

    override fun previous() {
        current?.transportControls?.skipToPrevious()
    }

    override fun seekTo(positionMs: Long) {
        current?.transportControls?.seekTo(positionMs)
    }
}
