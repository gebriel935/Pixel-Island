package com.pixelisland.app.island

import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.logic.formatStopwatch
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.StopwatchInfo

/** Stoper. */
internal object StopwatchFeature : IslandFeature {
    override val title = R.string.stopwatch
    override val icon = Icons.Rounded.Timer

    override fun extraWidth(state: IslandState) = 62

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            start = { SmallIcon(icon, IslandColors.Yellow) },
            end = {
                val now by rememberNow(state.stopwatch.isRunning, 200L, SystemClock::elapsedRealtime)
                Label(formatClock(state.stopwatch.elapsedAt(now)), IslandColors.Yellow)
            },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        SmallIcon(icon, IslandColors.Yellow)
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        StopwatchIsland(state.stopwatch, state, actions)
    }
}

@Composable
private fun StopwatchIsland(stopwatch: StopwatchInfo, state: IslandState, actions: IslandActions) {
    val now by rememberNow(stopwatch.isRunning, 50L, SystemClock::elapsedRealtime)
    WideRow(state) {
        RoundButton(
            if (stopwatch.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            stringResource(if (stopwatch.isRunning) R.string.pause else R.string.resume),
            actions::toggleStopwatch,
            size = 48.dp, iconSize = 28.dp,
            container = IslandColors.Yellow.copy(alpha = 0.28f), content = IslandColors.Yellow,
        )
        Spacer(Modifier.width(8.dp))
        if (stopwatch.isRunning) {
            RoundButton(Icons.Rounded.Flag, stringResource(R.string.stopwatch_lap), actions::recordLap, size = 48.dp)
        } else {
            RoundButton(Icons.Rounded.Refresh, stringResource(R.string.reset), actions::resetStopwatch, size = 48.dp)
        }
        Spacer(Modifier.weight(1f))
        Text(
            formatStopwatch(stopwatch.elapsedAt(now)),
            style = IslandType.Digits.tabular(),
            color = IslandColors.Yellow,
            maxLines = 1,
            modifier = Modifier.padding(top = 3.dp, end = 4.dp),
        )
    }
}
