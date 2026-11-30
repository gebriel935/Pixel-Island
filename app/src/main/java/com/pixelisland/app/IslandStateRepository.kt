package com.pixelisland.app

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var timerJob: Job? = null
    private var stopwatchJob: Job? = null
    private var callDurationJob: Job? = null
    private var mediaProgressTickerJob: Job? = null
    private var chargingPopupJob: Job? = null
    private var bluetoothPopupJob: Job? = null
    private var notificationPopupJob: Job? = null
    private var navigationPopupJob: Job? = null

    private var stopwatchBaseRealtimeMs: Long = 0L
    private var stopwatchAccumulatedMs: Long = 0L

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

    private val _stopwatchInfo = MutableStateFlow(StopwatchInfo())
    val stopwatchInfo: StateFlow<StopwatchInfo> = _stopwatchInfo.asStateFlow()

    private val _callInfo = MutableStateFlow(CallInfo())
    val callInfo: StateFlow<CallInfo> = _callInfo.asStateFlow()

    private val _navigationInfo = MutableStateFlow(NavigationInfo())
    val navigationInfo: StateFlow<NavigationInfo> = _navigationInfo.asStateFlow()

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
    var onSeekToCommand: ((Long) -> Unit)? = null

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

    // --- MEDIA & SPOTIFY ---

    fun updateMedia(info: MediaInfo) {
        if (!_modules.value.enableMediaModule) {
            mediaProgressTickerJob?.cancel()
            _mediaInfo.value = MediaInfo()
            return
        }
        _mediaInfo.value = info
        syncMediaProgressTicker()
    }

    fun seekMediaToFraction(fraction: Float) {
        val current = _mediaInfo.value
        if (current.durationMs <= 0L) return
        val targetMs = (current.durationMs * fraction.coerceIn(0f, 1f)).toLong()
        _mediaInfo.update { it.copy(positionMs = targetMs) }
        onSeekToCommand?.invoke(targetMs)
    }

    private fun syncMediaProgressTicker() {
        mediaProgressTickerJob?.cancel()
        val current = _mediaInfo.value
        if (!current.isPlaying || current.durationMs <= 0L) return

        mediaProgressTickerJob = scope.launch {
            var lastTick = SystemClock.elapsedRealtime()
            while (_mediaInfo.value.isPlaying && _mediaInfo.value.durationMs > 0L) {
                delay(1000)
                val now = SystemClock.elapsedRealtime()
                val delta = (now - lastTick).coerceAtLeast(0L)
                lastTick = now
                _mediaInfo.update { media ->
                    if (!media.isPlaying) media
                    else media.copy(
                        positionMs = (media.positionMs + delta).coerceAtMost(media.durationMs)
                    )
                }
            }
        }
    }

    // --- BATERIA ---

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

    // --- BLUETOOTH ---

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

    // --- POWIADOMIENIA ---

    fun postIslandNotification(notification: IslandNotificationInfo) {
        if (!_modules.value.enableNotificationsModule) return

        val enriched = notification.copy(showPopup = true)
        _notificationInfo.value = enriched
        _recentNotifications.update { current ->
            (listOf(enriched) + current.filterNot { it.key == enriched.key }).take(6)
        }
        persistNotificationHistory()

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

    fun onSystemNotificationRemoved(key: String) {
        if (_notificationInfo.value.key == key) {
            dismissCurrentNotificationPopup()
        }
        clearCallIfMatchingKey(key)
        clearNavigationIfMatchingKey(key)
    }

    fun clearNotificationHistory() {
        _recentNotifications.value = emptyList()
        notificationPreferences()?.edit()?.remove("recent_notifications")?.apply()
        dismissCurrentNotificationPopup()
    }

    fun openNotification(context: Context, notification: IslandNotificationInfo): Boolean {
        try {
            notification.contentIntent?.send()
            if (notification.contentIntent != null) return true
        } catch (_: Exception) {
            // PendingIntent mogl wygasnac. Ponizej probujemy otworzyc aplikacje zrodlowa.
        }
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(notification.packageName)
                ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Volatile
    private var notificationApplicationContext: Context? = null

    private fun notificationPreferences() =
        notificationApplicationContext?.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE)

    private fun persistNotificationHistory() {
        val prefs = notificationPreferences() ?: return
        val array = JSONArray()
        _recentNotifications.value.forEach { item ->
            array.put(JSONObject().apply {
                put("key", item.key)
                put("appName", item.appName)
                put("packageName", item.packageName)
                put("title", item.title)
                put("text", item.text)
                put("timestamp", item.timestamp)
            })
        }
        prefs.edit().putString("recent_notifications", array.toString()).apply()
    }

    private fun restoreNotificationHistory(context: Context) {
        notificationApplicationContext = context.applicationContext
        val raw = notificationPreferences()?.getString("recent_notifications", null) ?: return
        try {
            val array = JSONArray(raw)
            val restored = mutableListOf<IslandNotificationInfo>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                restored.add(
                    IslandNotificationInfo(
                        key = item.optString("key"),
                        appName = item.optString("appName"),
                        packageName = item.optString("packageName"),
                        title = item.optString("title"),
                        text = item.optString("text"),
                        timestamp = item.optLong("timestamp"),
                        contentIntent = null,
                        showPopup = false
                    )
                )
            }
            _recentNotifications.value = restored.take(6)
        } catch (_: Exception) {
            notificationPreferences()?.edit()?.remove("recent_notifications")?.apply()
        }
    }

    // --- POŁĄCZENIA PRZYCHODZĄCE I TRWAJĄCE ROZMOWY ---

    fun updateCallState(info: CallInfo) {
        if (!_modules.value.enableCallModule) {
            clearCallState()
            return
        }
        val previous = _callInfo.value
        val preservedDuration = if (
            previous.isOngoing &&
            info.isOngoing &&
            previous.key == info.key &&
            info.durationSeconds == 0
        ) {
            previous.durationSeconds
        } else {
            info.durationSeconds
        }

        _callInfo.value = info.copy(durationSeconds = preservedDuration)

        if (info.isOngoing) {
            startCallDurationLoop()
        } else {
            callDurationJob?.cancel()
        }
    }

    fun answerCurrentCall() {
        val current = _callInfo.value
        if (!current.isActive) return

        if (current.answerIntent != null) {
            try {
                current.answerIntent.send()
            } catch (_: Exception) {
            }
        }
        // Przełącz od razu w stan trwającej rozmowy z licznikiem czasu
        _callInfo.update {
            it.copy(
                status = IslandCallStatus.ONGOING,
                callerSubtitle = "Trwająca rozmowa",
                durationSeconds = 0
            )
        }
        startCallDurationLoop()
    }

    fun declineOrEndCurrentCall() {
        val current = _callInfo.value
        if (!current.isActive) return

        if (current.declineOrHangupIntent != null) {
            try {
                current.declineOrHangupIntent.send()
            } catch (_: Exception) {
            }
        }
        clearCallState()
    }

    fun clearCallIfMatchingKey(key: String) {
        if (_callInfo.value.key == key) {
            clearCallState()
        }
    }

    fun clearNonSimulatedCallState() {
        if (_callInfo.value.isActive && !_callInfo.value.isSimulation) {
            clearCallState()
        }
    }

    fun clearCallState() {
        callDurationJob?.cancel()
        _callInfo.value = CallInfo()
    }

    private fun startCallDurationLoop() {
        if (callDurationJob?.isActive == true) return
        callDurationJob = scope.launch {
            while (_callInfo.value.isOngoing) {
                delay(1000)
                _callInfo.update { current ->
                    if (current.isOngoing) {
                        current.copy(durationSeconds = current.durationSeconds + 1)
                    } else {
                        current
                    }
                }
            }
        }
    }

    // --- NAWIGACJA GOOGLE MAPS ---

    fun updateNavigation(info: NavigationInfo) {
        if (!_modules.value.enableNavigationModule) {
            clearNavigation()
            return
        }
        val previous = _navigationInfo.value
        val isNewInstruction = previous.instruction != info.instruction && info.instruction.isNotBlank()
        val shouldPopup = info.showTurnPopup || isNewInstruction

        _navigationInfo.value = info.copy(showTurnPopup = shouldPopup)

        if (shouldPopup) {
            navigationPopupJob?.cancel()
            navigationPopupJob = scope.launch {
                delay(4200)
                _navigationInfo.update { it.copy(showTurnPopup = false) }
            }
        }
    }

    fun dismissNavigationPopup() {
        navigationPopupJob?.cancel()
        _navigationInfo.update { it.copy(showTurnPopup = false) }
    }

    fun clearNavigationIfMatchingKey(key: String) {
        if (_navigationInfo.value.key == key) {
            clearNavigation()
        }
    }

    fun clearNavigation() {
        navigationPopupJob?.cancel()
        _navigationInfo.value = NavigationInfo()
    }

    // --- TIMER (MINUTNIK ODLICZAJĄCY W DÓŁ) ---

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

    // --- STOPER (OSOBNY MODUŁ Z POMIAREM DO SETNYCH SEKUNDY I MIĘDZYCZASAMI) ---

    fun startOrResumeStopwatch() {
        if (!_modules.value.enableStopwatchModule) return
        if (_stopwatchInfo.value.isRunning) return

        stopwatchBaseRealtimeMs = SystemClock.elapsedRealtime()
        _stopwatchInfo.update { it.copy(isRunning = true) }
        runStopwatchLoop()
    }

    fun pauseStopwatch() {
        if (!_stopwatchInfo.value.isRunning) return
        val now = SystemClock.elapsedRealtime()
        stopwatchAccumulatedMs += (now - stopwatchBaseRealtimeMs).coerceAtLeast(0L)
        stopwatchJob?.cancel()
        _stopwatchInfo.update {
            it.copy(
                elapsedMillis = stopwatchAccumulatedMs,
                isRunning = false
            )
        }
    }

    fun toggleStopwatch() {
        if (_stopwatchInfo.value.isRunning) {
            pauseStopwatch()
        } else {
            startOrResumeStopwatch()
        }
    }

    fun recordStopwatchLap() {
        val current = _stopwatchInfo.value
        if (!current.isActive) return
        _stopwatchInfo.update {
            it.copy(laps = (listOf(it.elapsedMillis) + it.laps).take(8))
        }
    }

    fun resetStopwatch() {
        stopwatchJob?.cancel()
        stopwatchBaseRealtimeMs = 0L
        stopwatchAccumulatedMs = 0L
        _stopwatchInfo.value = StopwatchInfo()
    }

    private fun runStopwatchLoop() {
        stopwatchJob?.cancel()
        stopwatchJob = scope.launch {
            while (_stopwatchInfo.value.isRunning) {
                delay(50)
                val now = SystemClock.elapsedRealtime()
                val totalElapsed = stopwatchAccumulatedMs + (now - stopwatchBaseRealtimeMs).coerceAtLeast(0L)
                _stopwatchInfo.update {
                    if (it.isRunning) it.copy(elapsedMillis = totalElapsed) else it
                }
            }
        }
    }

    // --- KONFIGURACJA I PERSONALIZACJA ---

    fun loadConfiguration(context: Context) {
        notificationApplicationContext = context.applicationContext
        restoreNotificationHistory(context)
        val prefs = context.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE)
        _appearance.value = IslandAppearance(
            collapsedWidthDp = prefs.getInt("collapsedWidthDp", 132),
            collapsedHeightDp = prefs.getInt("collapsedHeightDp", 36),
            expandedWidthDp = prefs.getInt("expandedWidthDp", 364),
            expandedHeightDp = prefs.getInt("expandedHeightDp", 228),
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
            enableStopwatchModule = prefs.getBoolean("enableStopwatchModule", true),
            enableCallModule = prefs.getBoolean("enableCallModule", true),
            enableNavigationModule = prefs.getBoolean("enableNavigationModule", true),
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

        // Natychmiast wyczyść aktywne stany wyłączonych modułów (naprawa błędu pozostających widżetów)
        if (!updated.enableMediaModule) {
            mediaProgressTickerJob?.cancel()
            _mediaInfo.value = MediaInfo()
        }
        if (!updated.enableTimerModule) {
            stopAndResetTimer()
        }
        if (!updated.enableStopwatchModule) {
            resetStopwatch()
        }
        if (!updated.enableCallModule) {
            clearCallState()
        }
        if (!updated.enableNavigationModule) {
            clearNavigation()
        }
        if (!updated.enableBluetoothModule) {
            bluetoothPopupJob?.cancel()
            _bluetoothInfo.value = BluetoothHeadsetInfo()
        }
        if (!updated.enableNotificationsModule) {
            dismissCurrentNotificationPopup()
        }

        context.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("enableMediaModule", updated.enableMediaModule)
            .putBoolean("enableSpotifyAutoAccent", updated.enableSpotifyAutoAccent)
            .putBoolean("enableBatteryModule", updated.enableBatteryModule)
            .putBoolean("enableTimerModule", updated.enableTimerModule)
            .putBoolean("enableStopwatchModule", updated.enableStopwatchModule)
            .putBoolean("enableCallModule", updated.enableCallModule)
            .putBoolean("enableNavigationModule", updated.enableNavigationModule)
            .putBoolean("enableBluetoothModule", updated.enableBluetoothModule)
            .putBoolean("enableNotificationsModule", updated.enableNotificationsModule)
            .putBoolean("autoExpandOnNotification", updated.autoExpandOnNotification)
            .putBoolean("enableHapticFeedback", updated.enableHapticFeedback)
            .apply()
    }
}
