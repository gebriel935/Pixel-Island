package com.pixelisland.app.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.LiveInfo

/** Aktywność na żywo z innej aplikacji albo pobieranie pliku. */
internal object LiveFeature : IslandFeature {
    override val title = R.string.live
    override val icon = Icons.Rounded.Apps

    override fun extraWidth(state: IslandState) = if (state.live?.shortText.isNullOrBlank() && state.live?.hasClock != true) 36 else 66

    @Composable
    override fun Compact(state: IslandState, accent: Color) {
        val live = state.live ?: return
        CameraRow(
            state.appearance.collapsedHeight.dp, state.appearance.cameraGap.dp,
            horizontalPadding = 8.dp,
            start = { Picture(live.icon, icon, 23.dp, CircleShape) },
            end = { LiveValue(live) },
        )
    }

    @Composable
    override fun Circle(state: IslandState, accent: Color, size: Dp) {
        val live = state.live ?: return
        Box(contentAlignment = Alignment.Center) {
            val ring = live.progress
            Picture(live.icon, icon, if (ring == null) size else size - 7.dp, CircleShape)
            if (ring != null) ProgressRing(ring, IslandColors.Blue, size + 3.dp, width = 2.5.dp)
        }
    }

    @Composable
    override fun Panel(state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
        val live = state.live ?: return
        Box(Modifier.pressable { actions.openLive(live) }) { LiveIsland(live, state, width, actions) }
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
