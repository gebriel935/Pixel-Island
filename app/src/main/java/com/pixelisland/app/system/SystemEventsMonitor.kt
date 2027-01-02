package com.pixelisland.app.system

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.HeadphonesInfo
import com.pixelisland.app.model.PowerSource

/** Zdarzenia z telefonu: ładowanie, słuchawki, ekran i blokada, a przez osobne klasy latarka i dźwięk. */
class SystemEventsMonitor(
    private val context: Context,
    private val onScreenChanged: (isOn: Boolean) -> Unit,
) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val torch = TorchMonitor(context)
    private val sound = SoundMonitor(context)
    private val calendar = CalendarMonitor(context)
    private var batteryKnown = false

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> readBattery(intent)
                Intent.ACTION_SCREEN_OFF -> onScreenChanged(false)
                Intent.ACTION_SCREEN_ON -> {
                    LockMonitor.refresh(context)
                    onScreenChanged(true)
                    // Odliczanie stoi, gdy telefon śpi.
                    calendar.refresh()
                }
                Intent.ACTION_USER_PRESENT -> LockMonitor.refresh(context)
            }
        }
    }

    private val headsetBatteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            IslandRepository.setHeadphonesBattery(intent.getIntExtra(EXTRA_HEADSET_BATTERY, -1))
        }
    }

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = readHeadphones(announce = true)
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = readHeadphones(announce = true)
    }

    fun start() {
        LockMonitor.refresh(context)
        readHeadphones(announce = false)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(context, systemReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        // Tę wiadomość wysyła proces Bluetooth, a nie system, więc odbiornik musi być eksportowany.
        // Jest chroniona: zwykła aplikacja nie może jej podrobić.
        ContextCompat.registerReceiver(
            context,
            headsetBatteryReceiver,
            IntentFilter(ACTION_HEADSET_BATTERY),
            ContextCompat.RECEIVER_EXPORTED,
        )
        audio.registerAudioDeviceCallback(audioCallback, null)
        torch.start()
        sound.start()
        calendar.start()
    }

    fun stop() {
        torch.stop()
        sound.stop()
        calendar.stop()
        context.unregisterReceiver(systemReceiver)
        context.unregisterReceiver(headsetBatteryReceiver)
        audio.unregisterAudioDeviceCallback(audioCallback)
    }

    private fun readBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        val source = when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            0 -> PowerSource.BATTERY
            BatteryManager.BATTERY_PLUGGED_USB -> PowerSource.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> PowerSource.WIRELESS
            else -> PowerSource.WIRED
        }
        IslandRepository.setBattery(
            level = level * 100 / scale,
            charging = source != PowerSource.BATTERY,
            source = source,
            announce = batteryKnown,
        )
        batteryKnown = true
    }

    private fun readHeadphones(announce: Boolean) {
        val device = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type in HEADPHONE_TYPES }
        val previous = IslandRepository.state.value.headphones
        val name = device?.productName?.toString()?.takeIf { it.isNotBlank() && it != Build.MODEL }
        val info = when {
            device == null -> previous.copy(isConnected = false, batteryLevel = -1)
            previous.isConnected && previous.name == name.orEmpty() -> return
            else -> HeadphonesInfo(isConnected = true, name = name.orEmpty(), batteryLevel = batteryOf(name))
        }
        if (info != previous) IslandRepository.setHeadphones(info, announce)
    }

    /**
     * Stan baterii słuchawek. Android nie ma na to publicznej metody, więc próbujemy ukrytej,
     * a gdy jej nie ma lub brakuje zgody, po prostu nie pokazujemy procentów.
     */
    @SuppressLint("MissingPermission")
    private fun batteryOf(name: String?): Int {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
        if (!allowed || name == null) return -1
        return try {
            val device = context.getSystemService(BluetoothManager::class.java)
                ?.adapter?.bondedDevices?.firstOrNull { it.name == name } ?: return -1
            val level = BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as? Int
            level?.takeIf { it in 0..100 } ?: -1
        } catch (_: ReflectiveOperationException) {
            -1
        } catch (_: SecurityException) {
            -1
        }
    }

    private companion object {
        const val ACTION_HEADSET_BATTERY = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_HEADSET_BATTERY = "android.bluetooth.device.extra.BATTERY_LEVEL"

        val HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
}
