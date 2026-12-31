package com.pixelisland.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.data.OverlayLayer
import com.pixelisland.app.system.IslandOverlayHost

/**
 * Tryb zapasowy dla telefonów, na których nie można włączyć usługi ułatwień dostępu
 * (np. przez Zaawansowaną ochronę). Zwykła nakładka leży pod paskiem stanu, więc wyspa
 * pojawia się tuż pod nim, a Android wymaga stałego powiadomienia.
 */
class IslandOverlayService : Service() {

    private var host: IslandOverlayHost? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        showForegroundNotification()
        val allowed = Settings.canDrawOverlays(this) &&
            !IslandAccessibilityService.isRunning &&
            IslandRepository.state.value.options.enabled
        if (!allowed) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (host == null) host = IslandOverlayHost(this, OverlayLayer.APPLICATION).also { it.start() }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        host?.onConfigurationChanged()
    }

    override fun onDestroy() {
        host?.stop()
        host = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showForegroundNotification() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.overlay_channel_name),
            NotificationManager.IMPORTANCE_MIN,
        ).apply { setShowBadge(false) }
        NotificationManagerCompat.from(this).createNotificationChannel(channel)

        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_island)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private companion object {
        const val CHANNEL_ID = "pixel_island_overlay_channel"
        const val NOTIFICATION_ID = 9001
    }
}
