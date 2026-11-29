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
import android.view.Gravity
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

    private var activeWindowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var isUsingAccessibilityLayer: Boolean = false
    private var layoutObserverJob: Job? = null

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
        }
        ContextCompat.registerReceiver(
            this,
            systemEventsReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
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
     * Tworzy lub podnosi warstwę okna nakładki.
     *
     * Kluczowe poprawki dla klikalności na pasku statusu wokół kamery Pixel 9a (Android 17):
     * 1. Jeśli IslandAccessibilityService jest aktywny, używamy jego kontekstu WindowManager
     *    oraz typu TYPE_ACCESSIBILITY_OVERLAY (warstwa Z-order 22, znajdująca się POWYŻEJ
     *    systemowego paska statusu TYPE_STATUS_BAR na warstwie 15). Dzięki temu InputDispatcher
     *    kieruje dotyk w obszarze kamery bezpośrednio do wyspy zamiast do SystemUI.
     * 2. Usunięto FLAG_LAYOUT_NO_LIMITS (która rozsynchronizowuje ramkę dotyku InputWindowHandle
     *    względem widoku w obszarze systemowych pasków) i zastąpiono ją jawnym wyzerowaniem
     *    wcięć systemowych: fitInsetsTypes = 0 oraz fitInsetsSides = 0 wraz z
     *    FLAG_LAYOUT_IN_SCREEN, FLAG_LAYOUT_INSET_DECOR i LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS.
     * 3. Synchronizujemy rozmiar okna WindowManager po każdej zmianie wymiarów ComposeView,
     *    aby obszar dotykowy (touchableRegion) zawsze odpowiadał 1:1 aktualnej wielkości wyspy.
     */
    private fun setupOrUpgradeOverlayWindow() {
        val accessibilityService = IslandAccessibilityService.activeInstance
        val wantAccessibilityLayer = accessibilityService != null

        // Jeśli okno już istnieje na właściwej warstwie, nie twórz go ponownie
        if (composeView != null && isUsingAccessibilityLayer == wantAccessibilityLayer) {
            return
        }

        // Usuń poprzednie okno przed przełączeniem warstwy (np. z APPLICATION_OVERLAY na ACCESSIBILITY_OVERLAY)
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
                // Krytyczne na Androidzie 11-17: blokuje przesuwanie okna w dół przez pasek statusu
                // oraz zachowuje pełną klikalność InputWindowHandle wewnątrz obszaru cutout/statusBar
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
                    onOverlaySizeChanged = {
                        // Wymusza aktualizację InputWindowHandle w WindowManager po zmianie rozmiaru wyspy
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
                )
            }
        }

        try {
            wm.addView(view, layoutParams)
            composeView = view
        } catch (_: Exception) {
            // Fallback do TYPE_APPLICATION_OVERLAY jeśli token dostępności nie był jeszcze gotowy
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
    }

    override fun onDestroy() {
        super.onDestroy()
        IslandStateRepository.setServiceRunning(false)
        layoutObserverJob?.cancel()
        serviceScope.cancel()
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
