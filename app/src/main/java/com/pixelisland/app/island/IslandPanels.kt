package com.pixelisland.app.island

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.logic.formatStopwatch
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import java.util.Date

private val SidePadding = 18.dp

@Composable
private fun OneLine(text: String, modifier: Modifier = Modifier, color: Color = IslandColors.Text, small: Boolean = false) {
    Text(
        text,
        modifier = modifier,
        style = if (small) IslandType.Small else IslandType.Title,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

// --- Wyskakujące panele ---

@Composable
internal fun NotificationIsland(notification: NotificationInfo, state: IslandState, actions: IslandActions) {
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        CameraRow(
            state.appearance.collapsedHeight.dp,
            state.appearance.cameraGap.dp,
            horizontalPadding = SidePadding,
            start = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Picture(notification.appIcon, Icons.Rounded.Notifications, 18.dp, CircleShape)
                    OneLine(notification.appName, color = IslandColors.TextMuted, small = true)
                }
            },
            end = { OneLine(stringResource(R.string.now), color = IslandColors.TextMuted, small = true) },
        )
        NotificationBody(notification, state, actions, Modifier.padding(horizontal = SidePadding))
    }
}

@Composable
private fun NotificationBody(
    notification: NotificationInfo,
    state: IslandState,
    actions: IslandActions,
    modifier: Modifier = Modifier,
) {
    val hidden = state.hidesPrivateContent
    Column(modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(
                if (hidden) notification.appIcon else notification.picture ?: notification.appIcon,
                Icons.Rounded.Notifications,
                42.dp,
                CircleShape,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                OneLine(if (hidden) notification.appName else notification.title)
                val text = if (hidden) stringResource(R.string.content_hidden) else notification.text
                if (text.isNotBlank()) {
                    Text(
                        text,
                        style = IslandType.Body,
                        color = IslandColors.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (!hidden && notification.actions.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                notification.actions.forEach { action ->
                    TextButtonPill(action.label, { actions.runAction(notification, action) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun IncomingCallIsland(state: IslandState, actions: IslandActions) {
    val call = state.call
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        CameraRow(
            state.appearance.collapsedHeight.dp,
            state.appearance.cameraGap.dp,
            horizontalPadding = SidePadding,
            start = { OneLine(call.appName, color = IslandColors.TextMuted, small = true) },
            end = { Icon(Icons.Rounded.Call, contentDescription = null, tint = IslandColors.Green, modifier = Modifier.size(16.dp)) },
        )
        CallRow(call, stringResource(R.string.call_incoming), actions, Modifier.padding(horizontal = SidePadding))
    }
}

@Composable
private fun CallRow(call: CallInfo, status: String, actions: IslandActions, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Picture(call.avatar, Icons.Rounded.Person, 46.dp, CircleShape)
        Column(Modifier.weight(1f)) {
            OneLine(call.callerName)
            Text(status, style = IslandType.Body.tabular(), color = IslandColors.TextMuted, maxLines = 1)
        }
        // Przyciski tylko wtedy, gdy telefon naprawdę pozwala odebrać lub odrzucić z powiadomienia.
        if (call.declineIntent != null || call.isSample) {
            RoundButton(
                Icons.Rounded.CallEnd,
                stringResource(if (call.isIncoming) R.string.call_decline else R.string.call_end),
                { actions.decline(call) },
                size = 48.dp,
                container = IslandColors.Red,
                content = Color.Black,
            )
        }
        if (call.isIncoming && (call.answerIntent != null || call.isSample)) {
            RoundButton(
                Icons.Rounded.Call,
                stringResource(R.string.call_answer),
                { actions.answer(call) },
                size = 48.dp,
                container = IslandColors.Green,
                content = Color.Black,
            )
        }
    }
}

@Composable
internal fun NavigationIsland(state: IslandState) {
    val navigation = state.navigation
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        CameraRow(
            state.appearance.collapsedHeight.dp,
            state.appearance.cameraGap.dp,
            horizontalPadding = SidePadding,
            start = { OneLine(navigation.distance, color = IslandColors.Green, small = true) },
            end = { OneLine(navigation.summary, color = IslandColors.TextMuted, small = true) },
        )
        NavigationRow(navigation, Modifier.padding(horizontal = SidePadding))
    }
}

@Composable
private fun NavigationRow(navigation: NavigationInfo, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Picture(navigation.maneuver, Icons.Rounded.Navigation, 46.dp, RoundedCornerShape(12.dp), tint = IslandColors.Blue)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                navigation.instruction,
                style = IslandType.Title,
                color = IslandColors.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// --- Otwarty panel ---

/**
 * Otwarty panel: pasek z godziną i baterią na wysokości aparatu, a pod nim najwyżej trzy
 * najważniejsze rzeczy, które teraz trwają.
 */
@Composable
internal fun ExpandedIsland(state: IslandState, accent: Color, actions: IslandActions) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PanelHeader(state)
        val inner = Modifier.padding(horizontal = SidePadding)
        val sections = buildList<@Composable () -> Unit> {
            if (state.call.isActive) add { CallSection(state.call, actions, inner) }
            if (state.navigation.isActive) {
                add { NavigationRow(state.navigation, inner.clickable { actions.openNavigation(state.navigation) }) }
            }
            if (state.media.isActive) add { MediaSection(state.media, accent, actions, inner) }
            if (state.timer.phase != TimerPhase.IDLE) add { TimerSection(state.timer, actions, inner) }
            if (state.stopwatch.isActive) add { StopwatchSection(state.stopwatch, actions, inner) }
            state.notification?.let { shown ->
                add {
                    NotificationBody(shown, state, actions, inner.clickable { actions.openNotification(shown) })
                }
            }
        }
        if (sections.isEmpty()) QuietSection(actions, inner) else sections.take(3).forEach { it() }
    }
}

@Composable
private fun PanelHeader(state: IslandState) {
    val context = LocalContext.current
    val now by rememberNow(true, 1_000L, System::currentTimeMillis)
    CameraRow(
        state.appearance.collapsedHeight.dp,
        state.appearance.cameraGap.dp,
        horizontalPadding = SidePadding,
        start = {
            Text(
                DateFormat.getTimeFormat(context).format(Date(now)),
                style = IslandType.Pill.tabular(),
                color = IslandColors.Text,
            )
        },
        end = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (state.headphones.isConnected) {
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = stringResource(R.string.headphones),
                        tint = IslandColors.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    if (state.headphones.batteryLevel in 0..100) {
                        Text("${state.headphones.batteryLevel}%", style = IslandType.Pill.tabular(), color = IslandColors.TextMuted)
                    }
                    Spacer(Modifier.width(4.dp))
                }
                val color = batteryColor(state.battery.level, state.battery.isCharging)
                if (state.battery.isCharging) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                }
                Text("${state.battery.level}%", style = IslandType.Pill.tabular(), color = color)
            }
        },
    )
}

@Composable
private fun CallSection(call: CallInfo, actions: IslandActions, modifier: Modifier) {
    val now by rememberNow(call.isOngoing, 500L, System::currentTimeMillis)
    val status = if (call.isOngoing) formatClock(call.durationAt(now)) else stringResource(R.string.call_incoming)
    CallRow(call, status, actions, modifier.clickable { actions.openCall(call) })
}

@Composable
private fun MediaSection(media: MediaInfo, accent: Color, actions: IslandActions, modifier: Modifier) {
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClickLabel = stringResource(R.string.media_open)) { actions.openPlayer(media.packageName) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picture(media.artwork, Icons.Rounded.MusicNote, 60.dp, RoundedCornerShape(16.dp), tint = accent)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                OneLine(media.title)
                Text(media.artist, style = IslandType.Body, color = IslandColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (media.isPlaying) PlayingBars(accent, Modifier.padding(horizontal = 6.dp))
        }

        if (media.durationMs > 0L) {
            val now by rememberNow(media.isPlaying, 500L, SystemClock::elapsedRealtime)
            var previewMs by remember { mutableStateOf<Long?>(null) }
            SeekBar(
                progress = media.progressAt(now),
                durationMs = media.durationMs,
                enabled = media.canSeek,
                color = accent,
                label = stringResource(R.string.media_position),
                onSeek = actions::seekTo,
                onPreview = { previewMs = it },
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    formatClock(previewMs ?: media.positionAt(now)),
                    style = IslandType.Small.tabular(),
                    color = IslandColors.TextMuted,
                )
                Text(formatClock(media.durationMs), style = IslandType.Small.tabular(), color = IslandColors.TextMuted)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(
                Icons.Rounded.SkipPrevious, stringResource(R.string.media_previous), actions::previousTrack,
                size = 48.dp, iconSize = 30.dp, container = Color.Transparent,
            )
            RoundButton(
                if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (media.isPlaying) R.string.media_pause else R.string.media_play),
                actions::playPause,
                size = 56.dp, iconSize = 30.dp, container = accent, content = accent.readableContent(),
            )
            RoundButton(
                Icons.Rounded.SkipNext, stringResource(R.string.media_next), actions::nextTrack,
                size = 48.dp, iconSize = 30.dp, container = Color.Transparent,
            )
        }
    }
}

@Composable
private fun TimerSection(timer: TimerInfo, actions: IslandActions, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val now by rememberNow(timer.phase == TimerPhase.RUNNING, 250L, SystemClock::elapsedRealtime)
        ProgressRing(timer.progressAt(now), IslandColors.Amber, 36.dp, width = 4.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            formatCountdown(timer.remainingAt(now)),
            modifier = Modifier.weight(1f),
            style = IslandType.Clock.tabular(),
            color = IslandColors.Amber,
        )
        if (timer.isActive) {
            RoundButton(Icons.Rounded.Add, stringResource(R.string.timer_add_minute), actions::addMinute)
            Spacer(Modifier.width(6.dp))
            RoundButton(
                if (timer.phase == TimerPhase.RUNNING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (timer.phase == TimerPhase.RUNNING) R.string.pause else R.string.resume),
                actions::toggleTimer,
            )
            Spacer(Modifier.width(6.dp))
        }
        RoundButton(Icons.Rounded.Close, stringResource(R.string.timer_stop), actions::stopTimer)
    }
}

@Composable
private fun StopwatchSection(stopwatch: StopwatchInfo, actions: IslandActions, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val now by rememberNow(stopwatch.isRunning, 50L, SystemClock::elapsedRealtime)
        Text(
            formatStopwatch(stopwatch.elapsedAt(now)),
            modifier = Modifier.weight(1f),
            style = IslandType.Clock.tabular(),
            color = IslandColors.Blue,
        )
        if (stopwatch.isRunning) {
            RoundButton(Icons.Rounded.Flag, stringResource(R.string.stopwatch_lap), actions::recordLap)
        } else {
            RoundButton(Icons.Rounded.Refresh, stringResource(R.string.reset), actions::resetStopwatch)
        }
        Spacer(Modifier.width(6.dp))
        RoundButton(
            if (stopwatch.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            stringResource(if (stopwatch.isRunning) R.string.pause else R.string.resume),
            actions::toggleStopwatch,
        )
    }
}

/** Gdy nic się nie dzieje, panel daje szybki minutnik zamiast pustych przycisków odtwarzacza. */
@Composable
private fun QuietSection(actions: IslandActions, modifier: Modifier) {
    Column(modifier.padding(top = 4.dp)) {
        OneLine(stringResource(R.string.quick_timer))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 5, 10, 25).forEach { minutes ->
                TextButtonPill(
                    stringResource(R.string.minutes_short, minutes),
                    { actions.startTimer(minutes * 60_000L) },
                    Modifier.weight(1f),
                )
            }
        }
    }
}
