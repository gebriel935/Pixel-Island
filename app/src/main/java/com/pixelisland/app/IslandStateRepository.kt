package com.pixelisland.app

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object IslandStateRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var timerJob: Job? = null
    private var timerTargetElapsedRealtimeMs: Long = 0L
    private var timerPausedRemainingMs: Long = 0L

    private var mediaProgressJob: Job? = null
    private var lastRawMediaInfo: MediaInfo = MediaInfo()

    private var chargingPopupJob: Job? = null
    private var bluetoothPopupJob: Job? = null
    private var notificationPopupJob: Job? = null

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isAccessibilityOverlayReady = MutableStateFlow(false)
    val isAccessibilityOverlayReady: StateFlow<Boolean> = _isAccessibilityOverlayReady.asStateFlow()

    private val _isUserServiceEnabled = MutableStateFlow(false)
    val isUserServiceEnabled: StateFlow<Boolean> = _isUserServiceEnabled.asStateFlow()

    private val _isExpanded = MutableStateFlow(false)
    val isExpanded: StateFlow<Boolean> = _isExpanded.asStateFlow()

    private val _mediaInfo = MutableStateFlow(MediaInfo())
    val mediaInfo: StateFlow<MediaInfo> = _mediaInfo.asStateFlow()

    private val _batteryInfo = MutableStateFlow(BatteryInfo())
    val batteryInfo: StateFlow<BatteryInfo> = _batteryInfo.asStateFlow()

    private val _timerInfo = MutableStateFlow(TimerInfo())
    val timerInfo: StateFlow<TimerInfo> = _timerInfo.asStateFlow()

    private val _bluetoothInfo = MutableStateFlow(BluetoothHeadsetInfo())
    val bluetoothInfo: StateFlow<BluetoothHeadsetInfo> = _bluetoothInfo.asStateFlow()

    private val _notificationInfo = MutableStateFlow(IslandNotificationInfo())
    val notificationInfo: StateFlow<IslandNotificationInfo> = _notificationInfo.asStateFlow()

    private val _recentNotifications = MutableStateFlow<List<IslandNotificationInfo>>(emptyList())
    val recentNotifications: StateFlow<List<IslandNotificationInfo>> = _recentNotifications.asStateFlow()

    private val _modules = MutableStateFlow(IslandFeatureModules())
    val modules: StateFlow<IslandFeatureModules> = _modules.asStateFlow()

    private val _appearance = MutableStateFlow(IslandAppearance())
    val appearance: StateFlow<IslandAppearance> = _appearance.asStateFlow()

    var onPlayPauseCommand: (() -> Unit)? = null
    var onNextCommand: (() -> Unit)? = null
    var onPreviousCommand: (() -> Unit)? = null
    var onRefreshMediaRequested: (() -> Unit)? = null

    fun setAccessibilityOverlayReady(ready: Boolean) {
        _isAccessibilityOverlayReady.value = ready
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
        if (!running) {
            _isExpanded.value = false
        }
    }

    fun setUserServiceEnabled(context: Context, enabled: Boolean) {
        _isUserServiceEnabled.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USER_SERVICE_ENABLED, enabled)
            .apply()
    }

    fun isUserServiceEnabledInPrefs(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_USER_SERVICE_ENABLED, false)
    }

    fun toggleExpanded() {
        _isExpanded.update { !it }
    }

    fun setExpanded(expanded: Boolean) {
        _isExpanded.value = expanded
    }

    fun updateMedia(info: MediaInfo) {
        val now = SystemClock.elapsedRealtime()
        val normalized = info.copy(
            basePositionMs = info.positionMs.coerceAtLeast(0L),
            lastPositionUpdateElapsedRealtimeMs = if (info.lastPositionUpdateElapsedRealtimeMs > 0L) {
                info.lastPositionUpdateElapsedRealtimeMs
            } else {
                now
            }
        ).let { withAnchor ->
            withAnchor.copy(positionMs = withAnchor.computeCurrentPositionMs(now))
        }

        lastRawMediaInfo = normalized

        if (!_modules.value.enableMediaModule) {
            mediaProgressJob?.cancel()
            _mediaInfo.value = MediaInfo()
            return
        }

        _mediaInfo.value = normalized
        manageMediaProgressTicker()
    }

    private fun manageMediaProgressTicker() {
        mediaProgressJob?.cancel()
        val current = _mediaInfo.value
        if (!current.isPlaying || !_modules.value.enableMediaModule) return

        mediaProgressJob = scope.launch {
            while (_mediaInfo.value.isPlaying && _modules.value.enableMediaModule) {
                delay(1000L)
                _mediaInfo.update { active ->
                    if (!active.isPlaying) {
                        active
                    } else {
                        val updatedPos = active.computeCurrentPositionMs(SystemClock.elapsedRealtime())
                        if (updatedPos != active.positionMs) {
                            active.copy(positionMs = updatedPos)
                        } else {
                            active
                        }
                    }
                }
            }
        }
    }

    fun syncInitialBatteryState(context: Context) {
        val stickyIntent = runCatching {
            context.applicationContext.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
        }.getOrNull()

        if (stickyIntent != null) {
            val level = stickyIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = stickyIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = stickyIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = stickyIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val tempTenths = stickyIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280)

            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val batteryPct = if (level >= 0 && scale > 0) {
                ((level * 100) / scale).coerceIn(0, 100)
            } else {
                100
            }

            val powerSource = when (plugged) {
                BatteryManager.BATTERY_PLUGGED_AC -> "Szybkie ładowanie AC"
                BatteryManager.BATTERY_PLUGGED_USB -> "Port USB-C"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Ładowanie Qi"
                else -> "Bateria"
            }

            updateBattery(
                level = batteryPct,
                isCharging = isCharging,
                powerSource = powerSource,
                temperatureCelsius = tempTenths / 10f,
                allowPopupAnimation = false
            )
        }
    }

    fun updateBattery(
        level: Int,
        isCharging: Boolean,
        powerSource: String = "AC",
        temperatureCelsius: Float = 29.0f,
        allowPopupAnimation: Boolean = true
    ) {
        val previous = _batteryInfo.value
        val wasInitialized = previous.isInitialized
        val wasCharging = previous.isCharging
        val safeLevel = level.coerceIn(0, 100)

        val shouldTriggerAnimation = allowPopupAnimation &&
            _modules.value.enableBatteryModule &&
            wasInitialized &&
            isCharging &&
            !wasCharging

        if (!isCharging) {
            chargingPopupJob?.cancel()
        }

        _batteryInfo.value = BatteryInfo(
            level = safeLevel,
            isCharging = isCharging,
            powerSource = if (isCharging && powerSource == "Bateria") "Ładowanie" else powerSource,
            temperatureCelsius = temperatureCelsius,
            showChargingAnimation = if (!isCharging) {
                false
            } else {
                shouldTriggerAnimation || previous.showChargingAnimation
            },
            isInitialized = true
        )

        if (shouldTriggerAnimation) {
            triggerChargingShowcase()
        }
    }

    fun triggerChargingShowcase() {
        if (!_modules.value.enableBatteryModule) return
        chargingPopupJob?.cancel()
        chargingPopupJob = scope.launch {
            _batteryInfo.update { it.copy(showChargingAnimation = true, isInitialized = true) }
            delay(4000L)
            _batteryInfo.update { it.copy(showChargingAnimation = false) }
        }
    }

    fun syncSilentBluetoothState(
        connected: Boolean,
        deviceName: String,
        batteryLevel: Int = -1
    ) {
        if (!_modules.value.enableBluetoothModule) {
            _bluetoothInfo.value = BluetoothHeadsetInfo()
            return
        }
        val current = _bluetoothInfo.value
        val resolvedName = deviceName.ifBlank {
            current.deviceName.ifBlank { "Słuchawki Bluetooth" }
        }
        val resolvedBattery = if (batteryLevel in 0..100) {
            batteryLevel
        } else if (connected) {
            current.batteryLevel
        } else {
            -1
        }
        _bluetoothInfo.value = current.copy(
            isConnected = connected,
            deviceName = if (connected) resolvedName else "",
            batteryLevel = resolvedBattery
        )
    }

    fun onBluetoothHeadsetEvent(
        connected: Boolean,
        deviceName: String,
        batteryLevel: Int = -1
    ) {
        if (!_modules.value.enableBluetoothModule) return
        val current = _bluetoothInfo.value
        val resolvedName = deviceName.ifBlank {
            current.deviceName.ifBlank { "Słuchawki Bluetooth" }
        }
        val resolvedBattery = if (batteryLevel in 0..100) {
            batteryLevel
        } else if (connected && current.deviceName == resolvedName) {
            current.batteryLevel
        } else {
            -1
        }

        bluetoothPopupJob?.cancel()
        _bluetoothInfo.value = BluetoothHeadsetInfo(
            isConnected = connected,
            deviceName = resolvedName,
            batteryLevel = resolvedBattery,
            showPopupAnimation = true
        )
        bluetoothPopupJob = scope.launch {
            delay(4200L)
            _bluetoothInfo.update { it.copy(showPopupAnimation = false) }
        }
    }

    fun updateBluetoothBatteryLevel(level: Int, deviceName: String = "") {
        if (!_modules.value.enableBluetoothModule) return
        if (level in 0..100) {
            _bluetoothInfo.update { current ->
                val resolvedName = deviceName.ifBlank {
                    current.deviceName.ifBlank { "Słuchawki Bluetooth" }
                }
                current.copy(
                    isConnected = true,
                    deviceName = resolvedName,
                    batteryLevel = level
                )
            }
        }
    }

    fun postIslandNotification(notification: IslandNotificationInfo) {
        if (!_modules.value.enableNotificationsModule) return

        val enriched = notification.copy(showPopup = true)
        _notificationInfo.value = enriched
        _recentNotifications.update { current ->
            (listOf(enriched) + current.filterNot { it.key == enriched.key }).take(6)
        }

        if (_modules.value.autoExpandOnNotification) {
            _isExpanded.value = true
        }

        notificationPopupJob?.cancel()
        notificationPopupJob = scope.launch {
            delay(4800L)
            _notificationInfo.update { it.copy(showPopup = false) }
        }
    }

    fun onSystemNotificationRemoved(notificationKey: String) {
        if (notificationKey.isBlank()) return
        if (_notificationInfo.value.key == notificationKey) {
            dismissCurrentNotificationPopup()
        }
    }

    fun dismissCurrentNotificationPopup() {
        notificationPopupJob?.cancel()
        _notificationInfo.update { it.copy(showPopup = false) }
    }

    fun clearNotificationHistory() {
        _recentNotifications.value = emptyList()
        _notificationInfo.value = IslandNotificationInfo()
        notificationPopupJob?.cancel()
    }

    fun startTimer(durationSeconds: Int) {
        if (durationSeconds <= 0 || !_modules.value.enableTimerModule) return
        timerJob?.cancel()
        val durationMs = durationSeconds * 1000L
        timerTargetElapsedRealtimeMs = SystemClock.elapsedRealtime() + durationMs
        timerPausedRemainingMs = durationMs

        _timerInfo.value = TimerInfo(
            totalSeconds = durationSeconds,
            remainingSeconds = durationSeconds,
            isRunning = true,
            isFinishedAlert = false
        )
        runTimerLoop()
    }

    fun addOneMinuteToTimer() {
        if (!_modules.value.enableTimerModule) return
        val current = _timerInfo.value
        if (!current.isActive) {
            startTimer(60)
            return
        }

        val addedMs = 60_000L
        if (current.isRunning) {
            timerTargetElapsedRealtimeMs += addedMs
            val remainingMs = (timerTargetElapsedRealtimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            val newRemainingSec = ((remainingMs + 999L) / 1000L).toInt()
            _timerInfo.update {
                it.copy(
                    totalSeconds = it.totalSeconds + 60,
                    remainingSeconds = newRemainingSec,
                    isFinishedAlert = false
                )
            }
        } else {
            timerPausedRemainingMs += addedMs
            val newRemainingSec = ((timerPausedRemainingMs + 999L) / 1000L).toInt()
            _timerInfo.update {
                it.copy(
                    totalSeconds = it.totalSeconds + 60,
                    remainingSeconds = newRemainingSec,
                    isFinishedAlert = false
                )
            }
        }
    }

    fun toggleTimerPause() {
        val current = _timerInfo.value
        if (!current.isActive) return
        if (current.isRunning) {
            timerJob?.cancel()
            timerPausedRemainingMs =
                (timerTargetElapsedRealtimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            val remainingSec = ((timerPausedRemainingMs + 999L) / 1000L).toInt()
            _timerInfo.update {
                it.copy(
                    remainingSeconds = remainingSec,
                    isRunning = false
                )
            }
        } else {
            if (timerPausedRemainingMs <= 0L) {
                timerPausedRemainingMs = current.totalSeconds * 1000L
            }
            timerTargetElapsedRealtimeMs = SystemClock.elapsedRealtime() + timerPausedRemainingMs
            val remainingSec = ((timerPausedRemainingMs + 999L) / 1000L).toInt()
            _timerInfo.update {
                it.copy(
                    remainingSeconds = remainingSec,
                    isRunning = true,
                    isFinishedAlert = false
                )
            }
            runTimerLoop()
        }
    }

    fun stopAndResetTimer() {
        timerJob?.cancel()
        timerTargetElapsedRealtimeMs = 0L
        timerPausedRemainingMs = 0L
        _timerInfo.value = TimerInfo()
    }

    private fun runTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (_timerInfo.value.isRunning) {
                val now = SystemClock.elapsedRealtime()
                val remainingMs = (timerTargetElapsedRealtimeMs - now).coerceAtLeast(0L)
                val remainingSec = ((remainingMs + 999L) / 1000L).toInt()

                if (remainingMs <= 0L) {
                    timerPausedRemainingMs = 0L
                    _timerInfo.update {
                        it.copy(
                            remainingSeconds = 0,
                            isRunning = false,
                            isFinishedAlert = true
                        )
                    }
                    _isExpanded.value = true
                    break
                } else {
                    if (_timerInfo.value.remainingSeconds != remainingSec) {
                        _timerInfo.update { it.copy(remainingSeconds = remainingSec) }
                    }
                }
                delay(200L)
            }
        }
    }

    fun loadConfiguration(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isUserServiceEnabled.value = prefs.getBoolean(KEY_USER_SERVICE_ENABLED, false)

        _appearance.value = IslandAppearance(
            collapsedWidthDp = prefs.getInt("collapsedWidthDp", 132).coerceIn(96, 220),
            collapsedHeightDp = prefs.getInt("collapsedHeightDp", 36).coerceIn(28, 56),
            expandedWidthDp = prefs.getInt("expandedWidthDp", 364).coerceIn(300, 392),
            expandedHeightDp = prefs.getInt("expandedHeightDp", 212).coerceIn(170, 260),
            cameraDeadZoneDp = prefs.getInt("cameraDeadZoneDp", 30).coerceIn(18, 54),
            offsetXDp = prefs.getInt("offsetXDp", 0).coerceIn(-100, 100),
            offsetYDp = prefs.getInt("offsetYDp", 10).coerceIn(0, 55),
            cornerRadiusDp = prefs.getInt("cornerRadiusDp", 28).coerceIn(14, 42),
            borderWidthDp = prefs.getFloat("borderWidthDp", 1.5f).coerceIn(0.5f, 3.5f),
            glowAlpha = prefs.getFloat("glowAlpha", 0.65f).coerceIn(0.15f, 1.0f),
            springBounceLevel = prefs.getInt("springBounceLevel", 1).coerceIn(0, 2),
            accentColorHex = prefs.getLong("accentColorHex", 0xFF64B5F6L)
        )

        _modules.value = IslandFeatureModules(
            enableMediaModule = prefs.getBoolean("enableMediaModule", true),
            enableSpotifyAutoAccent = prefs.getBoolean("enableSpotifyAutoAccent", true),
            enableBatteryModule = prefs.getBoolean("enableBatteryModule", true),
            enableTimerModule = prefs.getBoolean("enableTimerModule", true),
            enableBluetoothModule = prefs.getBoolean("enableBluetoothModule", true),
            enableNotificationsModule = prefs.getBoolean("enableNotificationsModule", true),
            autoExpandOnNotification = prefs.getBoolean("autoExpandOnNotification", false),
            enableHapticFeedback = prefs.getBoolean("enableHapticFeedback", true)
        )

        syncInitialBatteryState(context)
    }

    fun updateAppearance(context: Context, updater: (IslandAppearance) -> IslandAppearance) {
        val updated = updater(_appearance.value)
        _appearance.value = updated
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("collapsedWidthDp", updated.collapsedWidthDp)
            .putInt("collapsedHeightDp", updated.collapsedHeightDp)
            .putInt("expandedWidthDp", updated.expandedWidthDp)
            .putInt("expandedHeightDp", updated.expandedHeightDp)
            .putInt("cameraDeadZoneDp", updated.cameraDeadZoneDp)
            .putInt("offsetXDp", updated.offsetXDp)
            .putInt("offsetYDp", updated.offsetYDp)
            .putInt("cornerRadiusDp", updated.cornerRadiusDp)
            .putFloat("borderWidthDp", updated.borderWidthDp)
            .putFloat("glowAlpha", updated.glowAlpha)
            .putInt("springBounceLevel", updated.springBounceLevel)
            .putLong("accentColorHex", updated.accentColorHex)
            .apply()
    }

    fun updateModules(context: Context, updater: (IslandFeatureModules) -> IslandFeatureModules) {
        val previous = _modules.value
        val updated = updater(previous)
        _modules.value = updated

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("enableMediaModule", updated.enableMediaModule)
            .putBoolean("enableSpotifyAutoAccent", updated.enableSpotifyAutoAccent)
            .putBoolean("enableBatteryModule", updated.enableBatteryModule)
            .putBoolean("enableTimerModule", updated.enableTimerModule)
            .putBoolean("enableBluetoothModule", updated.enableBluetoothModule)
            .putBoolean("enableNotificationsModule", updated.enableNotificationsModule)
            .putBoolean("autoExpandOnNotification", updated.autoExpandOnNotification)
            .putBoolean("enableHapticFeedback", updated.enableHapticFeedback)
            .apply()

        if (!updated.enableMediaModule) {
            mediaProgressJob?.cancel()
            _mediaInfo.value = MediaInfo()
        } else if (!previous.enableMediaModule) {
            if (lastRawMediaInfo.hasActiveSession) {
                updateMedia(lastRawMediaInfo)
            }
            onRefreshMediaRequested?.invoke()
        }

        if (!updated.enableTimerModule) {
            stopAndResetTimer()
        }
        if (!updated.enableBluetoothModule) {
            bluetoothPopupJob?.cancel()
            _bluetoothInfo.value = BluetoothHeadsetInfo()
        }
        if (!updated.enableNotificationsModule) {
            dismissCurrentNotificationPopup()
        }
    }

    private const val PREFS_NAME = "pixel_island_prefs"
    private const val KEY_USER_SERVICE_ENABLED = "user_service_enabled"
}
