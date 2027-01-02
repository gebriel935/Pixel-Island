package com.pixelisland.app.data

import android.os.SystemClock
import com.pixelisland.app.model.MediaInfo

/** Sterowanie odtwarzaczem; podpina je usługa nasłuchująca powiadomień. */
interface MediaControls {
    fun playPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun custom(actionId: String)
}

/** Muzyka. */
internal class MediaPart(private val store: IslandStore) {

    var controls: MediaControls? = null

    fun set(info: MediaInfo) = store.update { it.copy(media = if (it.options.media) info else MediaInfo()) }

    fun seekTo(positionMs: Long) {
        store.update {
            it.copy(
                media = it.media.copy(
                    positionMs = positionMs,
                    positionTakenAt = SystemClock.elapsedRealtime(),
                ),
            )
        }
        controls?.seekTo(positionMs)
    }
}
