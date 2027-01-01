package com.pixelisland.app.system

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import com.pixelisland.app.logic.pickAccent

/** Nazwy i ikony aplikacji z pamięcią podręczną. */
class AppLookup(private val context: Context) {

    private val icons = LruCache<String, Bitmap>(40)

    fun label(packageName: String): String = try {
        val manager = context.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName.substringAfterLast('.')
    }

    fun icon(packageName: String): Bitmap? = icons.get(packageName) ?: try {
        context.packageManager.getApplicationIcon(packageName).toBitmap(ICON_PX, ICON_PX)
            .also { icons.put(packageName, it) }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    /** Ikona przycisku z zasobów innej aplikacji, np. serduszko odtwarzacza. */
    fun resourceIcon(packageName: String, resourceId: Int): Bitmap? {
        val key = "$packageName/$resourceId"
        icons.get(key)?.let { return it }
        return try {
            ResourcesCompat.getDrawable(context.packageManager.getResourcesForApplication(packageName), resourceId, null)
                ?.toBitmap(ACTION_ICON_PX, ACTION_ICON_PX)
                ?.also { icons.put(key, it) }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    private companion object {
        const val ICON_PX = 144
        const val ACTION_ICON_PX = 72
    }
}

/** Obrazek z powiadomienia (awatar, strzałka manewru) w rozsądnym rozmiarze. */
fun Icon.toSmallBitmap(context: Context, sizePx: Int = 144): Bitmap? = try {
    loadDrawable(context)?.toBitmap(sizePx, sizePx)
} catch (_: RuntimeException) {
    // Uszkodzona albo już niedostępna grafika cudzej aplikacji nie może wyłączyć wyspy.
    null
}

/** Okładka przycięta do rozmiaru, w jakim ją pokazujemy. */
fun Bitmap.toArtwork(maxPx: Int = 320): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxPx) return this
    val scale = maxPx.toFloat() / longest
    return Bitmap.createScaledBitmap(
        this,
        (width * scale).toInt().coerceAtLeast(1),
        (height * scale).toInt().coerceAtLeast(1),
        true,
    )
}

fun Bitmap.accentColor(): Int? {
    val readable = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
    val small = Bitmap.createScaledBitmap(readable ?: return null, SAMPLE_PX, SAMPLE_PX, true)
    val pixels = IntArray(SAMPLE_PX * SAMPLE_PX)
    small.getPixels(pixels, 0, SAMPLE_PX, 0, 0, SAMPLE_PX, SAMPLE_PX)
    return pickAccent(pixels)
}

private const val SAMPLE_PX = 24
