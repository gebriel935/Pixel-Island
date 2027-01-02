package com.pixelisland.app.data

import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Wspólny stan, na którym pracują wszystkie części repozytorium, oraz to, czego potrzebuje każda z nich:
 * otwieranie i zamykanie wyspy oraz krótkie komunikaty. Wszystko działa na głównym wątku.
 */
internal class IslandStore {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val state = MutableStateFlow(IslandState())
    val current: IslandState get() = state.value

    lateinit var preferences: IslandPreferences
        private set
    val isLoaded: Boolean get() = ::preferences.isInitialized

    private var popupJob: Job? = null

    fun load(saved: IslandPreferences) {
        popupJob?.cancel()
        preferences = saved
        state.value = IslandState(appearance = saved.loadAppearance(), options = saved.loadOptions())
    }

    inline fun update(change: (IslandState) -> IslandState) = state.update(change)

    fun expand(panel: IslandPanel?) =
        update { it.copy(expanded = true, panel = panel, popup = null, replying = false, snoozing = false) }

    fun collapse() = update { it.copy(expanded = false, panel = null, replying = false, snoozing = false) }

    fun showPopup(popup: IslandPopup, durationMs: Long) {
        popupJob?.cancel()
        update { it.copy(popup = popup) }
        popupJob = scope.launch {
            delay(durationMs)
            update { it.copy(popup = null) }
        }
    }

    fun dismissPopup() {
        popupJob?.cancel()
        update { it.copy(popup = null) }
    }
}
