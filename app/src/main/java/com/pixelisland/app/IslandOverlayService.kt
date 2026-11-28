package com.pixelisland.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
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
    private var composeView: ComposeView? = null
    private lateinit var layoutParams: WindowManager.LayoutParams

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

        if (Settings.canDrawOverlays(this)) {
            setupOverlayWindow()
            IslandStateRepository.setServiceRunning(true)
        } else {
            stopSelf()
        }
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

    private fun setupOverlayWindow() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        val initialAppearance = IslandStateRepository.appearance.value

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = (initialAppearance.offsetXDp * density).toInt()
            y = (initialAppearance.offsetYDp * density).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@IslandOverlayService)
            setViewTreeViewModelStoreOwner(this@IslandOverlayService)
            setViewTreeSavedStateRegistryOwner(this@IslandOverlayService)
            setContent {
                DynamicIslandOverlay()
            }
        }

        composeView = view
        windowManager.addView(view, layoutParams)

        serviceScope.launch {
            combine(
                IslandStateRepository.appearance,
                IslandStateRepository.isExpanded
            ) { appearance, _ -> appearance }.collect { appearance ->
                val currentDensity = resources.displayMetrics.density
                layoutParams.x = (appearance.offsetXDp * currentDensity).toInt()
                layoutParams.y = (appearance.offsetYDp * currentDensity).toInt()
                composeView?.let { attachedView ->
                    if (attachedView.isAttachedToWindow) {
                        windowManager.updateViewLayout(attachedView, layoutParams)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        IslandStateRepository.setServiceRunning(false)
        serviceScope.cancel()
        try {
            unregisterReceiver(systemEventsReceiver)
        } catch (_: Exception) {
        }
        composeView?.let {
            if (it.isAttachedToWindow) {
                windowManager.removeView(it)
            }
        }
        composeView = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 9001
        private const val ACTION_BLUETOOTH_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BLUETOOTH_BATTERY_LEVEL =
            "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}
