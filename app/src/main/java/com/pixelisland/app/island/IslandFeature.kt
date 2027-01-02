package com.pixelisland.app.island

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.pixelisland.app.model.IslandActivity
import com.pixelisland.app.model.IslandState

/**
 * Pełny opis jednej funkcji wyspy: nazwa, ikona i trzy postacie (zwinięta, kółko obok, panel).
 * Ważność jest w [com.pixelisland.app.model.IslandRank], bo decyduje o niej sam stan, bez rysowania.
 */
internal interface IslandFeature {

    @get:StringRes
    val title: Int
    val icon: ImageVector

    /** O ile dp zwinięta wyspa z tą funkcją jest szersza od podstawowej. */
    fun extraWidth(state: IslandState): Int

    /** Zwinięta wyspa: treść po obu stronach aparatu. */
    @Composable
    fun Compact(state: IslandState, accent: Color)

    /** Kółko obok wyspy: sam znak rozpoznawczy, bez tekstu. */
    @Composable
    fun Circle(state: IslandState, accent: Color, size: Dp)

    /** Otwarta wyspa. */
    @Composable
    fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions)
}

internal val IslandActivity.feature: IslandFeature
    get() = when (this) {
        IslandActivity.CALL -> CallFeature
        IslandActivity.NAVIGATION -> NavigationFeature
        IslandActivity.LIVE -> LiveFeature
        IslandActivity.MEDIA -> MediaFeature
        IslandActivity.TIMER -> TimerFeature
        IslandActivity.CALENDAR -> CalendarFeature
        IslandActivity.STOPWATCH -> StopwatchFeature
        IslandActivity.TORCH -> TorchFeature
    }
