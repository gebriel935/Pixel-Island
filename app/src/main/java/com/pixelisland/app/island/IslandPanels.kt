package com.pixelisland.app.island

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.logic.formatStopwatch
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.model.TorchInfo
import com.pixelisland.app.model.panels
import com.pixelisland.app.system.AppLookup
import com.pixelisland.app.system.fraction
import com.pixelisland.app.system.levelFor
import java.util.Date

private val Side = 18.dp
private val PictureSize = 48.dp
private val PictureTop = 14.dp

@Composable
internal fun OneLine(text: String, modifier: Modifier = Modifier, color: Color = IslandColors.Text, small: Boolean = false) {
    Text(
        text,
        modifier = modifier,
        style = if (small) IslandType.Small.tabular() else IslandType.Title,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Układ paneli z obrazkiem: obrazek sięga aż do wysokości aparatu, obok niego po obu stronach otworu
 * mieszczą się krótkie podpisy, a główna treść zaczyna się dopiero pod otworem.
 */
@Composable
internal fun PicturePanel(
    state: IslandState,
    width: Dp,
    topStart: String,
    topEnd: String,
    picture: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    topColor: Color = IslandColors.TextMuted,
    body: @Composable ColumnScope.() -> Unit,
) {
    val textStart = Side + PictureSize + 12.dp
    Row(modifier.fillMaxWidth().padding(start = Side, end = Side + 2.dp, top = PictureTop)) {
        picture()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth().height(state.appearance.collapsedHeight.dp - PictureTop),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val beforeCamera = (width - state.appearance.cameraGap.dp) / 2 - textStart - 4.dp
                OneLine(topStart, Modifier.widthIn(max = beforeCamera.coerceAtLeast(40.dp)), topColor, small = true)
                OneLine(topEnd, color = topColor, small = true)
            }
            body()
        }
    }
}

// --- Powiadomienia ---

@Composable
internal fun NotificationContent(
    notification: NotificationInfo,
    state: IslandState,
    width: Dp,
    maxLines: Int,
    topEnd: String = stringResource(R.string.now),
) {
    val hidden = state.hidesContent(notification.hiddenOnLock)
    PicturePanel(
        state, width,
        topStart = notification.appName,
        topEnd = topEnd,
        picture = { SenderPicture(notification, hidden) },
    ) {
        OneLine(if (hidden) notification.appName else notification.title)
        val text = if (hidden) stringResource(R.string.content_hidden) else notification.text
        if (text.isNotBlank()) {
            Text(
                text,
                style = IslandType.Body,
                color = IslandColors.Text.copy(alpha = 0.82f),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Zdjęcie nadawcy z małą ikoną aplikacji w rogu. */
@Composable
private fun SenderPicture(notification: NotificationInfo, hidden: Boolean) {
    val person = notification.picture.takeUnless { hidden }
    Box(Modifier.size(PictureSize)) {
        Picture(person ?: notification.appIcon, Icons.Rounded.Notifications, PictureSize, CircleShape)
        if (person != null && notification.appIcon != null) {
            Picture(
                notification.appIcon,
                Icons.Rounded.Notifications,
                19.dp,
                CircleShape,
                Modifier.align(Alignment.BottomEnd).border(2.dp, IslandColors.Body, CircleShape),
            )
        }
    }
}

@Composable
internal fun NotificationIsland(
    notification: NotificationInfo,
    state: IslandState,
    width: Dp,
    actions: IslandActions,
    maxLines: Int = 2,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        NotificationContent(notification, state, width, maxLines)
        val buttons = notification.actions.take(if (notification.canReply) 1 else 2)
        if (!state.hidesContent(notification.hiddenOnLock) && (notification.canReply || buttons.isNotEmpty())) {
            Row(
                Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (notification.canReply) {
                    TextButtonPill(
                        stringResource(R.string.reply), actions::startReply, Modifier.weight(1f),
                        container = IslandColors.Blue,
                    )
                }
                buttons.forEach { action ->
                    TextButtonPill(action.label, { actions.runAction(notification, action) }, Modifier.weight(1f))
                }
            }
        }
    }
}

// --- Rozmowy ---

@Composable
internal fun CallIsland(state: IslandState, actions: IslandActions) {
    val call = state.call
    val now by rememberNow(call.isOngoing, 500L, System::currentTimeMillis)
    WideRow(state) {
        Picture(call.avatar, Icons.Rounded.Person, 54.dp, CircleShape)
        Spacer(Modifier.width(12.dp))
        // Odstęp od góry trzyma dłuższe nazwisko poniżej otworu aparatu.
        Column(Modifier.weight(1f).padding(top = 14.dp)) {
            if (call.isOngoing) {
                OneLine(formatClock(call.durationAt(now)), color = IslandColors.Green, small = true)
            } else {
                OneLine(stringResource(R.string.call_incoming), color = IslandColors.TextMuted, small = true)
            }
            OneLine(call.callerName)
        }
        CallButtons(call, actions)
    }
}

/** Przyciski tylko wtedy, gdy telefon naprawdę pozwala odebrać lub odrzucić z powiadomienia. */
@Composable
private fun CallButtons(call: CallInfo, actions: IslandActions) {
    if (call.declineIntent != null || call.isSample) {
        Spacer(Modifier.width(10.dp))
        RoundButton(
            Icons.Rounded.CallEnd,
            stringResource(if (call.isIncoming) R.string.call_decline else R.string.call_end),
            { actions.decline(call) },
            size = 52.dp, iconSize = 28.dp, container = IslandColors.Red, content = Color.White,
        )
    }
    if (call.isIncoming && (call.answerIntent != null || call.isSample)) {
        Spacer(Modifier.width(12.dp))
        RoundButton(
            Icons.Rounded.Call,
            stringResource(R.string.call_answer),
            { actions.answer(call) },
            size = 52.dp, iconSize = 26.dp, container = IslandColors.Green, content = Color.White,
        )
    }
}

/** Niski, szeroki panel: jeden rząd, a otwór aparatu wypada w pustym miejscu u góry. */
@Composable
private fun WideRow(state: IslandState, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(state.appearance.collapsedHeight.dp + 50.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// --- Nawigacja i aktywności na żywo ---

@Composable
internal fun NavigationIsland(navigation: NavigationInfo, state: IslandState, width: Dp) {
    PicturePanel(
        state, width,
        topStart = navigation.distance,
        topEnd = navigation.summary,
        picture = {
            Picture(navigation.maneuver, Icons.Rounded.Navigation, PictureSize, RoundedCornerShape(14.dp), tint = IslandColors.Blue)
        },
        modifier = Modifier.padding(bottom = 20.dp),
        topColor = IslandColors.Green,
    ) {
        Text(
            navigation.instruction,
            style = IslandType.Title,
            color = IslandColors.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LiveIsland(live: LiveInfo, state: IslandState, width: Dp, actions: IslandActions) {
    val now by rememberNow(live.hasClock, 500L, System::currentTimeMillis)
    val hidden = state.hidesContent(live.hiddenOnLock)
    val progress = live.progress
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        PicturePanel(
            state, width,
            topStart = live.appName,
            topEnd = when {
                live.shortText.isNotBlank() -> live.shortText
                live.hasClock -> formatClock(live.clockAt(now))
                progress != null -> "${(progress * 100).toInt()}%"
                else -> ""
            },
            picture = { Picture(live.icon, Icons.Rounded.Apps, PictureSize, RoundedCornerShape(14.dp)) },
        ) {
            OneLine(if (hidden) live.appName else live.title)
            if (!hidden && live.text.isNotBlank()) {
                Text(
                    live.text,
                    style = IslandType.Body,
                    color = IslandColors.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (progress != null) {
            LevelBar(progress, IslandColors.Blue, width - Side * 2, Modifier.padding(start = Side, top = 14.dp), 7.dp)
        }
        if (!hidden && live.actions.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                live.actions.forEach { action ->
                    TextButtonPill(action.label, { actions.runLiveAction(action) }, Modifier.weight(1f))
                }
            }
        }
    }
}

// --- Muzyka ---

@Composable
private fun MediaIsland(media: MediaInfo, state: IslandState, accent: Color, actions: IslandActions) {
    Column(Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 16.dp, bottom = 18.dp)) {
        Row(Modifier.fillMaxWidth().pressable(stringResource(R.string.media_open)) { actions.openApp(media.packageName) }) {
            Picture(media.artwork, Icons.Rounded.MusicNote, 62.dp, RoundedCornerShape(14.dp), tint = accent)
            Spacer(Modifier.width(14.dp))
            Row(
                Modifier.weight(1f).padding(top = state.appearance.collapsedHeight.dp - 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    OneLine(media.title)
                    Text(
                        media.artist,
                        style = IslandType.Body,
                        color = IslandColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (media.isPlaying) PlayingBars(accent, Modifier.padding(start = 12.dp, end = 4.dp))
            }
        }
        if (media.durationMs > 0L) MediaProgress(media, actions)
        MediaButtons(media, actions)
    }
}

@Composable
private fun MediaProgress(media: MediaInfo, actions: IslandActions) {
    val now by rememberNow(media.isPlaying, 500L, SystemClock::elapsedRealtime)
    var previewMs by remember { mutableStateOf<Long?>(null) }
    val position = previewMs ?: media.positionAt(now)
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OneLine(formatClock(position), Modifier.widthIn(min = 32.dp), IslandColors.TextMuted, small = true)
        SeekBar(
            progress = media.progressAt(now),
            durationMs = media.durationMs,
            enabled = media.canSeek,
            color = Color.White,
            label = stringResource(R.string.media_position),
            onSeek = actions::seekTo,
            onPreview = { previewMs = it },
            modifier = Modifier.weight(1f),
        )
        OneLine(
            "-" + formatClock(media.durationMs - position),
            Modifier.widthIn(min = 32.dp),
            IslandColors.TextMuted,
            small = true,
        )
    }
}

@Composable
private fun MediaButtons(media: MediaInfo, actions: IslandActions) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CustomMediaButton(media, 0, actions)
        RoundButton(
            Icons.Rounded.FastRewind, stringResource(R.string.media_previous), actions::previousTrack,
            size = 52.dp, iconSize = 42.dp, container = Color.Transparent,
        )
        RoundButton(
            if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            stringResource(if (media.isPlaying) R.string.media_pause else R.string.media_play),
            actions::playPause,
            size = 56.dp, iconSize = 50.dp, container = Color.Transparent,
        )
        RoundButton(
            Icons.Rounded.FastForward, stringResource(R.string.media_next), actions::nextTrack,
            size = 52.dp, iconSize = 42.dp, container = Color.Transparent,
        )
        CustomMediaButton(media, 1, actions)
    }
}

/** Przycisk samego odtwarzacza (polubienie, losowo…). Gdy go nie ma, zostaje puste miejsce, a środek się nie przesuwa. */
@Composable
private fun CustomMediaButton(media: MediaInfo, index: Int, actions: IslandActions) {
    val action = media.actions.getOrNull(index)
    if (action == null) {
        Spacer(Modifier.size(44.dp))
        return
    }
    Box(
        Modifier
            .size(44.dp)
            .pressable(action.label) { actions.customMedia(action.id) }
            .semantics { contentDescription = action.label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            remember(action.icon) { action.icon.asImageBitmap() },
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

// --- Minutnik, stoper, latarka ---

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

@Composable
private fun TorchIsland(torch: TorchInfo, state: IslandState, actions: IslandActions) {
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        PanelTop(state, stringResource(R.string.torch), if (torch.isOn && torch.maxLevel > 1) "${(torch.fraction * 100).toInt()}%" else "")
        Row(
            Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(
                if (torch.isOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                stringResource(if (torch.isOn) R.string.torch_turn_off else R.string.torch_turn_on),
                { actions.setTorch(!torch.isOn) },
                size = 48.dp, iconSize = 26.dp,
                container = if (torch.isOn) Color.White else IslandColors.Raised,
                content = if (torch.isOn) Color.Black else Color.White,
            )
            Spacer(Modifier.width(12.dp))
            if (torch.maxLevel > 1) {
                CapsuleSlider(
                    value = if (torch.isOn) torch.fraction else 0f,
                    label = stringResource(R.string.torch_brightness),
                    onChange = { actions.setTorchLevel(torch.levelFor(it)) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                OneLine(stringResource(if (torch.isOn) R.string.torch_on else R.string.torch_off), Modifier.weight(1f))
            }
        }
    }
}

// --- Szybki panel ---

@Composable
private fun PanelTop(state: IslandState, start: String, end: String) = CameraRow(
    state.appearance.collapsedHeight.dp,
    state.appearance.cameraGap.dp,
    horizontalPadding = Side + 4.dp,
    start = { Label(start) },
    end = { Label(end) },
)

@Composable
private fun QuickIsland(state: IslandState, actions: IslandActions) {
    val context = LocalContext.current
    val now by rememberNow(true, 1_000L, System::currentTimeMillis)
    var choosingTime by remember { mutableStateOf(false) }
    val favorites by IslandRepository.favorites.collectAsState()

    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        CameraRow(
            state.appearance.collapsedHeight.dp,
            state.appearance.cameraGap.dp,
            horizontalPadding = Side + 4.dp,
            start = { Label(DateFormat.getTimeFormat(context).format(Date(now))) },
            end = {
                val color = batteryColor(state.battery.level, state.battery.isCharging)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label("${state.battery.level}%", color)
                    BatteryGlyph(state.battery.level, color)
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp)) {
            val tile = Modifier.weight(1f)
            if (state.torch.isAvailable) {
                QuickTile(Icons.Rounded.FlashlightOn, stringResource(R.string.torch), tile, state.torch.isOn) {
                    actions.setTorch(!state.torch.isOn)
                }
            }
            QuickTile(Icons.Rounded.Timelapse, stringResource(R.string.timer), tile, choosingTime) { choosingTime = !choosingTime }
            QuickTile(Icons.Rounded.Timer, stringResource(R.string.stopwatch), tile) {
                if (state.stopwatch.isActive) actions.expand(IslandPanel.STOPWATCH) else actions.toggleStopwatch()
            }
            if (actions.hasSystemButtons) {
                QuickTile(Icons.Rounded.Screenshot, stringResource(R.string.screenshot), tile, onClick = actions::takeScreenshot)
                QuickTile(Icons.Rounded.Lock, stringResource(R.string.lock_phone), tile, onClick = actions::lockScreen)
            }
            QuickTile(Icons.Rounded.Settings, stringResource(R.string.settings), tile, onClick = actions::openSettings)
        }
        if (choosingTime) {
            Row(
                Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(1, 5, 10, 25).forEach { minutes ->
                    TextButtonPill(
                        stringResource(R.string.minutes_short, minutes),
                        { actions.startTimer(minutes * 60_000L) },
                        Modifier.weight(1f),
                        container = IslandColors.Orange.copy(alpha = 0.3f),
                        content = IslandColors.Orange,
                    )
                }
            }
        }
        if (favorites.isNotEmpty()) FavoriteApps(favorites, actions)
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .pressable(label, onClick)
            .semantics(mergeDescendants = true) { role = Role.Button },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(if (active) Color.White else IslandColors.Raised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (active) Color.Black else Color.White, modifier = Modifier.size(25.dp))
        }
        Text(
            label,
            style = IslandType.Tile,
            color = IslandColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp),
        )
    }
}

@Composable
private fun FavoriteApps(packages: List<String>, actions: IslandActions) {
    val context = LocalContext.current
    val apps = remember { AppLookup(context.applicationContext) }
    Row(
        Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
    ) {
        packages.forEach { packageName ->
            val label = remember(packageName) { apps.label(packageName) }
            Picture(
                remember(packageName) { apps.icon(packageName) },
                Icons.Rounded.Apps,
                50.dp,
                CircleShape,
                Modifier.pressable(label) { actions.openApp(packageName) }.semantics { contentDescription = label },
            )
        }
    }
}

// --- Otwarty panel ---

/** Jedna rzecz naraz. Kropki na dole pokazują, że przesunięcie w bok prowadzi do kolejnych. */
@Composable
internal fun ExpandedIsland(panel: IslandPanel, state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
    Box(Modifier.fillMaxWidth()) {
        when (panel) {
            IslandPanel.CALL -> if (state.call.isActive) CallIsland(state, actions)
            IslandPanel.NAVIGATION -> Box(Modifier.pressable { actions.openNavigation(state.navigation) }) {
                NavigationIsland(state.navigation, state, width)
            }
            IslandPanel.LIVE -> state.live?.let { live ->
                Box(Modifier.pressable { actions.openLive(live) }) { LiveIsland(live, state, width, actions) }
            }
            IslandPanel.MEDIA -> MediaIsland(state.media, state, accent, actions)
            IslandPanel.TIMER -> TimerIsland(state.timer, state, actions)
            IslandPanel.STOPWATCH -> StopwatchIsland(state.stopwatch, state, actions)
            IslandPanel.TORCH -> TorchIsland(state.torch, state, actions)
            IslandPanel.NOTIFICATION -> state.notification?.let { shown ->
                if (state.replying) {
                    ReplyIsland(shown, state, width, actions)
                } else {
                    Box(Modifier.pressable { actions.openNotification(shown) }) {
                        NotificationIsland(shown, state, width, actions, maxLines = 7)
                    }
                }
            }
            IslandPanel.QUICK -> QuickIsland(state, actions)
        }
        val available = state.panels()
        if (available.size > 1 && !state.replying) {
            PageDots(available.size, available.indexOf(panel), Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp))
        }
    }
}

@Composable
private fun PageDots(count: Int, selected: Int, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(count) { index ->
            Box(
                Modifier.size(5.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (index == selected) 0.95f else 0.3f)),
            )
        }
    }
}
