package com.pixelisland.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Usługa dostępności pozwalająca na utworzenie okna z typem
 * WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY.
 *
 * W systemie Android (w tym Android 17 na Google Pixel 9a) okno TYPE_STATUS_BAR
 * ma wyższy priorytet Z-order (warstwa 15) niż TYPE_APPLICATION_OVERLAY (warstwa 12),
 * przez co SystemUI przechwytuje dotyk w obszarze paska statusu wokół aparatu.
 *
 * TYPE_ACCESSIBILITY_OVERLAY znajduje się na warstwie 22 (powyżej TYPE_STATUS_BAR),
 * dzięki czemu wyspa umieszczona bezpośrednio wokół otworu przedniej kamery
 * otrzymuje zdarzenia dotykowe jako pierwsza, bez roota i bez przesuwania wyspy w dół.
 */
class IslandAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        IslandStateRepository.setAccessibilityOverlayReady(true)

        // Powiadom usługę nakładki, aby przełączyła okno na TYPE_ACCESSIBILITY_OVERLAY
        // lub uruchom usługę, jeśli jeszcze nie działa.
        val intent = Intent(this, IslandOverlayService::class.java).apply {
            action = IslandOverlayService.ACTION_UPGRADE_TO_ACCESSIBILITY_OVERLAY
        }
        try {
            startForegroundService(intent)
        } catch (_: Exception) {
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Nie odczytujemy zawartości ekranu - usługa służy wyłącznie jako kontekst
        // dla warstwy okna TYPE_ACCESSIBILITY_OVERLAY na pasku statusu.
    }

    override fun onInterrupt() {
        // Brak akcji przy przerwaniu
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) {
            activeInstance = null
        }
        IslandStateRepository.setAccessibilityOverlayReady(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        IslandStateRepository.setAccessibilityOverlayReady(false)
        super.onDestroy()
    }

    companion object {
        @Volatile
        var activeInstance: IslandAccessibilityService? = null
            private set
    }
}
