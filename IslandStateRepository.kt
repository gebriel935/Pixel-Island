package com.pixelisland.app

import android.content.Context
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var timerJob: Job? = null
    private var chargingPopupJob: Job? = null
    private var bluetoothPopupJob: Job? = null
    private var notificationPopupJob: Job? = null

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isAccessibilityOverlayReady = MutableStateFlow(false)
    val isAccessibilityOverlayReady: StateFlow<Boolean> = _isAccessibilityOverlayReady.asStateFlow()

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

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
        if (!running) {
            _isExpanded.value = false
        }
    }

    fun setAccessibilityOverlayReady(ready: Boolean) {
        _isAccessibilityOverlayReady.value = ready
    }

    fun toggleExpanded() {
        _isExpanded.update { !it }
    }

    fun setExpanded(expanded: Boolean) {
        _isExpanded.value = expanded
    }

    fun updateMedia(info: MediaInfo) {
        if (!_modules.value.enableMediaModule) {
            _mediaInfo.value = MediaInfo()
            return
        }
        _mediaInfo.value = info
    }

    fun updateBattery(
        level: Int,
        isCharging: Boolean,
        powerSource: String = "AC",
        temperatureCelsius: Float = 29.0f
    ) {
        val wasCharging = _batteryInfo.value.isCharging
        val shouldAnimate = _modules.value.enableBatteryModule && isCharging && !wasCharging

        _batteryInfo.value = BatteryInfo(
            level = level,
            isCharging = isCharging,
            powerSource = powerSource,
            temperatureCelsius = temperatureCelsius,
            showChargingAnimation = shouldAnimate || _batteryInfo.value.showChargingAnimation
        )

        if (shouldAnimate) {
            triggerChargingShowcase()
        }
    }

    fun triggerChargingShowcase() {
        if (!_modules.value.enableBatteryModule) return
        chargingPopupJob?.cancel()
        chargingPopupJob = scope.launch {
            _batteryInfo.update { it.copy(showChargingAnimation = true) }
            delay(4000)
            _batteryInfo.update { it.copy(showChargingAnimation = false) }
        }
    }

    fun onBluetoothHeadsetEvent(
        connected: Boolean,
        deviceName: String,
        batteryLevel: Int = -1
    ) {
        if (!_modules.value.enableBluetoothModule) return
        bluetoothPopupJob?.cancel()
        _bluetoothInfo.value = BluetoothHeadsetInfo(
            isConnected = connected,
            deviceName = deviceName.ifBlank { "Słuchawki Bluetooth" },
            batteryLevel = batteryLevel,
            showPopupAnimation = true
        )
        bluetoothPopupJob = scope.launch {
            delay(4200)
            _bluetoothInfo.update { it.copy(showPopupAnimation = false) }
        }
    }

    fun updateBluetoothBatteryLevel(level: Int) {
        if (level in 0..100) {
            _bluetoothInfo.update { it.copy(batteryLevel = level) }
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
            delay(4800)
            _notificationInfo.update { it.copy(showPopup = false) }
        }
    }

    fun dismissCurrentNotificationPopup() {
        notificationPopupJob?.cancel()
        _notificationInfo.update { it.copy(showPopup = false) }
    }

    fun clearNotificationHistory() {
        _recentNotifications.value = emptyList()
        dismissCurrentNotificationPopup()
    }

    fun startTimer(durationSeconds: Int) {
        if (durationSeconds <= 0 || !_modules.value.enableTimerModule) return
        timerJob?.cancel()
        _timerInfo.value = TimerInfo(
            totalSeconds = durationSeconds,
            remainingSeconds = durationSeconds,
            isRunning = true,
            isFinishedAlert = false
        )
        runTimerLoop()
    }

    fun addOneMinuteToTimer() {
        val current = _timerInfo.value
        if (!current.isActive) {
            startTimer(60)
            return
        }
        _timerInfo.update {
            it.copy(
                totalSeconds = it.totalSeconds + 60,
                remainingSeconds = it.remainingSeconds + 60,
                isFinishedAlert = false
            )
        }
    }

    fun toggleTimerPause() {
        val current = _timerInfo.value
        if (!current.isActive) return
        if (current.isRunning) {
            timerJob?.cancel()
            _timerInfo.update { it.copy(isRunning = false) }
        } else {
            _timerInfo.update { it.copy(isRunning = true, isFinishedAlert = false) }
            runTimerLoop()
        }
    }

    fun stopAndResetTimer() {
        timerJob?.cancel()
        _timerInfo.value = TimerInfo()
    }

    private fun runTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (_timerInfo.value.isRunning && _timerInfo.value.remainingSeconds > 0) {
                delay(1000)
                val next = _timerInfo.value.remainingSeconds - 1
                if (next <= 0) {
                    _timerInfo.update {
                        it.copy(
                            remainingSeconds = 0,
                            isRunning = false,
                            isFinishedAlert = true
                        )
                    }
                    _isExpanded.value = true
                } else {
                    _timerInfo.update { it.copy(remainingSeconds = next) }
                }
            }
        }
    }

    fun loadConfiguration(context: Context) {
        val prefs = context.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE)
        _appearance.value = IslandAppearance(
            collapsedWidthDp = prefs.getInt("collapsedWidthDp", 132),
            collapsedHeightDp = prefs.getInt("collapsedHeightDp", 36),
            expandedWidthDp = prefs.getInt("expandedWidthDp", 364),
            expandedHeightDp = prefs.getInt("expandedHeightDp", 212),
            cameraDeadZoneDp = prefs.getInt("cameraDeadZoneDp", 30),
            offsetXDp = prefs.getInt("offsetXDp", 0),
            offsetYDp = prefs.getInt("offsetYDp", 10),
            cornerRadiusDp = prefs.getInt("cornerRadiusDp", 28),
            borderWidthDp = prefs.getFloat("borderWidthDp", 1.5f),
            glowAlpha = prefs.getFloat("glowAlpha", 0.65f),
            springBounceLevel = prefs.getInt("springBounceLevel", 1),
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
    }

    fun updateAppearance(context: Context, updater: (IslandAppearance) -> IslandAppearance) {
        val updated = updater(_appearance.value)
        _appearance.value = updated
        context.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE)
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
        val updated = updater(_modules.value)
        _modules.value = updated
        context.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE)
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
    }
}
