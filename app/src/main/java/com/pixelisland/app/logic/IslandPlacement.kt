package com.pixelisland.app.logic

import kotlin.math.abs

/** Środek otworu przedniego aparatu w pikselach ekranu. */
data class CameraHole(val centerX: Int, val centerY: Int)

/**
 * Położenie wyspy na ekranie.
 *
 * @property topPx górna krawędź wyspy
 * @property centerShiftPx przesunięcie środka wyspy względem środka ekranu
 * @property screenWidthPx szerokość ekranu
 */
data class IslandPlacement(
    val topPx: Int = 0,
    val centerShiftPx: Int = 0,
    val screenWidthPx: Int = 0,
) {
    /** Przesunięcie dla wyspy o danej szerokości, tak by szeroki panel nie wyszedł poza ekran. */
    fun shiftFor(islandWidthPx: Int): Int {
        if (screenWidthPx <= 0) return centerShiftPx
        val room = ((screenWidthPx - islandWidthPx) / 2).coerceAtLeast(0)
        return centerShiftPx.coerceIn(-room, room)
    }
}

/** Wyspa wyśrodkowana na aparacie. Bez aparatu u góry ustawia się na środku paska stanu. */
fun placeOnCamera(
    camera: CameraHole?,
    screenWidthPx: Int,
    statusBarHeightPx: Int,
    pillHeightPx: Int,
): IslandPlacement {
    val centerY = camera?.centerY ?: (statusBarHeightPx / 2)
    val shift = camera?.let { it.centerX - screenWidthPx / 2 } ?: 0
    return IslandPlacement(
        topPx = (centerY - pillHeightPx / 2).coerceAtLeast(0),
        // Różnica jednego–dwóch pikseli to zaokrąglenie, nie aparat z boku.
        centerShiftPx = if (abs(shift) <= 2) 0 else shift,
        screenWidthPx = screenWidthPx,
    )
}
