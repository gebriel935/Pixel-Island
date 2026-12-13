package com.pixelisland.app.overlay

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import kotlin.math.roundToInt

/** Pomocnicze odczyty parametrów ekranu potrzebne do ustawienia wyspy przy aparacie. */
internal object ScreenMetrics {

    /**
     * Środek wycięcia na aparat (w pikselach od górnej krawędzi ekranu) albo `null`,
     * gdy ekran nie ma wycięcia u góry.
     */
    fun topCutoutCenterY(context: Context): Int? {
        val displayManager = context.getSystemService(DisplayManager::class.java) ?: return null
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val cutout = display.cutout ?: return null
        val rect = cutout.boundingRectTop
        return if (rect.isEmpty) null else rect.centerY()
    }

    /** Wysokość paska stanu w pikselach – zapasowy sposób ustawienia wyspy bez wycięcia. */
    fun statusBarHeightPx(context: Context): Int {
        val resources = context.resources
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) {
            resources.getDimensionPixelSize(id)
        } else {
            (DEFAULT_STATUS_BAR_HEIGHT_DP * resources.displayMetrics.density).roundToInt()
        }
    }

    private const val DEFAULT_STATUS_BAR_HEIGHT_DP = 24
}
