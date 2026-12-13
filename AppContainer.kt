package com.pixelisland.app.core

import android.content.Context
import com.pixelisland.app.core.settings.SettingsRepository
import com.pixelisland.app.island.IslandController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Prosty kontener zależności (ręczne DI). Nowe moduły – np. obsługa powiadomień
 * czy muzyki – dopisuj tutaj i pobieraj przez `(application as PixelIslandApp).container`.
 */
class AppContainer(context: Context) {

    val settingsRepository = SettingsRepository(context)

    /** Stan wyspy i rejestr jej treści; współdzielony przez UI i usługę. */
    val islandController = IslandController()

    private val _serviceConnected = MutableStateFlow(false)

    /** `true`, gdy usługa dostępności jest włączona w systemie i połączona z aplikacją. */
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    fun setServiceConnected(connected: Boolean) {
        _serviceConnected.value = connected
    }
}
