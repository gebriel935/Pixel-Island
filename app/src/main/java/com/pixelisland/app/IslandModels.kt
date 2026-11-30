package com.pixelisland.app

import android.app.PendingIntent
import android.graphics.Bitmap

data class MediaInfo(
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val isSpotify: Boolean = false,
    val albumArt: Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L
) {
    val hasActiveSession: Boolean
        get() = title.isNotBlank() || isPlaying

    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    fun formattedPosition(): String = formatMillisToMinutesSeconds(positionMs)

    fun formattedDuration(): String = formatMillisToMinutesSeconds(durationMs)

    private fun formatMillisToMinutesSeconds(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return "%02d:%02d".format(mins, secs)
    }
}

data class BatteryInfo(
    val level: Int = 100,
    val isCharging: Boolean = false,
    val powerSource: String = "Bateria",
    val temperatureCelsius: Float = 28.0f,
    val showChargingAnimation: Boolean = false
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

data class StopwatchInfo(
    val elapsedMillis: Long = 0L,
    val isRunning: Boolean = false,
    val laps: List<Long> = emptyList()
) {
    val isActive: Boolean
        get() = isRunning || elapsedMillis > 0L

    fun formattedCompact(): String {
        val totalSeconds = (elapsedMillis / 1000L).toInt()
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return "%02d:%02d".format(mins, secs)
    }

    fun formattedPrecise(): String {
        val totalSeconds = (elapsedMillis / 1000L).toInt()
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        val hundredths = ((elapsedMillis % 1000L) / 10L).toInt()
        return "%02d:%02d.%02d".format(mins, secs, hundredths)
    }
}

enum class IslandCallStatus {
    NONE,
    INCOMING,
    ONGOING
}

data class CallInfo(
    val key: String = "",
    val status: IslandCallStatus = IslandCallStatus.NONE,
    val callerName: String = "",
    val callerSubtitle: String = "",
    val appName: String = "Telefon",
    val packageName: String = "",
    val durationSeconds: Int = 0,
    val contentIntent: PendingIntent? = null,
    val answerIntent: PendingIntent? = null,
    val declineOrHangupIntent: PendingIntent? = null,
    val isSimulation: Boolean = false
) {
    val isActive: Boolean
        get() = status != IslandCallStatus.NONE

    val isIncoming: Boolean
        get() = status == IslandCallStatus.INCOMING

    val isOngoing: Boolean
        get() = status == IslandCallStatus.ONGOING

    fun formattedDuration(): String {
        val hrs = durationSeconds / 3600
        val mins = (durationSeconds % 3600) / 60
        val secs = durationSeconds % 60
        return if (hrs > 0) {
            "%d:%02d:%02d".format(hrs, mins, secs)
        } else {
            "%02d:%02d".format(mins, secs)
        }
    }
}

data class NavigationInfo(
    val key: String = "",
    val isActive: Boolean = false,
    val instruction: String = "",
    val distanceToTurn: String = "",
    val etaSummary: String = "",
    val packageName: String = "com.google.android.apps.maps",
    val maneuverIcon: Bitmap? = null,
    val contentIntent: PendingIntent? = null,
    val showTurnPopup: Boolean = false
)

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
    val enableStopwatchModule: Boolean = true,
    val enableCallModule: Boolean = true,
    val enableNavigationModule: Boolean = true,
    val enableBluetoothModule: Boolean = true,
    val enableNotificationsModule: Boolean = true,
    val autoExpandOnNotification: Boolean = false,
    val enableHapticFeedback: Boolean = true
)

data class IslandAppearance(
    val collapsedWidthDp: Int = 132,
    val collapsedHeightDp: Int = 36,
    val expandedWidthDp: Int = 364,
    val expandedHeightDp: Int = 228,
    val cameraDeadZoneDp: Int = 30,
    val offsetXDp: Int = 0,
    val offsetYDp: Int = 10,
    val cornerRadiusDp: Int = 28,
    val borderWidthDp: Float = 1.5f,
    val glowAlpha: Float = 0.65f,
    val springBounceLevel: Int = 1, // 0 = Klasyczna, 1 = Sprężysta, 2 = Ultra Bounce
    val accentColorHex: Long = 0xFF64B5F6L
)
