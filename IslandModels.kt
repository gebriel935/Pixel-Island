package com.pixelisland.app

import android.app.PendingIntent
import android.graphics.Bitmap
import android.os.SystemClock

data class MediaInfo(
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val isSpotify: Boolean = false,
    val albumArt: Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val basePositionMs: Long = 0L,
    val lastPositionUpdateElapsedRealtimeMs: Long = 0L,
    val playbackSpeed: Float = 1.0f
) {
    val hasActiveSession: Boolean
        get() = title.isNotBlank() || isPlaying

    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    fun computeCurrentPositionMs(nowElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPlaying) {
            return if (durationMs > 0L) basePositionMs.coerceIn(0L, durationMs) else basePositionMs.coerceAtLeast(0L)
        }
        val anchor = if (lastPositionUpdateElapsedRealtimeMs > 0L) {
            lastPositionUpdateElapsedRealtimeMs
        } else {
            nowElapsedRealtimeMs
        }
        val elapsedDelta = (nowElapsedRealtimeMs - anchor).coerceAtLeast(0L)
        val effectiveSpeed = if (playbackSpeed > 0f) playbackSpeed else 1.0f
        val estimated = basePositionMs + (elapsedDelta * effectiveSpeed).toLong()
        return if (durationMs > 0L) {
            estimated.coerceIn(0L, durationMs)
        } else {
            estimated.coerceAtLeast(0L)
        }
    }
}

data class BatteryInfo(
    val level: Int = 100,
    val isCharging: Boolean = false,
    val powerSource: String = "Bateria",
    val temperatureCelsius: Float = 28.0f,
    val showChargingAnimation: Boolean = false,
    val isInitialized: Boolean = false
)

data class TimerInfo(
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val isRunning: Boolean = false,
    val isFinishedAlert: Boolean = false
) {
    val isActive: Boolean
        get() = totalSeconds > 0

    val progressFraction: Float
        get() = if (totalSeconds > 0) {
            (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    fun formattedTime(): String {
        val mins = remainingSeconds / 60
        val secs = remainingSeconds % 60
        return "%02d:%02d".format(mins, secs)
    }
}

data class BluetoothHeadsetInfo(
    val isConnected: Boolean = false,
    val deviceName: String = "",
    val batteryLevel: Int = -1,
    val showPopupAnimation: Boolean = false
)

data class IslandNotificationInfo(
    val key: String = "",
    val appName: String = "",
    val packageName: String = "",
    val title: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    val contentIntent: PendingIntent? = null,
    val showPopup: Boolean = false
)

data class IslandFeatureModules(
    val enableMediaModule: Boolean = true,
    val enableSpotifyAutoAccent: Boolean = true,
    val enableBatteryModule: Boolean = true,
    val enableTimerModule: Boolean = true,
    val enableBluetoothModule: Boolean = true,
    val enableNotificationsModule: Boolean = true,
    val autoExpandOnNotification: Boolean = false,
    val enableHapticFeedback: Boolean = true
)

data class IslandAppearance(
    val collapsedWidthDp: Int = 132,
    val collapsedHeightDp: Int = 36,
    val expandedWidthDp: Int = 364,
    val expandedHeightDp: Int = 212,
    val cameraDeadZoneDp: Int = 30,
    val offsetXDp: Int = 0,
    val offsetYDp: Int = 10,
    val cornerRadiusDp: Int = 28,
    val borderWidthDp: Float = 1.5f,
    val glowAlpha: Float = 0.65f,
    val springBounceLevel: Int = 1, // 0 = Klasyczna, 1 = Sprężysta, 2 = Ultra Bounce
    val accentColorHex: Long = 0xFF64B5F6L
)
