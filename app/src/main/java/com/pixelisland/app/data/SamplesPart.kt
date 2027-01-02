package com.pixelisland.app.data

import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.NavigationInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Podgląd na wyspie: przykładowe dane, które same znikają. */
internal class SamplesPart(private val store: IslandStore, private val live: LivePart) {

    private var clearJob: Job? = null

    fun load() {
        clearJob?.cancel()
    }

    fun show(sample: IslandState) {
        clearJob?.cancel()
        clear()
        live.showSample(sample.live)
        store.update {
            it.copy(
                expanded = false,
                panel = null,
                media = if (sample.media.isActive) sample.media else it.media,
                call = if (sample.call.isActive) sample.call else it.call,
                navigation = if (sample.navigation.isActive) sample.navigation else it.navigation,
                notification = sample.notification ?: it.notification,
            )
        }
        sample.popup?.let { store.showPopup(it, 5_000L) }
        clearJob = store.scope.launch {
            delay(DURATION_MS)
            clear()
        }
    }

    fun showPopup(popup: IslandPopup) {
        store.collapse()
        store.showPopup(popup, 4_000L)
    }

    private fun clear() {
        live.clearSamples()
        store.update {
            it.copy(
                media = if (it.media.isSample) MediaInfo() else it.media,
                call = if (it.call.isSample) CallInfo() else it.call,
                navigation = if (it.navigation.isSample) NavigationInfo() else it.navigation,
                notification = it.notification?.takeUnless { shown -> shown.isSample },
            )
        }
    }

    private companion object {
        const val DURATION_MS = 9_000L
    }
}
