package com.pixelisland.app.system

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pixelisland.app.IslandAccessibilityService
import com.pixelisland.app.IslandOverlayService
import com.pixelisland.app.MediaNotificationListener
import com.pixelisland.app.data.IslandRepository

/** Uruchamia lub zatrzymuje tryb zapasowy. Usługą ułatwień dostępu zarządza sam Android. */
object IslandLauncher {

    fun sync(context: Context) {
        reconnectNotifications(context)
        val service = Intent(context, IslandOverlayService::class.java)
        val needed = IslandRepository.state.value.options.enabled &&
            !isAccessibilityEnabled(context) &&
            Settings.canDrawOverlays(context)
        if (!needed) {
            context.stopService(service)
            return
        }
        try {
            ContextCompat.startForegroundService(context, service)
        } catch (e: IllegalStateException) {
            // Android odmówił startu w tle; wyspa wróci po otwarciu aplikacji.
            Log.w("PixelIsland", "Nie można teraz uruchomić trybu zapasowego", e)
        }
    }

    /** Po aktualizacji aplikacji Android potrafi nie podłączyć nasłuchu, mimo że zgoda nadal jest. */
    private fun reconnectNotifications(context: Context) {
        if (MediaNotificationListener.instance != null) return
        if (context.packageName !in NotificationManagerCompat.getEnabledListenerPackages(context)) return
        NotificationListenerService.requestRebind(ComponentName(context, MediaNotificationListener::class.java))
    }

    /** Czy użytkownik włączył usługę w ustawieniach (nawet jeśli jeszcze się łączy). */
    fun isAccessibilityEnabled(context: Context): Boolean {
        if (IslandAccessibilityService.isRunning) return true
        val own = ComponentName(context, IslandAccessibilityService::class.java)
        return Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty().split(':').any { ComponentName.unflattenFromString(it) == own }
    }
}

/** Po restarcie telefonu i po aktualizacji aplikacji przywraca wyspę w trybie zapasowym. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            IslandLauncher.sync(context)
        }
    }
}
