package com.pixelisland.app.island

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase

/** Minutnik. */
internal object TimerFeature : IslandFeature {
    override val title = R.string.timer
    override val icon = Icons.Rounded.Timelapse

    override fun extraWidth(state: IslandState) = 62

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            start = { TimerRing(state, 20.dp) },
            end = {
                val now by rememberNow(state.timer.isActive, 250L, SystemClock::elapsedRealtime)
                Label(formatCountdown(state.timer.remainingAt(now)), IslandColors.Orange)
            },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        TimerRing(state, size - 1.dp)
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        TimerIsland(state.timer, state, actions)
    }
}

@Composable
private fun TimerRing(state: IslandState, size: Dp) {
    val now by rememberNow(state.timer.isActive, 500L, SystemClock::elapsedRealtime)
    ProgressRing(state.timer.progressAt(now), IslandColors.Orange, size)
}

@Composable
private fun TimerIsland(timer: TimerInfo, state: IslandState, actions: IslandActions) {
    val now by rememberNow(timer.phase == TimerPhase.RUNNING, 250L, SystemClock::elapsedRealtime)
    val running = timer.phase == TimerPhase.RUNNING
    WideRow(state) {
        RoundButton(
            if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            stringResource(if (running) R.string.pause else R.string.resume),
            actions::toggleTimer,
            size = 48.dp, iconSize = 28.dp,
            container = IslandColors.Orange.copy(alpha = 0.3f), content = IslandColors.Orange,
        )
        Spacer(Modifier.width(8.dp))
        RoundButton(Icons.Rounded.Close, stringResource(R.string.timer_stop), actions::stopTimer, size = 48.dp, iconSize = 26.dp)
        Spacer(Modifier.width(8.dp))
        PlusMinute(actions::addMinute)
        Spacer(Modifier.weight(1f))
        Text(
            formatCountdown(timer.remainingAt(now)),
            style = IslandType.Digits.tabular(),
            color = IslandColors.Orange,
            maxLines = 1,
            modifier = Modifier.padding(top = 3.dp, end = 4.dp),
        )
    }
}

@Composable
private fun PlusMinute(onClick: () -> Unit) {
    val label = stringResource(R.string.timer_add_minute)
    Box(
        Modifier
            .size(48.dp)
            .pressable(label, onClick)
            .clip(CircleShape)
            .background(IslandColors.Raised)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text("+1", style = IslandType.Title, color = IslandColors.Text)
    }
}
