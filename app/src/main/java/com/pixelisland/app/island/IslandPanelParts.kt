package com.pixelisland.app.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.model.IslandState

internal val Side = 18.dp
internal val PictureSize = 48.dp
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

/** Niski, szeroki panel: jeden rząd, a otwór aparatu wypada w pustym miejscu u góry. */
@Composable
internal fun WideRow(state: IslandState, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(state.appearance.collapsedHeight.dp + 50.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun PanelTop(state: IslandState, start: String, end: String) = CameraRow(
    state.appearance.collapsedHeight.dp,
    state.appearance.cameraGap.dp,
    horizontalPadding = Side + 4.dp,
    start = { Label(start) },
    end = { Label(end) },
)
