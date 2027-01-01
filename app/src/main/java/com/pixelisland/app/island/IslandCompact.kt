package com.pixelisland.app.island

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FlashlightOn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.model.IslandActivity
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.RingerMode
import com.pixelisland.app.system.fraction
import kotlin.math.roundToInt

/** Układ wszystkich wąskich stanów: treść po lewej, przerwa na aparat, treść po prawej. */
@Composable
internal fun CameraRow(
    height: Dp,
    cameraGap: Dp,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 11.dp,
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
internal fun Label(text: String, color: Color = IslandColors.Text) {
    Text(
        text,
        style = IslandType.Pill.tabular(),
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SmallIcon(icon: ImageVector, tint: Color, size: Dp = 20.dp) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))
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
internal fun CompactIsland(activity: IslandActivity?, state: IslandState, accent: Color) {
    val height = state.appearance.collapsedHeight.dp
    val gap = state.appearance.cameraGap.dp
    when (activity) {
        null -> if (state.options.batteryWhenIdle) {
            val color = batteryColor(state.battery.level, state.battery.isCharging)
            CameraRow(
                height, gap,
                start = { BatteryGlyph(state.battery.level, color) },
                end = { Label("${state.battery.level}%", color) },
            )
        } else {
            Box(Modifier.fillMaxWidth().height(height))
        }

        IslandActivity.CALL -> {
            val now by rememberNow(true, 500L, System::currentTimeMillis)
            CameraRow(
                height, gap,
                start = { SmallIcon(Icons.Rounded.Call, IslandColors.Green) },
                end = { Label(formatClock(state.call.durationAt(now)), IslandColors.Green) },
            )
        }

        IslandActivity.NAVIGATION -> CameraRow(
            height, gap,
            start = {
                Picture(state.navigation.maneuver, Icons.Rounded.Navigation, 23.dp, RoundedCornerShape(6.dp), tint = IslandColors.Blue)
            },
            end = { Label(state.navigation.distance.ifBlank { stringResource(R.string.navigation_short) }) },
        )

        IslandActivity.LIVE -> state.live?.let { live ->
            CameraRow(
                height, gap,
                horizontalPadding = 8.dp,
                start = { Picture(live.icon, Icons.Rounded.Apps, 23.dp, CircleShape) },
                end = { LiveValue(live) },
            )
        }

        IslandActivity.MEDIA -> CameraRow(
            height, gap,
            horizontalPadding = 7.dp,
            start = {
                Picture(state.media.artwork, Icons.Rounded.MusicNote, height - 12.dp, RoundedCornerShape(7.dp), tint = accent)
            },
            end = { PlayingBars(accent, Modifier.padding(end = 4.dp)) },
        )

        IslandActivity.TIMER -> CameraRow(
            height, gap,
            start = { TimerRing(state, 20.dp) },
            end = {
                val now by rememberNow(state.timer.isActive, 250L, SystemClock::elapsedRealtime)
                Label(formatCountdown(state.timer.remainingAt(now)), IslandColors.Orange)
            },
        )

        IslandActivity.STOPWATCH -> CameraRow(
            height, gap,
            start = { SmallIcon(Icons.Rounded.Timer, IslandColors.Yellow) },
            end = {
                val now by rememberNow(state.stopwatch.isRunning, 200L, SystemClock::elapsedRealtime)
                Label(formatClock(state.stopwatch.elapsedAt(now)), IslandColors.Yellow)
            },
        )

        IslandActivity.TORCH -> CameraRow(
            height, gap,
            start = { SmallIcon(Icons.Rounded.FlashlightOn, IslandColors.Text) },
            end = {
                if (state.torch.maxLevel > 1) {
                    LevelBar(state.torch.fraction, IslandColors.Text, 30.dp)
                } else {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(IslandColors.Text))
                }
            },
        )
    }
}

/** Czas, krótki tekst albo pierścień postępu: to, co aplikacja podała. */
@Composable
private fun LiveValue(live: LiveInfo) {
    when {
        live.shortText.isNotBlank() -> Label(live.shortText)
        live.hasClock -> {
            val now by rememberNow(true, 500L, System::currentTimeMillis)
            Label(formatClock(live.clockAt(now)))
        }
        live.progress != null -> ProgressRing(live.progress, IslandColors.Blue, 20.dp)
    }
}

@Composable
private fun TimerRing(state: IslandState, size: Dp) {
    val now by rememberNow(state.timer.isActive, 500L, SystemClock::elapsedRealtime)
    ProgressRing(state.timer.progressAt(now), IslandColors.Orange, size)
}

@Composable
internal fun LevelBar(level: Float, color: Color, width: Dp, modifier: Modifier = Modifier, thickness: Dp = 6.dp) {
    Box(modifier.width(width).height(thickness).clip(CircleShape).background(color.copy(alpha = 0.28f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(level.coerceIn(0f, 1f)).clip(CircleShape).background(color))
    }
}

/** Druga aktywność w kółku obok wyspy: sam znak rozpoznawczy, bez tekstu. */
@Composable
internal fun SecondIsland(activity: IslandActivity, state: IslandState, accent: Color) {
    val inner = state.appearance.collapsedHeight.dp - 12.dp
    when (activity) {
        IslandActivity.CALL -> SmallIcon(Icons.Rounded.Call, IslandColors.Green)
        IslandActivity.NAVIGATION ->
            Picture(state.navigation.maneuver, Icons.Rounded.Navigation, inner, CircleShape, tint = IslandColors.Blue)
        IslandActivity.LIVE -> state.live?.let { live ->
            Box(contentAlignment = Alignment.Center) {
                val ring = live.progress
                Picture(live.icon, Icons.Rounded.Apps, if (ring == null) inner else inner - 7.dp, CircleShape)
                if (ring != null) ProgressRing(ring, IslandColors.Blue, inner + 3.dp, width = 2.5.dp)
            }
        }
        IslandActivity.MEDIA -> Picture(state.media.artwork, Icons.Rounded.MusicNote, inner, CircleShape, tint = accent)
        IslandActivity.TIMER -> TimerRing(state, inner - 1.dp)
        IslandActivity.STOPWATCH -> SmallIcon(Icons.Rounded.Timer, IslandColors.Yellow)
        IslandActivity.TORCH -> SmallIcon(Icons.Rounded.FlashlightOn, IslandColors.Text)
    }
}

internal fun batteryColor(level: Int, charging: Boolean): Color = when {
    charging -> IslandColors.Green
    level <= 20 -> IslandColors.Red
    else -> IslandColors.Text
}

/** Krótkie komunikaty mieszczące się na wysokości aparatu. */
@Composable
internal fun ToastIsland(popup: IslandPopup, state: IslandState) {
    when (popup) {
        IslandPopup.HEADPHONES -> ToastRow(
            state,
            start = {
                IconAndLabel(
                    Icons.Rounded.Headphones,
                    IslandColors.Text,
                    state.headphones.name.ifBlank { stringResource(R.string.headphones) },
                )
            },
            end = {
                val battery = state.headphones.batteryLevel
                when {
                    !state.headphones.isConnected -> Label(stringResource(R.string.disconnected), IslandColors.TextMuted)
                    battery in 0..100 -> ValueAndRing(battery, if (battery <= 20) IslandColors.Red else IslandColors.Green)
                    else -> Label(stringResource(R.string.connected), IslandColors.Green)
                }
            },
        )

        IslandPopup.CHARGING -> ToastRow(
            state,
            start = { Label(stringResource(R.string.charging)) },
            end = { ValueAndBattery(state.battery.level, IslandColors.Green) },
        )

        IslandPopup.LOW_BATTERY -> ToastRow(
            state,
            start = { Label(stringResource(R.string.low_battery)) },
            end = { ValueAndBattery(state.battery.level, IslandColors.Red) },
        )

        IslandPopup.UNLOCKED -> ToastRow(state, start = { UnlockGlyph() }, end = {})

        IslandPopup.SOUND_MODE -> ToastRow(
            state,
            start = { RingerGlyph(state.sound.ringer) },
            end = {
                when (state.sound.ringer) {
                    RingerMode.SOUND -> Label(stringResource(R.string.ringer_sound))
                    RingerMode.VIBRATE -> Label(stringResource(R.string.ringer_vibrate), IslandColors.Red)
                    RingerMode.SILENT -> Label(stringResource(R.string.ringer_silent), IslandColors.Red)
                }
            },
        )

        IslandPopup.FOCUS -> ToastRow(
            state,
            start = {
                SmallIcon(Icons.Rounded.DarkMode, if (state.sound.doNotDisturb) IslandColors.Indigo else IslandColors.TextMuted)
            },
            end = {
                if (state.sound.doNotDisturb) {
                    Label(stringResource(R.string.focus_on), IslandColors.Indigo)
                } else {
                    Label(stringResource(R.string.focus_off), IslandColors.TextMuted)
                }
            },
        )

        IslandPopup.VOLUME -> ToastRow(
            state,
            start = {
                SmallIcon(
                    if (state.sound.volume > 0f) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    IslandColors.Text,
                )
            },
            end = { LevelBar(state.sound.volume, IslandColors.Text, 76.dp) },
        )

        IslandPopup.REPLY_SENT -> ToastRow(
            state,
            start = { SmallIcon(Icons.Rounded.CheckCircle, IslandColors.Green) },
            end = { Label(stringResource(R.string.reply_sent)) },
        )

        IslandPopup.NOTIFICATION, IslandPopup.NAVIGATION -> Unit
    }
}

@Composable
private fun ToastRow(state: IslandState, start: @Composable () -> Unit, end: @Composable () -> Unit) = CameraRow(
    state.appearance.collapsedHeight.dp,
    state.appearance.cameraGap.dp,
    horizontalPadding = 13.dp,
    start = start,
    end = end,
)

@Composable
private fun ValueAndBattery(level: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Label("$level%", color)
        BatteryGlyph(level, color)
    }
}

@Composable
private fun ValueAndRing(level: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Label("$level%", color)
        ProgressRing(level / 100f, color, 20.dp)
    }
}

@Composable
internal fun TimerFinishedIsland(state: IslandState) = ToastRow(
    state,
    start = { IconAndLabel(Icons.Rounded.Timer, IslandColors.Orange, stringResource(R.string.timer_done_title)) },
    end = { Label(stringResource(R.string.timer_tap_to_stop), IslandColors.Orange) },
)

/** Szerokość zwiniętej wyspy. Rośnie na boki od kształtu spoczynkowego, zawsze symetrycznie względem aparatu. */
internal fun compactWidth(activity: IslandActivity?, state: IslandState): Int {
    val idle = state.appearance.collapsedWidth
    val base = maxOf(idle, 96)
    return when (activity) {
        null -> if (state.options.batteryWhenIdle) base + 30 else idle
        IslandActivity.MEDIA -> base + 46
        IslandActivity.TORCH -> base + 40
        IslandActivity.LIVE -> if (state.live?.shortText.isNullOrBlank() && state.live?.hasClock != true) base + 36 else base + 66
        IslandActivity.CALL, IslandActivity.NAVIGATION, IslandActivity.TIMER, IslandActivity.STOPWATCH -> base + 62
    }
}

internal fun toastWidth(popup: IslandPopup, state: IslandState): Int = maxOf(state.appearance.collapsedWidth, 96) + when (popup) {
    IslandPopup.UNLOCKED -> 30
    IslandPopup.FOCUS, IslandPopup.SOUND_MODE, IslandPopup.REPLY_SENT -> 104
    IslandPopup.VOLUME -> 108
    IslandPopup.LOW_BATTERY -> 112
    IslandPopup.CHARGING -> 136
    IslandPopup.HEADPHONES -> 210
    IslandPopup.NOTIFICATION, IslandPopup.NAVIGATION -> (state.appearance.expandedWidth * 0.5f).roundToInt()
}
