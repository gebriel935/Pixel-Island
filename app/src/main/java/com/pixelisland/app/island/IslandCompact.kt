package com.pixelisland.app.island

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.model.CompactContent
import com.pixelisland.app.model.IslandMode
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.compactContent

/** Układ wszystkich wąskich stanów: treść po lewej, przerwa na aparat, treść po prawej. */
@Composable
internal fun CameraRow(
    height: Dp,
    cameraGap: Dp,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 10.dp,
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(height).padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { start() }
        Spacer(Modifier.width(cameraGap))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { end() }
    }
}

@Composable
private fun Label(text: String, color: Color = IslandColors.Text) {
    Text(
        text,
        style = IslandType.Pill.tabular(),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SmallIcon(icon: ImageVector, tint: Color) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
}

@Composable
private fun IconAndLabel(icon: ImageVector, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SmallIcon(icon, tint)
        Label(text)
    }
}

/** Zwinięta wyspa. W spoczynku jest pusta: to po prostu czarny kształt wokół aparatu. */
@Composable
internal fun CompactIsland(state: IslandState, accent: Color) {
    val height = state.appearance.collapsedHeight.dp
    val gap = state.appearance.cameraGap.dp
    when (state.compactContent()) {
        CompactContent.NONE -> Box(Modifier.fillMaxWidth().height(height))

        CompactContent.CALL -> {
            val now by rememberNow(true, 500L, System::currentTimeMillis)
            CameraRow(
                height, gap,
                start = { SmallIcon(Icons.Rounded.Call, IslandColors.Green) },
                end = { Label(formatClock(state.call.durationAt(now)), IslandColors.Green) },
            )
        }

        CompactContent.NAVIGATION -> CameraRow(
            height, gap,
            start = {
                Picture(state.navigation.maneuver, Icons.Rounded.Navigation, 22.dp, RoundedCornerShape(6.dp), tint = IslandColors.Blue)
            },
            end = { Label(state.navigation.distance.ifBlank { stringResource(R.string.navigation_short) }) },
        )

        CompactContent.MEDIA -> CameraRow(
            height, gap,
            horizontalPadding = 7.dp,
            start = {
                Picture(state.media.artwork, Icons.Rounded.MusicNote, height - 12.dp, RoundedCornerShape(7.dp), tint = accent)
            },
            end = {
                if (state.timer.isActive) TimerLabel(state) else PlayingBars(accent, Modifier.padding(end = 4.dp))
            },
        )

        CompactContent.TIMER -> CameraRow(
            height, gap,
            start = {
                val now by rememberNow(state.timer.isActive, 500L, SystemClock::elapsedRealtime)
                ProgressRing(state.timer.progressAt(now), IslandColors.Amber, 18.dp)
            },
            end = { TimerLabel(state) },
        )

        CompactContent.STOPWATCH -> CameraRow(
            height, gap,
            start = { SmallIcon(Icons.Rounded.Timer, IslandColors.Blue) },
            end = {
                val now by rememberNow(state.stopwatch.isRunning, 200L, SystemClock::elapsedRealtime)
                Label(formatClock(state.stopwatch.elapsedAt(now)), IslandColors.Blue)
            },
        )

        CompactContent.BATTERY -> {
            val color = batteryColor(state.battery.level, state.battery.isCharging)
            CameraRow(
                height, gap,
                start = { ProgressRing(state.battery.level / 100f, color, 18.dp) },
                end = { Label("${state.battery.level}%") },
            )
        }
    }
}

@Composable
private fun TimerLabel(state: IslandState) {
    val now by rememberNow(state.timer.isActive, 250L, SystemClock::elapsedRealtime)
    Label(formatCountdown(state.timer.remainingAt(now)), IslandColors.Amber)
}

internal fun batteryColor(level: Int, charging: Boolean): Color = when {
    charging -> IslandColors.Green
    level <= 20 -> IslandColors.Red
    else -> IslandColors.Text
}

/** Krótkie komunikaty mieszczące się na wysokości aparatu. */
@Composable
internal fun PillIsland(mode: IslandMode, state: IslandState, actions: IslandActions) {
    val height = state.appearance.collapsedHeight.dp
    val gap = state.appearance.cameraGap.dp
    when (mode) {
        IslandMode.Headphones -> CameraRow(
            height, gap,
            horizontalPadding = 12.dp,
            start = {
                IconAndLabel(
                    Icons.Rounded.Headphones,
                    if (state.headphones.isConnected) IslandColors.Blue else IslandColors.TextMuted,
                    state.headphones.name.ifBlank { stringResource(R.string.headphones) },
                )
            },
            end = {
                val battery = state.headphones.batteryLevel
                when {
                    !state.headphones.isConnected -> Label(stringResource(R.string.disconnected), IslandColors.TextMuted)
                    battery in 0..100 -> Label("$battery%", IslandColors.Green)
                    else -> Label(stringResource(R.string.connected), IslandColors.Green)
                }
            },
        )

        IslandMode.Charging -> CameraRow(
            height, gap,
            horizontalPadding = 12.dp,
            start = { IconAndLabel(Icons.Rounded.Bolt, IslandColors.Green, stringResource(R.string.charging)) },
            end = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label("${state.battery.level}%", IslandColors.Green)
                    ProgressRing(state.battery.level / 100f, IslandColors.Green, 18.dp)
                }
            },
        )

        IslandMode.TimerFinished -> CameraRow(
            height, gap,
            horizontalPadding = 12.dp,
            start = { IconAndLabel(Icons.Rounded.Timer, IslandColors.Amber, stringResource(R.string.timer_done_title)) },
            end = { Label(stringResource(R.string.timer_tap_to_stop), IslandColors.Amber) },
        )

        else -> Unit
    }
}
