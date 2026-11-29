package com.pixelisland.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

class IslandAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        IslandStateRepository.setAccessibilityOverlayReady(true)
        val intent = Intent(this, IslandOverlayService::class.java).apply {
            action = IslandOverlayService.ACTION_UPGRADE_TO_ACCESSIBILITY_OVERLAY
        }
        try {
            startForegroundService(intent)
        } catch (_: Exception) {
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Usługa nie odczytuje zawartości ekranu ani tekstu innych aplikacji.
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) activeInstance = null
        IslandStateRepository.setAccessibilityOverlayReady(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        IslandStateRepository.setAccessibilityOverlayReady(false)
        super.onDestroy()
    }

    companion object {
        @Volatile
        var activeInstance: IslandAccessibilityService? = null
            private set
    }
}
