package com.pixelisland.app.system

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Log
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.data.TorchControls
import com.pixelisland.app.model.TorchInfo
import kotlin.math.roundToInt

/**
 * Latarka: stan, włączanie i jasność. Działa bez dostępu do aparatu, bo Android
 * udostępnia samą lampę osobno. Jasność można regulować od Androida 13, jeśli telefon to potrafi.
 */
class TorchMonitor(context: Context) : TorchControls {

    private val manager = context.getSystemService(CameraManager::class.java)
    private var cameraId: String? = null
    private var maxLevel = 1
    private var startLevel = 1

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id == cameraId) publish(enabled, if (enabled) readLevel(id) else IslandRepository.state.value.torch.level)
        }

        override fun onTorchStrengthLevelChanged(id: String, newLevel: Int) {
            if (id == cameraId) publish(on = true, level = newLevel)
        }

        override fun onTorchModeUnavailable(id: String) {
            // Aparat jest właśnie używany i lampa należy do niego.
            if (id == cameraId) publish(on = false, level = IslandRepository.state.value.torch.level)
        }
    }

    fun start() {
        try {
            val id = manager.cameraIdList.firstOrNull { hasLamp(manager.getCameraCharacteristics(it)) } ?: return
            cameraId = id
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val lens = manager.getCameraCharacteristics(id)
                maxLevel = lens.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                startLevel = lens.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
            }
            Log.i(TAG, "Latarka: poziomy 1-$maxLevel")
            publish(on = false, level = startLevel)
            manager.registerTorchCallback(callback, null)
            IslandRepository.torchControls = this
        } catch (e: CameraAccessException) {
            Log.w(TAG, "Latarka jest niedostępna", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Latarka jest niedostępna", e)
        }
    }

    fun stop() {
        manager.unregisterTorchCallback(callback)
        if (IslandRepository.torchControls === this) IslandRepository.torchControls = null
        IslandRepository.setTorch(TorchInfo())
    }

    override fun setOn(on: Boolean) = withLamp { id -> manager.setTorchMode(id, on) }

    override fun setLevel(level: Int) = withLamp { id ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxLevel > 1) {
            manager.turnOnTorchWithStrengthLevel(id, level.coerceIn(1, maxLevel))
        }
    }

    private fun withLamp(action: (String) -> Unit) {
        val id = cameraId ?: return
        try {
            action(id)
        } catch (e: CameraAccessException) {
            Log.i(TAG, "Lampa jest teraz zajęta przez aparat", e)
        } catch (e: IllegalArgumentException) {
            Log.i(TAG, "Lampa odrzuciła polecenie", e)
        }
    }

    private fun readLevel(id: String): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxLevel > 1) {
            try {
                manager.getTorchStrengthLevel(id)
            } catch (_: CameraAccessException) {
                startLevel
            }
        } else {
            1
        }

    private fun publish(on: Boolean, level: Int) = IslandRepository.setTorch(
        TorchInfo(isAvailable = true, isOn = on, level = level.coerceIn(1, maxLevel), maxLevel = maxLevel),
    )

    private fun hasLamp(lens: CameraCharacteristics): Boolean =
        lens.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
            lens.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK

    private companion object {
        const val TAG = "PixelIsland"
    }
}

/** Jasność z suwaka 0–1 na poziom lampy. */
fun TorchInfo.levelFor(fraction: Float): Int = (1 + fraction.coerceIn(0f, 1f) * (maxLevel - 1)).roundToInt()

val TorchInfo.fraction: Float
    get() = if (maxLevel > 1) (level - 1f) / (maxLevel - 1f) else 1f
