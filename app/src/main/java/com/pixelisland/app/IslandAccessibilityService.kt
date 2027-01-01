package com.pixelisland.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import com.pixelisland.app.data.OverlayLayer
import com.pixelisland.app.system.IslandOverlayHost

/**
 * Gospodarz wyspy. Android pozwala rysować nad paskiem stanu i odbierać tam dotyk tylko oknom
 * usług ułatwień dostępu. Usługa nie odbiera zdarzeń i nie czyta ekranu
 * (zob. res/xml/accessibility_service_config.xml), a system sam uruchamia ją po restarcie telefonu.
 */
class IslandAccessibilityService : AccessibilityService() {

    private var host: IslandOverlayHost? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        instance = this
        // Tryb zapasowy nie jest już potrzebny, a dwie wyspy naraz byłyby błędem.
        stopService(Intent(this, IslandOverlayService::class.java))
        host?.stop()
        host = IslandOverlayHost(this, OverlayLayer.ACCESSIBILITY).also { it.start() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        host?.onConfigurationChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    private fun shutDown() {
        isRunning = false
        if (instance === this) instance = null
        host?.stop()
        host = null
    }

    companion object {
        var isRunning: Boolean = false
            private set

        private var instance: IslandAccessibilityService? = null

        /** Zrzut ekranu i blokada telefonu, wyłącznie po dotknięciu przycisku na wyspie. */
        fun takeScreenshot() {
            instance?.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        }

        fun lockScreen() {
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }
}
