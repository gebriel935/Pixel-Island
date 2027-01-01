package com.pixelisland.app.island

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

/** Naciśnięty element lekko maleje i przygasa. Fala z Material Design nie pasuje do czarnej wyspy. */
@Composable
internal fun Modifier.pressable(label: String? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val amount by animateFloatAsState(if (pressed) 1f else 0f, spring(0.7f, 900f), label = "press")
    return this
        .graphicsLayer {
            val scale = 1f - 0.1f * amount
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.35f * amount
        }
        .clickable(source, indication = null, onClickLabel = label, role = Role.Button, onClick = onClick)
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
            .pressable(label, onClick)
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
            .pressable(onClick = onClick)
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = IslandType.Pill, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val thickness by animateFloatAsState(if (dragged >= 0f) 12f else 7f, spring(0.7f, 500f), label = "seek")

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
            .height(32.dp)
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
        drawRoundRect(Color.White.copy(alpha = 0.24f), Offset(0f, top), Size(size.width, height), radius)
        // Wypełnienie jest przycięte do toru, więc na początku utworu nie wystaje poza zaokrąglony koniec.
        val track = Path().apply { addRoundRect(RoundRect(Rect(0f, top, size.width, top + height), radius)) }
        clipPath(track) { drawRect(color, Offset(0f, top), Size(size.width * shown, height)) }
    }
}

/** Gruby suwak w kształcie kapsuły, np. do jasności latarki. */
@Composable
internal fun CapsuleSlider(
    value: Float,
    label: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
) {
    val change by rememberUpdatedState(onChange)
    val shown by animateFloatAsState(value, spring(0.9f, 1200f), label = "capsule")
    Canvas(
        modifier
            .height(height)
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectTapGestures { change((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { pointer, _ ->
                    pointer.consume()
                    change((pointer.position.x / size.width).coerceIn(0f, 1f))
                }
            }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { target ->
                    change(target.coerceIn(0f, 1f))
                    true
                }
            },
    ) {
        drawRect(IslandColors.Raised)
        drawRect(Color.White, size = Size(size.width * shown, size.height))
    }
}
