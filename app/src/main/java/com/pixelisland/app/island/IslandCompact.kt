package com.pixelisland.app.island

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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
import com.pixelisland.app.model.IslandActivity
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.RingerMode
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
internal fun SmallIcon(icon: ImageVector, tint: Color, size: Dp = 20.dp) {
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
    if (activity != null) {
        // key: przy zmianie funkcji jej zapamiętany stan (np. zegar) zaczyna się od nowa.
        key(activity) { activity.feature.Compact(state, accent) }
        return
    }
    val height = state.appearance.collapsedHeight.dp
    if (state.options.batteryWhenIdle) {
        val color = batteryColor(state.battery.level, state.battery.isCharging)
        CameraRow(
            height, state.appearance.cameraGap.dp,
            start = { BatteryGlyph(state.battery.level, color) },
            end = { Label("${state.battery.level}%", color) },
        )
    } else {
        // Mała kropka: czekają nieotwarte powiadomienia.
        CameraRow(height, state.appearance.cameraGap.dp, horizontalPadding = 15.dp, start = {}, end = {
            if (state.inbox.isNotEmpty()) Box(Modifier.size(7.dp).clip(CircleShape).background(IslandColors.Blue))
        })
    }
}

@Composable
internal fun LevelBar(level: Float, color: Color, width: Dp, modifier: Modifier = Modifier, thickness: Dp = 6.dp) {
    Box(modifier.width(width).height(thickness).clip(CircleShape).background(color.copy(alpha = 0.28f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(level.coerceIn(0f, 1f)).clip(CircleShape).background(color))
    }
}

/** Druga aktywność w kółku obok wyspy. */
@Composable
internal fun SecondIsland(activity: IslandActivity, state: IslandState, accent: Color) {
    key(activity) { activity.feature.Circle(state, accent, size = state.appearance.collapsedHeight.dp - 12.dp) }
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

        IslandPopup.SNOOZED -> ToastRow(
            state,
            start = { SmallIcon(Icons.Rounded.Snooze, IslandColors.Indigo) },
            end = { Label(stringResource(R.string.snoozed)) },
        )

        IslandPopup.REMINDER_SET -> ToastRow(
            state,
            start = { SmallIcon(Icons.Rounded.NotificationsActive, IslandColors.Blue) },
            end = { Label(stringResource(R.string.reminder_set)) },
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
    start = { IconAndLabel(Icons.Rounded.Timer, IslandColors.Orange, state.timer.label.ifEmpty { stringResource(R.string.timer_done_title) }) },
    end = { Label(stringResource(R.string.timer_tap_to_stop), IslandColors.Orange) },
)

/** Szerokość zwiniętej wyspy. Rośnie na boki od kształtu spoczynkowego, zawsze symetrycznie względem aparatu. */
internal fun compactWidth(activity: IslandActivity?, state: IslandState): Int {
    val idle = state.appearance.collapsedWidth
    val base = maxOf(idle, 96)
    return when {
        activity != null -> base + activity.feature.extraWidth(state)
        state.options.batteryWhenIdle -> base + 30
        else -> idle
    }
}

internal fun toastWidth(popup: IslandPopup, state: IslandState): Int = maxOf(state.appearance.collapsedWidth, 96) + when (popup) {
    IslandPopup.UNLOCKED -> 30
    IslandPopup.FOCUS, IslandPopup.SOUND_MODE, IslandPopup.REPLY_SENT, IslandPopup.SNOOZED,
    IslandPopup.REMINDER_SET -> 104
    IslandPopup.VOLUME -> 108
    IslandPopup.LOW_BATTERY -> 112
    IslandPopup.CHARGING -> 136
    IslandPopup.HEADPHONES -> 210
    IslandPopup.NOTIFICATION, IslandPopup.NAVIGATION -> (state.appearance.expandedWidth * 0.5f).roundToInt()
}
