package com.pixelisland.app.island

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.MediaInfo

/** Muzyka i inne odtwarzacze. */
internal object MediaFeature : IslandFeature {
    override val title = R.string.media
    override val icon = Icons.Rounded.MusicNote

    override fun extraWidth(state: IslandState) = 46

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            horizontalPadding = 7.dp,
            start = {
                Picture(
                    state.media.artwork, icon, state.appearance.collapsedHeight.dp - 12.dp, RoundedCornerShape(7.dp),
                    tint = accent,
                )
            },
            end = { PlayingBars(accent, Modifier.padding(end = 4.dp)) },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        Picture(state.media.artwork, icon, size, CircleShape, tint = accent)
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        MediaIsland(state.media, state, accent, actions)
    }
}

@Composable
private fun MediaIsland(media: MediaInfo, state: IslandState, accent: Color, actions: IslandActions) {
    var choosingSleep by remember { mutableStateOf(false) }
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
                if (!media.isSample) SleepButton(state.musicSleepAt) { choosingSleep = !choosingSleep }
            }
        }
        if (media.durationMs > 0L) MediaProgress(media, actions)
        MediaButtons(media, actions)
        if (choosingSleep) SleepChoices(state.musicSleepAt > 0L, actions) { choosingSleep = false }
    }
}

/** Księżyc, a gdy muzyka ma ucichnąć, także ile minut zostało. */
@Composable
private fun SleepButton(sleepAt: Long, onClick: () -> Unit) {
    val active = sleepAt > 0L
    if (active) {
        val now by rememberNow(true, 1_000L, SystemClock::elapsedRealtime)
        val minutes = ((sleepAt - now).coerceAtLeast(0L) + 59_999L) / 60_000L
        OneLine(
            stringResource(R.string.minutes_short, minutes.toInt()),
            Modifier.padding(start = 10.dp),
            IslandColors.Indigo,
            small = true,
        )
    }
    RoundButton(
        Icons.Rounded.Bedtime, stringResource(R.string.media_sleep), onClick,
        container = Color.Transparent,
        content = if (active) IslandColors.Indigo else IslandColors.TextMuted,
    )
}

@Composable
private fun SleepChoices(active: Boolean, actions: IslandActions, onChosen: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(15, 30, 60).forEach { minutes ->
            TextButtonPill(
                stringResource(R.string.minutes_short, minutes),
                {
                    actions.startMusicSleep(minutes * 60_000L)
                    onChosen()
                },
                Modifier.weight(1f),
                container = IslandColors.Indigo.copy(alpha = 0.3f),
                content = IslandColors.Indigo,
            )
        }
        if (active) {
            TextButtonPill(
                stringResource(R.string.media_sleep_off),
                {
                    actions.stopMusicSleep()
                    onChosen()
                },
                Modifier.weight(1f),
            )
        }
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
