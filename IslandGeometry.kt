package com.pixelisland.app.island

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.core.settings.IslandSettings
import kotlin.math.min

/** Wymiary wyspy w stanie zwiniętym i rozwiniętym. */
data class IslandGeometry(
    val collapsedWidth: Dp,
    val collapsedHeight: Dp,
    val expandedWidth: Dp,
    val expandedHeight: Dp,
    val expandedCornerRadius: Dp,
) {
    companion object {
        private const val EXPANDED_MAX_WIDTH_DP = 372f
        private const val EXPANDED_SIDE_MARGIN_DP = 16f
        private const val EXPANDED_CORNER_RADIUS_DP = 36f

        /**
         * @param screenWidthDp szerokość ekranu w dp
         * @param contentHeightDp wysokość obszaru treści pod zwiniętą wyspą
         */
        fun from(
            settings: IslandSettings,
            screenWidthDp: Float,
            contentHeightDp: Float,
        ): IslandGeometry {
            val collapsedWidth = settings.collapsedWidthDp.toFloat()
            val collapsedHeight = settings.collapsedHeightDp.toFloat()

            val expandedWidth = min(
                screenWidthDp - 2f * EXPANDED_SIDE_MARGIN_DP,
                EXPANDED_MAX_WIDTH_DP,
            ).coerceAtLeast(collapsedWidth)
            val expandedHeight = collapsedHeight + contentHeightDp
            val cornerRadius = min(EXPANDED_CORNER_RADIUS_DP, expandedHeight / 2f)

            return IslandGeometry(
                collapsedWidth = collapsedWidth.dp,
                collapsedHeight = collapsedHeight.dp,
                expandedWidth = expandedWidth.dp,
                expandedHeight = expandedHeight.dp,
                expandedCornerRadius = cornerRadius.dp,
            )
        }
    }
}
