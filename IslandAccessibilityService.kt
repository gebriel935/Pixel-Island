package com.pixelisland.app.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.pixelisland.app.PixelIslandApp
import com.pixelisland.app.core.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Gospodarz wyspy. Android pozwala rysować nad paskiem stanu (czyli tam, gdzie jest aparat)
 * wyłącznie oknom typu TYPE_ACCESSIBILITY_OVERLAY, które mogą tworzyć usługi dostępności.
 * Zwykła nakładka "Wyświetlanie nad innymi aplikacjami" leży pod paskiem stanu i nie
 * dostaje w jego obszarze dotyku.
 *
 * Usługa nie nasłuchuje zdarzeń i nie czyta treści ekranu (zob. accessibility_service_config.xml).
 * Użytkownik włącza ją ręcznie w ustawieniach systemu; Android sam uruchamia ją po restarcie.
 */
class IslandAccessibilityService : AccessibilityService() {

    private var container: AppContainer? = null
    private var overlay: IslandOverlay? = null
    private var scope: CoroutineScope? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        teardown()

        val appContainer = (application as PixelIslandApp).container
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val newOverlay = IslandOverlay(
            context = this,
            windowManager = windowManager,
            controller = appContainer.islandController,
        )
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        container = appContainer
        overlay = newOverlay
        scope = newScope

        newScope.launch {
            appContainer.settingsRepository.settings.collect { newOverlay.applySettings(it) }
        }
        newScope.launch {
            appContainer.islandController.content.collect { newOverlay.onContentChanged(it) }
        }
        newScope.launch {
            appContainer.islandController.expanded.collect { newOverlay.setExpanded(it) }
        }

        appContainer.setServiceConnected(true)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.onConfigurationChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Wyspa nie potrzebuje zdarzeń dostępności – usługa służy tylko jako gospodarz okna.
    }

    override fun onInterrupt() {
        // Brak informacji zwrotnej dla użytkownika, więc nie ma czego przerywać.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        scope?.cancel()
        scope = null
        overlay?.release()
        overlay = null
        container?.setServiceConnected(false)
        container = null
    }
}
