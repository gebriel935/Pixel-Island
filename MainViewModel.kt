package com.pixelisland.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pixelisland.app.core.AppContainer
import com.pixelisland.app.core.settings.IslandSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Stan ekranu ustawień. */
data class MainUiState(
    val settings: IslandSettings = IslandSettings(),
    /** Usługa dostępności jest włączona w systemie i połączona z aplikacją. */
    val serviceConnected: Boolean = false,
    /** Wyspa jest aktualnie rozwinięta. */
    val islandExpanded: Boolean = false,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {

    val uiState: StateFlow<MainUiState> = combine(
        container.settingsRepository.settings,
        container.serviceConnected,
        container.islandController.expanded,
    ) { settings, connected, expanded ->
        MainUiState(
            settings = settings,
            serviceConnected = connected,
            islandExpanded = expanded,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(),
    )

    fun setIslandVisible(visible: Boolean) {
        viewModelScope.launch { container.settingsRepository.setEnabled(visible) }
    }

    fun toggleExpanded() {
        container.islandController.toggle()
    }

    fun setCollapsedWidth(valueDp: Int) {
        viewModelScope.launch { container.settingsRepository.setCollapsedWidthDp(valueDp) }
    }

    fun setCollapsedHeight(valueDp: Int) {
        viewModelScope.launch { container.settingsRepository.setCollapsedHeightDp(valueDp) }
    }

    fun setVerticalOffset(valueDp: Int) {
        viewModelScope.launch { container.settingsRepository.setVerticalOffsetDp(valueDp) }
    }

    fun resetAppearance() {
        viewModelScope.launch { container.settingsRepository.resetAppearance() }
    }
}
