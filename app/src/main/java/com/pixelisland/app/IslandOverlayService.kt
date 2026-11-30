package com.pixelisland.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.WindowManager
import androidx.annotation.RequiresApi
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
import kotlin.math.abs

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

    private var activeWindowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var isUsingAccessibilityLayer: Boolean = false
    private var layoutObserverJob: Job? = null

    private var lastSyncedWidthPx: Int = -1
    private var lastSyncedHeightPx: Int = -1

    private var telephonyManager: TelephonyManager? = null
    private var telephonyCallback: Any? = null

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
                    IslandStateRepository.updateBluetoothBatteryLevel(level)
                }
                TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                    val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
                    if (stateStr == TelephonyManager.EXTRA_STATE_IDLE) {
                        IslandStateRepository.clearNonSimulatedCallState()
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
        registerTelephonyStateCallbackIfPermitted()

        if (canCreateOverlayWindow()) {
            setupOrUpgradeOverlayWindow()
            IslandStateRepository.setServiceRunning(true)
        } else {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_UPGRADE_TO_ACCESSIBILITY_OVERLAY) {
            if (canCreateOverlayWindow()) {
                setupOrUpgradeOverlayWindow()
                IslandStateRepository.setServiceRunning(true)
            }
        }
        return START_STICKY
    }

    private fun canCreateOverlayWindow(): Boolean {
        return IslandAccessibilityService.activeInstance != null || Settings.canDrawOverlays(this)
    }

    private fun registerSystemReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(ACTION_BLUETOOTH_BATTERY_LEVEL_CHANGED)
            addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemEventsReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun registerTelephonyStateCallbackIfPermitted() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val hasPhonePerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhonePerm) return

        try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            telephonyManager = tm
            val callback = @RequiresApi(Build.VERSION_CODES.S) object :
                TelephonyCallback(),
                TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    when (state) {
                        TelephonyManager.CALL_STATE_IDLE -> {
                            IslandStateRepository.clearNonSimulatedCallState()
                        }
                        TelephonyManager.CALL_STATE_RINGING -> {
                            if (!IslandStateRepository.callInfo.value.isActive) {
                                IslandStateRepository.updateCallState(
                                    CallInfo(
                                        key = "telephony_cellular_call",
                                        status = IslandCallStatus.INCOMING,
                                        callerName = "Połączenie komórkowe",
                                        callerSubtitle = "Połączenie przychodzące",
                                        appName = "Telefon"
                                    )
                                )
                            }
                        }
                        TelephonyManager.CALL_STATE_OFFHOOK -> {
                            val current = IslandStateRepository.callInfo.value
                            if (current.isIncoming) {
                                IslandStateRepository.updateCallState(
                                    current.copy(
                                        status = IslandCallStatus.ONGOING,
                                        callerSubtitle = "Trwająca rozmowa"
                                    )
                                )
                            }
                        }
                    }
                }
            }
            tm.registerTelephonyCallback(mainExecutor, callback)
            telephonyCallback = callback
        } catch (_: Exception) {
        }
    }

    private fun unregisterTelephonyStateCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val tm = telephonyManager
            val cb = telephonyCallback as? TelephonyCallback
            if (tm != null && cb != null) {
                try {
                    tm.unregisterTelephonyCallback(cb)
                } catch (_: Exception) {
                }
            }
        }
        telephonyCallback = null
        telephonyManager = null
    }

    private fun handleBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280)

        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 100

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
            temperatureCelsius = tempTenths / 10f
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

    private fun resolveBluetoothDeviceName(device: BluetoothDevice?): String {
        if (device == null) return "Słuchawki Bluetooth"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasPerm = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) return "Słuchawki Bluetooth"
        }
        return try {
            device.name?.takeIf { it.isNotBlank() } ?: "Słuchawki Bluetooth"
        } catch (_: SecurityException) {
            "Słuchawki Bluetooth"
        }
    }

    private fun extractBluetoothBatteryLevel(device: BluetoothDevice?, intent: Intent): Int {
        val fromExtra = intent.getIntExtra(EXTRA_BLUETOOTH_BATTERY_LEVEL, -1)
        if (fromExtra in 0..100) return fromExtra
        if (device == null) return -1
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val result = method.invoke(device) as? Int ?: -1
            if (result in 0..100) result else -1
        } catch (_: Exception) {
            -1
        }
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

    /**
     * Tworzy lub podnosi warstwę okna nakładki wokół otworu przedniej kamery Google Pixel 9a.
     *
     * Zachowuje pozycję wyspy na samej górze ekranu (LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS,
     * fitInsetsTypes = 0, fitInsetsSides = 0) oraz pełną klikalność na pasku statusu
     * dzięki TYPE_ACCESSIBILITY_OVERLAY.
     */
    private fun setupOrUpgradeOverlayWindow() {
        val accessibilityService = IslandAccessibilityService.activeInstance
        val wantAccessibilityLayer = accessibilityService != null

        if (composeView != null && isUsingAccessibilityLayer == wantAccessibilityLayer) {
            return
        }

        removeCurrentOverlayView()

        val targetContext: Context = accessibilityService ?: this
        val wm = targetContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        activeWindowManager = wm
        isUsingAccessibilityLayer = wantAccessibilityLayer
        IslandStateRepository.setAccessibilityOverlayReady(wantAccessibilityLayer)

        val density = resources.displayMetrics.density
        val initialAppearance = IslandStateRepository.appearance.value

        val windowType = if (wantAccessibilityLayer) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        val windowFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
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
            x = (initialAppearance.offsetXDp * density).toInt()
            y = (initialAppearance.offsetYDp * density).toInt()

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
            setContent {
                DynamicIslandOverlay(
                    onOverlaySizeChanged = { widthPx, heightPx ->
                        // Synchronizuj InputWindowHandle z WindowManager z progiem histerezy,
                        // eliminując nadmiarowe wywołania IPC podczas mikro-klatek animacji
                        if (abs(widthPx - lastSyncedWidthPx) >= 4 ||
                            abs(heightPx - lastSyncedHeightPx) >= 4
                        ) {
                            lastSyncedWidthPx = widthPx
                            lastSyncedHeightPx = heightPx
                            post {
                                val currentWm = activeWindowManager
                                if (isAttachedToWindow && currentWm != null) {
                                    try {
                                        currentWm.updateViewLayout(this, layoutParams)
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        }
                    }
                )
            }
        }

        try {
            wm.addView(view, layoutParams)
            composeView = view
        } catch (_: Exception) {
            if (wantAccessibilityLayer && Settings.canDrawOverlays(this)) {
                val fallbackWm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                activeWindowManager = fallbackWm
                isUsingAccessibilityLayer = false
                IslandStateRepository.setAccessibilityOverlayReady(false)
                layoutParams.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                fallbackWm.addView(view, layoutParams)
                composeView = view
            }
        }

        layoutObserverJob?.cancel()
        layoutObserverJob = serviceScope.launch {
            combine(
                IslandStateRepository.appearance,
                IslandStateRepository.isExpanded,
                IslandStateRepository.isAccessibilityOverlayReady
            ) { appearance, expanded, a11yReady ->
                Triple(appearance, expanded, a11yReady)
            }.collect { (appearance, _, a11yReady) ->
                if (a11yReady != isUsingAccessibilityLayer && canCreateOverlayWindow()) {
                    setupOrUpgradeOverlayWindow()
                    return@collect
                }
                val currentDensity = resources.displayMetrics.density
                layoutParams.x = (appearance.offsetXDp * currentDensity).toInt()
                layoutParams.y = (appearance.offsetYDp * currentDensity).toInt()
                val currentWm = activeWindowManager
                composeView?.let { attachedView ->
                    if (attachedView.isAttachedToWindow && currentWm != null) {
                        try {
                            currentWm.updateViewLayout(attachedView, layoutParams)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    private fun removeCurrentOverlayView() {
        val currentWm = activeWindowManager
        composeView?.let { view ->
            if (view.isAttachedToWindow && currentWm != null) {
                try {
                    currentWm.removeView(view)
                } catch (_: Exception) {
                }
            }
        }
        composeView = null
        lastSyncedWidthPx = -1
        lastSyncedHeightPx = -1
    }

    override fun onDestroy() {
        super.onDestroy()
        IslandStateRepository.setServiceRunning(false)
        layoutObserverJob?.cancel()
        serviceScope.cancel()
        unregisterTelephonyStateCallback()
        try {
            unregisterReceiver(systemEventsReceiver)
        } catch (_: Exception) {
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
    }
}
