package com.pixelisland.app.data

import com.pixelisland.app.model.BatteryInfo
import com.pixelisland.app.model.HeadphonesInfo
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.PowerSource
import com.pixelisland.app.model.RingerMode
import com.pixelisland.app.model.TorchInfo

/** Latarka; podpina ją monitor zdarzeń, gdy telefon ma lampę. */
interface TorchControls {
    fun setOn(on: Boolean)
    fun setLevel(level: Int)
}

/** Stan samego telefonu: bateria, słuchawki, latarka, dźwięk i blokada. */
internal class DevicePart(private val store: IslandStore) {

    var torchControls: TorchControls? = null

    /** @param announce czy podłączenie ładowarki ma wyskoczyć (nie przy pierwszym odczycie) */
    fun setBattery(level: Int, charging: Boolean, source: PowerSource, announce: Boolean) {
        val before = store.current.battery
        val startedCharging = charging && !before.isCharging
        store.update { it.copy(battery = BatteryInfo(level, charging, source)) }
        if (!announce || !store.current.options.charging) return
        if (startedCharging) store.showPopup(IslandPopup.CHARGING, 3_500L)
        val crossedLow = LOW_BATTERY_LEVELS.any { before.level > it && level <= it }
        if (!charging && crossedLow) store.showPopup(IslandPopup.LOW_BATTERY, 4_000L)
    }

    fun setHeadphones(info: HeadphonesInfo, announce: Boolean) {
        val before = store.current.headphones
        store.update { it.copy(headphones = info) }
        val changed = before.isConnected != info.isConnected || before.name != info.name
        if (announce && changed && store.current.options.headphones) store.showPopup(IslandPopup.HEADPHONES, 3_500L)
    }

    fun setHeadphonesBattery(level: Int) {
        if (level !in 0..100) return
        store.update { it.copy(headphones = it.headphones.copy(batteryLevel = level)) }
    }

    fun setTorch(info: TorchInfo) = store.update { it.copy(torch = info) }

    fun setRinger(mode: RingerMode, announce: Boolean) {
        val changed = store.current.sound.ringer != mode
        store.update { it.copy(sound = it.sound.copy(ringer = mode)) }
        if (announce && changed && store.current.options.soundModes) store.showPopup(IslandPopup.SOUND_MODE, 2_200L)
    }

    fun setDoNotDisturb(on: Boolean, announce: Boolean) {
        val changed = store.current.sound.doNotDisturb != on
        store.update { it.copy(sound = it.sound.copy(doNotDisturb = on)) }
        if (announce && changed && store.current.options.soundModes) store.showPopup(IslandPopup.FOCUS, 2_200L)
    }

    fun setVolume(volume: Float, announce: Boolean) {
        store.update { it.copy(sound = it.sound.copy(volume = volume.coerceIn(0f, 1f))) }
        if (announce && !store.current.expanded && store.current.options.volume) store.showPopup(IslandPopup.VOLUME, 1_900L)
    }

    /**
     * Kłódka otwiera się tylko po prawdziwym odblokowaniu i nie zasłania ważniejszego komunikatu.
     * @return czy coś się zmieniło
     */
    fun setLock(locked: Boolean, secured: Boolean): Boolean {
        val before = store.current
        if (before.locked == locked && before.secured == secured) return false
        store.update { it.copy(locked = locked, secured = secured) }
        if (before.locked && !locked && before.popup == null && before.options.unlock) {
            store.showPopup(IslandPopup.UNLOCKED, 1_700L)
        }
        return true
    }

    private companion object {
        val LOW_BATTERY_LEVELS = listOf(20, 10, 5)
    }
}
