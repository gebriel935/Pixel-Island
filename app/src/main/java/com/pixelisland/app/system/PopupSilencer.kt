package com.pixelisland.app.system

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.annotation.RequiresApi
import com.pixelisland.app.data.IslandPreferences
import com.pixelisland.app.data.IslandRepository

private const val TAG = "PixelIsland"

/**
 * Wyłącza wyskakujące dymki Androida, żeby powiadomienie pokazywała tylko wyspa.
 *
 * Robi to samo, co ręczne wyłączenie „Wyświetlaj na ekranie” w ustawieniach aplikacji: obniża ważność kanału
 * o jeden stopień. Dźwięk, wibracja i wpis na liście powiadomień zostają. Kanał poznajemy dopiero z powiadomienia,
 * więc pierwszy dymek z każdego kanału jeszcze się pokaże. Rozmów, budzików i wszystkiego, co otwiera się na cały
 * ekran, nie ruszamy.
 */
class PopupSilencer(private val service: NotificationListenerService) {

    private val enabled: Boolean get() = IslandRepository.state.value.options.hideSystemPopups

    /** Po połączeniu albo zmianie ustawienia: ucisza to, co już jest na liście, albo przywraca dymki. */
    fun sync() {
        if (!enabled) return restoreAll()
        val ranking = service.currentRanking
        service.activeNotifications.orEmpty().forEach { onPosted(it, ranking) }
    }

    fun onPosted(sbn: StatusBarNotification, rankingMap: NotificationListenerService.RankingMap?) {
        if (!enabled || sbn.user != Process.myUserHandle() || sbn.packageName in UNTOUCHED) return
        val ranking = NotificationListenerService.Ranking()
        if (rankingMap?.getRanking(sbn.key, ranking) != true) return
        val channel = ranking.channel ?: return
        val id = idOf(sbn.packageName, channel.id)
        if (needsPopup(sbn.notification)) {
            // Z tego samego kanału przychodzą też rozmowy albo budziki, więc oddajemy mu dymki na stałe.
            if (id in load(QUIETED)) restore(id)
            save(KEPT, load(KEPT) + id)
            return
        }
        if (channel.importance < NotificationManager.IMPORTANCE_HIGH || id in load(KEPT)) return
        // Po ręcznej zmianie w ustawieniach telefonu decyduje użytkownik.
        if (id in load(QUIETED)) return
        if (setImportance(sbn.packageName, channel, NotificationManager.IMPORTANCE_DEFAULT)) {
            save(QUIETED, load(QUIETED) + id)
            Log.i(TAG, "Dymki wyłączone: ${sbn.packageName}")
        }
    }

    private fun needsPopup(notification: Notification): Boolean =
        notification.fullScreenIntent != null ||
            notification.category == Notification.CATEGORY_CALL ||
            notification.category == Notification.CATEGORY_ALARM

    private fun restoreAll() = load(QUIETED).forEach(::restore)

    private fun restore(id: String) {
        val (packageName, channelId) = id.split(SEPARATOR, limit = 2)
        val channel = try {
            service.getNotificationChannels(packageName, Process.myUserHandle()).orEmpty().firstOrNull { it.id == channelId }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nie można odczytać kanałów: $packageName", e)
            return
        }
        // Kanału może już nie być, a ważność zmienioną ręcznie zostawiamy.
        val changedByUs = channel?.importance == NotificationManager.IMPORTANCE_DEFAULT
        if (channel != null && changedByUs && !setImportance(packageName, channel, NotificationManager.IMPORTANCE_HIGH)) return
        save(QUIETED, load(QUIETED) - id)
    }

    private fun setImportance(packageName: String, channel: NotificationChannel, importance: Int): Boolean = try {
        channel.importance = importance
        service.updateNotificationChannel(packageName, Process.myUserHandle(), channel)
        true
    } catch (e: RuntimeException) {
        // Zwykle brak zgody „urządzenia towarzyszącego”: użytkownik ją cofnął albo wygasła.
        Log.w(TAG, "Nie można zmienić dymków: $packageName", e)
        false
    }

    private fun idOf(packageName: String, channelId: String) = packageName + SEPARATOR + channelId
    private fun load(key: String) = IslandRepository.loadChannels(key)
    private fun save(key: String, channels: Set<String>) = IslandRepository.saveChannels(key, channels)

    private companion object {
        const val SEPARATOR = "\n"
        val UNTOUCHED = setOf("com.pixelisland.app", "android", "com.android.systemui")
        const val QUIETED = IslandPreferences.KEY_QUIETED_CHANNELS
        const val KEPT = IslandPreferences.KEY_KEPT_CHANNELS
    }
}

/**
 * Android pozwala zmieniać kanały innych aplikacji tylko tym, które użytkownik połączył z „urządzeniem towarzyszącym”.
 * Wybiera je sam spośród sparowanych (np. słuchawki, których baterię i tak pokazuje wyspa), a system prosi o zgodę.
 */
object PopupConsent {

    class Device(val name: String, val address: String)

    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun isGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && try {
            manager(context)?.myAssociations.orEmpty().isNotEmpty()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nie można odczytać zgody na dymki", e)
            false
        }

    /** Sparowane urządzenia Bluetooth. Wymaga zgody na urządzenia w pobliżu. */
    @SuppressLint("MissingPermission")
    fun pairedDevices(context: Context): List<Device> = try {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
            .map { Device(it.name ?: it.address, it.address) }
            .sortedBy { it.name.lowercase() }
    } catch (e: SecurityException) {
        Log.w(TAG, "Brak zgody na urządzenia w pobliżu", e)
        emptyList()
    }

    /** @param onAsk pytanie systemu do pokazania; [onResult] mówi, czy zgoda jest */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun request(context: Context, device: Device, onAsk: (IntentSender) -> Unit, onResult: (Boolean) -> Unit) {
        val manager = manager(context) ?: return onResult(false)
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().setAddress(device.address).build())
            .setSingleDevice(true)
            .build()
        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = onAsk(intentSender)
            override fun onAssociationCreated(associationInfo: AssociationInfo) = onResult(true)
            override fun onFailure(error: CharSequence?) {
                Log.w(TAG, "Brak zgody na dymki: $error")
                onResult(false)
            }
        }
        try {
            manager.associate(request, context.mainExecutor, callback)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nie można poprosić o zgodę na dymki", e)
            onResult(false)
        }
    }

    private fun manager(context: Context) = context.getSystemService(CompanionDeviceManager::class.java)
}
