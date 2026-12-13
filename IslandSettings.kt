package com.pixelisland.app.core.settings

/** Ustawienia wyspy zapisywane na stałe (DataStore). Wszystkie wymiary są w dp. */
data class IslandSettings(
    /** Czy wyspa ma być widoczna, gdy usługa dostępności działa. */
    val enabled: Boolean = DEFAULT_ENABLED,
    /** Szerokość zwiniętej wyspy. */
    val collapsedWidthDp: Int = DEFAULT_WIDTH_DP,
    /** Wysokość zwiniętej wyspy. */
    val collapsedHeightDp: Int = DEFAULT_HEIGHT_DP,
    /** Ręczna korekta położenia w pionie (dodatnia = niżej). */
    val verticalOffsetDp: Int = DEFAULT_OFFSET_DP,
) {
    companion object {
        const val DEFAULT_ENABLED = true
        const val DEFAULT_WIDTH_DP = 100
        const val DEFAULT_HEIGHT_DP = 32
        const val DEFAULT_OFFSET_DP = 0

        val WIDTH_RANGE_DP: IntRange = 60..220
        val HEIGHT_RANGE_DP: IntRange = 24..56
        val OFFSET_RANGE_DP: IntRange = -16..16
    }
}
