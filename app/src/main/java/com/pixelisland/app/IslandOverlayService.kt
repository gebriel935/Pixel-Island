package com.pixelisland.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class IslandOverlayService : Service(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private lateinit var windowManager: WindowManager
    private var audioManager: AudioManager? = null
    private var composeView: ComposeView? = null
    private var isUsingAccessibilityLayer = false
    private var layoutObserverJob: Job? = null
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var isReceiverRegistered = false
    private var isAudioCallbackRegistered = false

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            val btDevice = addedDevices?.firstOrNull { isBluetoothAudioOutput(it) } ?: return
            val name = btDevice.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: "Słuchawki Bluetooth"
            val battery = queryConnectedBluetoothBatteryLevel()
            if (!IslandStateRepository.bluetoothInfo.value.isConnected) {
                IslandStateRepository.onBluetoothHeadsetEvent(
                    connected = true,
                    deviceName = name,
                    batteryLevel = battery
                )
            } else {
                IslandStateRepository.syncSilentBluetoothState(
                    connected = true,
                    deviceName = name,
                    batteryLevel = battery
                )
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val hadBtRemoved = removedDevices?.any { isBluetoothAudioOutput(it) } == true
            if (hadBtRemoved && !hasAnyConnectedBluetoothAudioOutput()) {
                val lastName = IslandStateRepository.bluetoothInfo.value.deviceName
                IslandStateRepository.onBluetoothHeadsetEvent(
                    connected = false,
                    deviceName = lastName.ifBlank { "Słuchawki Bluetooth" },
                    batteryLevel = -1
                )
            }
        }
    }

    private val systemEventsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                Intent.ACTION_BATTERY_CHANGED -> handleBatteryIntent(intent)
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = extractBluetoothDevice(intent)
                    val name = resolveBluetoothDeviceName(device)
                    val battery = extractBluetoothBatteryLevel(device, intent)
                    IslandStateRepository.onBluetoothHeadsetEvent(
                        connected = true,
                        deviceName = name,
                        batteryLevel = battery
                    )
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device = extractBluetoothDevice(intent)
                    val name = resolveBluetoothDeviceName(device)
                    IslandStateRepository.onBluetoothHeadsetEvent(
                        connected = false,
                        deviceName = name,
                        batteryLevel = -1
                    )
                }
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(
                        BluetoothProfile.EXTRA_STATE,
                        BluetoothProfile.STATE_DISCONNECTED
                    )
                    val device = extractBluetoothDevice(intent)
                    val name = resolveBluetoothDeviceName(device)
                    val battery = extractBluetoothBatteryLevel(device, intent)
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        IslandStateRepository.onBluetoothHeadsetEvent(
                            connected = true,
                            deviceName = name,
                            batteryLevel = battery
                        )
                    } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        IslandStateRepository.onBluetoothHeadsetEvent(
                            connected = false,
                            deviceName = name,
                            batteryLevel = -1
                        )
                    }
                }
                ACTION_BLUETOOTH_BATTERY_LEVEL_CHANGED -> {
                    val level = intent.getIntExtra(EXTRA_BLUETOOTH_BATTERY_LEVEL, -1)
                    val device = extractBluetoothDevice(intent)
                    val name = if (device != null) resolveBluetoothDeviceName(device) else ""
                    IslandStateRepository.updateBluetoothBatteryLevel(level, name)
                }
                ACTION_HF_INDICATORS_VALUE_CHANGED -> {
                    val indicatorId = intent.getIntExtra(EXTRA_HF_INDICATOR_ID, -1)
                    val indicatorValue = intent.getIntExtra(EXTRA_HF_INDICATOR_VALUE, -1)
                    // HF Indicator ID 2 = Battery Level (0..100) wg specyfikacji Bluetooth HFP 1.7+
                    if (indicatorId == 2 && indicatorValue in 0..100) {
                        val device = extractBluetoothDevice(intent)
                        val name = if (device != null) resolveBluetoothDeviceName(device) else ""
                        IslandStateRepository.updateBluetoothBatteryLevel(indicatorValue, name)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        IslandStateRepository.loadConfiguration(this)
        startForegroundNotification()
        registerSystemReceivers()
        registerBluetoothAudioCallback()

        if (canCreateOverlayWindow()) {
            setupOverlayWindow()
            IslandStateRepository.setServiceRunning(true)
            IslandStateRepository.setUserServiceEnabled(this, true)
        } else {
            IslandStateRepository.setServiceRunning(false)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()
        if (!canCreateOverlayWindow()) {
            IslandStateRepository.setServiceRunning(false)
            removeCurrentOverlayView()
            stopSelf()
            return START_NOT_STICKY
        }

        val accessibilityLayerAvailable = IslandAccessibilityService.activeInstance != null
        if (composeView == null || isUsingAccessibilityLayer != accessibilityLayerAvailable) {
            setupOverlayWindow()
        }
        IslandStateRepository.setServiceRunning(true)
        IslandStateRepository.setUserServiceEnabled(this, true)
        return START_STICKY
    }

    private fun canCreateOverlayWindow(): Boolean =
        IslandAccessibilityService.activeInstance != null || Settings.canDrawOverlays(this)

    override fun onTimeout(startId: Int, fgsType: Int) {
        super.onTimeout(startId, fgsType)
        stopSelf(startId)
    }

    private fun registerSystemReceivers() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(ACTION_BLUETOOTH_BATTERY_LEVEL_CHANGED)
            addAction(ACTION_HF_INDICATORS_VALUE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemEventsReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        isReceiverRegistered = true
    }

    private fun registerBluetoothAudioCallback() {
        val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = manager

        // Sprawdź słuchawki połączone jeszcze przed uruchomieniem usługi (bez wyzwalania popupu)
        val initialBtOutput = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { isBluetoothAudioOutput(it) }

        if (initialBtOutput != null) {
            val name = initialBtOutput.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: "Słuchawki Bluetooth"
            val battery = queryConnectedBluetoothBatteryLevel()
            IslandStateRepository.syncSilentBluetoothState(
                connected = true,
                deviceName = name,
                batteryLevel = battery
            )
        }

        if (!isAudioCallbackRegistered) {
            manager.registerAudioDeviceCallback(
                audioDeviceCallback,
                Handler(Looper.getMainLooper())
            )
            isAudioCallbackRegistered = true
        }
    }

    private fun hasAnyConnectedBluetoothAudioOutput(): Boolean {
        val manager = audioManager ?: return false
        return manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { isBluetoothAudioOutput(it) }
    }

    private fun isBluetoothAudioOutput(deviceInfo: AudioDeviceInfo): Boolean {
        if (!deviceInfo.isSink) return false
        return when (deviceInfo.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    deviceInfo.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        deviceInfo.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                } else {
                    false
                }
            }
        }
    }

    private fun handleBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280)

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

        IslandStateRepository.updateBattery(
            level = batteryPct,
            isCharging = isCharging,
            powerSource = powerSource,
            temperatureCelsius = tempTenths / 10f,
            allowPopupAnimation = true
        )
    }

    @Suppress("DEPRECATION")
    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun resolveBluetoothDeviceName(device: BluetoothDevice?): String {
        val fallbackFromAudio = audioManager
            ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.firstOrNull { isBluetoothAudioOutput(it) }
            ?.productName
            ?.toString()
            ?.takeIf { it.isNotBlank() }

        if (device == null || !hasBluetoothConnectPermission()) {
            return fallbackFromAudio ?: "Słuchawki Bluetooth"
        }

        return try {
            device.name?.takeIf { it.isNotBlank() }
                ?: fallbackFromAudio
                ?: "Słuchawki Bluetooth"
        } catch (_: SecurityException) {
            fallbackFromAudio ?: "Słuchawki Bluetooth"
        }
    }

    private fun extractBluetoothBatteryLevel(device: BluetoothDevice?, intent: Intent): Int {
        val fromExtra = intent.getIntExtra(EXTRA_BLUETOOTH_BATTERY_LEVEL, -1)
        if (fromExtra in 0..100) return fromExtra
        return readDeviceBatteryLevelSafely(device)
    }

    @SuppressLint("MissingPermission")
    private fun queryConnectedBluetoothBatteryLevel(): Int {
        if (!hasBluetoothConnectPermission()) return -1
        return runCatching {
            val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val bonded = btManager?.adapter?.bondedDevices.orEmpty()
            for (device in bonded) {
                val level = readDeviceBatteryLevelSafely(device)
                if (level in 0..100) {
                    return@runCatching level
                }
            }
            -1
        }.getOrDefault(-1)
    }

    private fun readDeviceBatteryLevelSafely(device: BluetoothDevice?): Int {
        if (device == null || !hasBluetoothConnectPermission()) return -1
        return runCatching {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val result = method.invoke(device) as? Int ?: -1
            if (result in 0..100) result else -1
        }.getOrDefault(-1)
    }

    private fun startForegroundNotification() {
        val channelId = "pixel_island_overlay_channel"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channel = NotificationChannel(
            channelId,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)

        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Pixel Island • Google Pixel 9a")
            .setContentText("Nakładka Dynamic Island jest aktywna. Dotknij, aby skonfigurować.")
            .setSmallIcon(R.drawable.ic_island)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlayWindow() {
        val accessibilityService = IslandAccessibilityService.activeInstance
        val wantAccessibilityLayer = accessibilityService != null
        if (composeView != null && isUsingAccessibilityLayer == wantAccessibilityLayer) return

        removeCurrentOverlayView()
        val targetContext: Context = accessibilityService ?: this
        windowManager = targetContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        isUsingAccessibilityLayer = wantAccessibilityLayer

        val initialAppearance = IslandStateRepository.appearance.value
        val windowType = if (wantAccessibilityLayer) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val windowFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR or
            WindowManager.LayoutParams.FLAG_SPLIT_TOUCH or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            windowFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            val (adaptiveX, adaptiveY) = resolveAdaptivePosition(initialAppearance)
            x = adaptiveX
            y = adaptiveY
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
                fitInsetsSides = 0
            }
        }

        val view = ComposeView(targetContext).apply {
            setViewTreeLifecycleOwner(this@IslandOverlayService)
            setViewTreeViewModelStoreOwner(this@IslandOverlayService)
            setViewTreeSavedStateRegistryOwner(this@IslandOverlayService)
            setOnTouchListener { _, event ->
                if (event?.action == MotionEvent.ACTION_OUTSIDE &&
                    IslandStateRepository.isExpanded.value
                ) {
                    IslandStateRepository.setExpanded(false)
                    true
                } else {
                    false
                }
            }
            setContent {
                DynamicIslandOverlay(
                    onOverlaySizeChanged = {
                        post {
                            if (isAttachedToWindow) {
                                runCatching { windowManager.updateViewLayout(this, layoutParams) }
                            }
                        }
                    }
                )
            }
        }

        try {
            windowManager.addView(view, layoutParams)
            composeView = view
        } catch (_: Exception) {
            if (wantAccessibilityLayer && Settings.canDrawOverlays(this)) {
                windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                isUsingAccessibilityLayer = false
                layoutParams.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                try {
                    windowManager.addView(view, layoutParams)
                    composeView = view
                } catch (_: Exception) {
                    IslandStateRepository.setAccessibilityOverlayReady(false)
                }
            } else {
                IslandStateRepository.setAccessibilityOverlayReady(false)
            }
        }

        IslandStateRepository.setAccessibilityOverlayReady(isUsingAccessibilityLayer && composeView != null)

        layoutObserverJob?.cancel()
        layoutObserverJob = serviceScope.launch {
            combine(
                IslandStateRepository.appearance,
                IslandStateRepository.isAccessibilityOverlayReady
            ) { appearance, accessibilityReady ->
                appearance to accessibilityReady
            }.collect { (appearance, accessibilityReady) ->
                if (accessibilityReady != isUsingAccessibilityLayer) {
                    if (canCreateOverlayWindow()) {
                        setupOverlayWindow()
                    } else {
                        removeCurrentOverlayView()
                        IslandStateRepository.setServiceRunning(false)
                        stopSelf()
                    }
                    return@collect
                }

                val (adaptiveX, adaptiveY) = resolveAdaptivePosition(appearance)
                layoutParams.x = adaptiveX
                layoutParams.y = adaptiveY
                composeView?.let { attachedView ->
                    if (attachedView.isAttachedToWindow) {
                        runCatching { windowManager.updateViewLayout(attachedView, layoutParams) }
                    }
                }
            }
        }
    }

    /**
     * Positions the island relative to the physical top camera cutout when the
     * platform exposes DisplayCutout geometry. Devices without a reported top
     * cutout keep the user's manual offsets and the centered fallback.
     */
    private fun resolveAdaptivePosition(appearance: IslandAppearance): Pair<Int, Int> {
        val density = resources.displayMetrics.density
        var x = (appearance.offsetXDp * density).toInt()
        var y = (appearance.offsetYDp * density).toInt()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val metrics = windowManager.currentWindowMetrics
                val displayBounds = metrics.bounds
                val topCutout = metrics.windowInsets.displayCutout
                    ?.boundingRects
                    ?.filter { rect ->
                        rect.width() > 0 &&
                            rect.height() > 0 &&
                            rect.top <= displayBounds.height() / 3
                    }
                    ?.minByOrNull { it.centerY() }

                if (topCutout != null) {
                    val displayCenterX = displayBounds.width() / 2
                    val islandHalfHeightPx =
                        (appearance.collapsedHeightDp * density / 2f).toInt()
                    x += topCutout.centerX() - displayCenterX
                    y += topCutout.centerY() - islandHalfHeightPx
                }
            }
        }

        return x to y
    }

    private fun removeCurrentOverlayView() {
        composeView?.let { view ->
            if (view.isAttachedToWindow && ::windowManager.isInitialized) {
                runCatching { windowManager.removeView(view) }
            }
        }
        composeView = null
    }

    override fun onDestroy() {
        super.onDestroy()
        IslandStateRepository.setServiceRunning(false)
        layoutObserverJob?.cancel()
        serviceScope.cancel()
        if (isReceiverRegistered) {
            runCatching { unregisterReceiver(systemEventsReceiver) }
            isReceiverRegistered = false
        }
        if (isAudioCallbackRegistered) {
            runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
            isAudioCallbackRegistered = false
        }
        removeCurrentOverlayView()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 9001
        const val ACTION_UPGRADE_TO_ACCESSIBILITY_OVERLAY =
            "com.pixelisland.app.action.UPGRADE_TO_ACCESSIBILITY_OVERLAY"
        private const val ACTION_BLUETOOTH_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BLUETOOTH_BATTERY_LEVEL =
            "android.bluetooth.device.extra.BATTERY_LEVEL"
        private const val ACTION_HF_INDICATORS_VALUE_CHANGED =
            "android.bluetooth.headset.action.HF_INDICATORS_VALUE_CHANGED"
        private const val EXTRA_HF_INDICATOR_ID =
            "android.bluetooth.headset.extra.HF_INDICATORS_IND_ID"
        private const val EXTRA_HF_INDICATOR_VALUE =
            "android.bluetooth.headset.extra.HF_INDICATORS_IND_VALUE"
    }
}
