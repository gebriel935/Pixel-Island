package com.pixelisland.app.island

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelisland.app.model.RingerMode
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Słupki przy grającej muzyce. Ok. 24 klatki na sekundę: ruch jest płynny, a bateria tego nie czuje. */
@Composable
internal fun PlayingBars(color: Color, modifier: Modifier = Modifier) {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(42)
            phase += 0.27f
        }
    }
    Canvas(modifier.size(width = 22.dp, height = 18.dp)) {
        val bars = 6
        val thickness = size.width / (bars * 1.72f - 0.72f)
        repeat(bars) { index ->
            // Dwie fale o różnym tempie, żeby słupki nie powtarzały widocznego wzoru.
            val wave = 0.5f + 0.3f * sin(phase * (1f + index * 0.19f) + index * 1.9f) +
                0.2f * sin(phase * 1.7f + index * 2.6f)
            val reach = if (index == 0 || index == bars - 1) 0.55f else 1f
            val barHeight = (size.height * reach * wave).coerceAtLeast(thickness)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * thickness * 1.72f, (size.height - barHeight) / 2),
                size = Size(thickness, barHeight),
                cornerRadius = CornerRadius(thickness / 2),
            )
        }
    }
}

/** Pierścień pokazujący, ile zostało albo ile już zrobiono. */
@Composable
internal fun ProgressRing(progress: Float, color: Color, size: Dp, modifier: Modifier = Modifier, width: Dp = 3.dp) {
    Canvas(modifier.size(size)) {
        val stroke = Stroke(width.toPx(), cap = StrokeCap.Round)
        val inset = width.toPx() / 2
        val arc = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
        drawArc(color.copy(alpha = 0.28f), 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
        if (progress > 0f) drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), arc, style = stroke)
    }
}

@Composable
internal fun BatteryGlyph(level: Int, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 27.dp, height = 13.dp)) {
        val cap = 2.dp.toPx()
        val body = Size(size.width - cap * 1.6f, size.height)
        val line = 1.2.dp.toPx()
        drawRoundRect(
            color.copy(alpha = 0.45f),
            Offset(line / 2, line / 2),
            Size(body.width - line, body.height - line),
            CornerRadius(4.2.dp.toPx()),
            style = Stroke(line),
        )
        val inset = 2.2.dp.toPx()
        val fill = (body.width - 2 * inset) * (level / 100f).coerceIn(0.06f, 1f)
        drawRoundRect(color, Offset(inset, inset), Size(fill, body.height - 2 * inset), CornerRadius(2.3.dp.toPx()))
        drawArc(
            color.copy(alpha = 0.45f), -90f, 180f, true,
            Offset(body.width - cap * 0.6f, size.height * 0.32f),
            Size(cap * 2, size.height * 0.36f),
        )
    }
}

/** Kłódka, której pałąk odskakuje przy odblokowaniu. */
@Composable
internal fun UnlockGlyph(modifier: Modifier = Modifier) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(220)
        open.animateTo(1f, spring(0.42f, Spring.StiffnessMediumLow))
    }
    Canvas(modifier.size(width = 20.dp, height = 20.dp)) {
        val body = Size(size.width * 0.66f, size.height * 0.5f)
        val bodyLeft = size.width * 0.1f
        val bodyTop = size.height * 0.47f
        val line = size.width * 0.115f
        val reach = body.width * 0.62f
        val left = bodyLeft + (body.width - reach) / 2
        val lift = size.height * 0.07f * open.value
        rotate(degrees = 24f * open.value, pivot = Offset(left + reach, bodyTop)) {
            val shackle = Path().apply {
                moveTo(left, bodyTop - lift + size.height * 0.02f)
                lineTo(left, bodyTop - size.height * 0.14f - lift)
                arcTo(
                    Rect(left, bodyTop - size.height * 0.14f - lift - reach / 2, left + reach, bodyTop - size.height * 0.14f - lift + reach / 2),
                    180f, 180f, false,
                )
                lineTo(left + reach, bodyTop + size.height * 0.05f)
            }
            drawPath(shackle, Color.White, style = Stroke(line, cap = StrokeCap.Round))
        }
        drawRoundRect(Color.White, Offset(bodyLeft, bodyTop), body, CornerRadius(size.width * 0.14f))
    }
}

/** Dzwonek kołysze się, gdy zmienia się tryb dźwięku. */
@Composable
internal fun RingerGlyph(mode: RingerMode, modifier: Modifier = Modifier) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(mode) {
        angle.animateTo(
            0f,
            keyframes {
                durationMillis = 720
                0f at 0
                17f at 110
                -15f at 240
                11f at 370
                -7f at 500
                3f at 620
            },
        )
    }
    Icon(
        when (mode) {
            RingerMode.SOUND -> Icons.Rounded.Notifications
            RingerMode.VIBRATE -> Icons.Rounded.Vibration
            RingerMode.SILENT -> Icons.Rounded.NotificationsOff
        },
        contentDescription = null,
        tint = if (mode == RingerMode.SOUND) IslandColors.Text else IslandColors.Red,
        modifier = modifier.size(21.dp).graphicsLayer {
            rotationZ = angle.value
            transformOrigin = TransformOrigin(0.5f, 0.12f)
        },
    )
}
