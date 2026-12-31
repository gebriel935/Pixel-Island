package com.pixelisland.app.island

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Obrazek z zapasową ikoną, gdy aplikacja go nie podała. */
@Composable
internal fun Picture(
    bitmap: Bitmap?,
    fallback: ImageVector,
    size: Dp,
    shape: Shape,
    modifier: Modifier = Modifier,
    tint: Color = IslandColors.TextMuted,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (bitmap == null) IslandColors.Raised else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(fallback, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** Okrągły przycisk. Pole dotyku ma co najmniej 44 dp, nawet gdy kółko jest mniejsze. */
@Composable
internal fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    container: Color = IslandColors.Raised,
    content: Color = IslandColors.Text,
) {
    Box(
        modifier = modifier
            .size(maxOf(size, 44.dp))
            .clip(CircleShape)
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(size).clip(CircleShape).background(container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
internal fun TextButtonPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = IslandColors.Raised,
    content: Color = IslandColors.Text,
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = IslandType.Pill, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Słupki przy grającej muzyce. Odświeżają się ok. 15 razy na sekundę, a nie 120:
 * ruch wygląda tak samo, a bateria tego nie czuje.
 */
@Composable
internal fun PlayingBars(color: Color, modifier: Modifier = Modifier) {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(66)
            phase += 0.42f
        }
    }
    Canvas(modifier.size(width = 18.dp, height = 14.dp)) {
        val bars = 4
        val gap = size.width / (bars * 2 - 1)
        repeat(bars) { index ->
            val wave = 0.5f + 0.5f * sin(phase * (1f + index * 0.23f) + index * 1.7f)
            val barHeight = size.height * (0.28f + 0.72f * wave)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * gap * 2, (size.height - barHeight) / 2),
                size = Size(gap, barHeight),
                cornerRadius = CornerRadius(gap / 2),
            )
        }
    }
}

/** Pierścień pokazujący, ile zostało: minutnik albo bateria. */
@Composable
internal fun ProgressRing(progress: Float, color: Color, size: Dp, modifier: Modifier = Modifier, width: Dp = 3.dp) {
    Canvas(modifier.size(size)) {
        val stroke = Stroke(width.toPx(), cap = StrokeCap.Round)
        val inset = width.toPx() / 2
        val arc = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
        drawArc(color.copy(alpha = 0.25f), 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
        drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), arc, style = stroke)
    }
}

/**
 * Pasek utworu. Można go dotknąć albo przeciągnąć; utwór przewija się po puszczeniu palca.
 */
@Composable
internal fun SeekBar(
    progress: Float,
    durationMs: Long,
    enabled: Boolean,
    color: Color,
    label: String,
    onSeek: (Long) -> Unit,
    onPreview: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragged by remember { mutableFloatStateOf(-1f) }
    // Odtwarzacz potwierdza przewinięcie z opóźnieniem; do tego czasu trzymamy wybrane miejsce.
    var heldUntil by remember { mutableLongStateOf(0L) }
    val seek by rememberUpdatedState(onSeek)
    val preview by rememberUpdatedState(onPreview)
    val shown = if (dragged >= 0f) dragged else progress
    val thickness by animateFloatAsState(if (dragged >= 0f) 9f else 5f, label = "seek")

    LaunchedEffect(heldUntil) {
        if (heldUntil == 0L) return@LaunchedEffect
        delay(350)
        dragged = -1f
        preview(null)
    }

    val input = if (enabled && durationMs > 0L) {
        Modifier
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val target = (offset.x / size.width).coerceIn(0f, 1f)
                    dragged = target
                    seek((target * durationMs).toLong())
                    heldUntil += 1
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> dragged = (offset.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        seek((dragged.coerceIn(0f, 1f) * durationMs).toLong())
                        heldUntil += 1
                    },
                    onDragCancel = {
                        dragged = -1f
                        preview(null)
                    },
                ) { change, _ ->
                    change.consume()
                    dragged = (change.position.x / size.width).coerceIn(0f, 1f)
                    preview((dragged * durationMs).toLong())
                }
            }
    } else {
        Modifier
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .then(input)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                if (enabled && durationMs > 0L) {
                    setProgress { target ->
                        seek((target.coerceIn(0f, 1f) * durationMs).toLong())
                        true
                    }
                }
            },
    ) {
        val height = thickness.dp.toPx()
        val top = (size.height - height) / 2
        val radius = CornerRadius(height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.2f), Offset(0f, top), Size(size.width, height), radius)
        drawRoundRect(color, Offset(0f, top), Size((size.width * shown).coerceAtLeast(height), height), radius)
    }
}
