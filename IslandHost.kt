package com.pixelisland.app.island.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.pixelisland.app.island.IslandContent
import com.pixelisland.app.island.IslandGeometry

/**
 * Sama wyspa narysowana w Compose: czarna zaokrąglona "tabletka", której wymiary,
 * promień rogów i treść płynnie przechodzą między stanem zwiniętym i rozwiniętym.
 *
 * Całą animację napędza jeden postęp (0 = zwinięta, 1 = rozwinięta) z lekką sprężyną,
 * dzięki czemu przejście wygląda naturalnie i można je w każdej chwili odwrócić.
 *
 * @param expanded docelowy stan; zmiana uruchamia animację
 * @param onIslandClick dotknięcie wyspy
 * @param onOutsideClick dotknięcie przezroczystego marginesu okna wokół wyspy
 * @param onAnimationFinished wywoływane po dokończeniu animacji do stanu [expanded]
 *   (nie jest wywoływane, gdy animację przerwała zmiana stanu)
 */
@Composable
fun IslandHost(
    geometry: IslandGeometry,
    expanded: Boolean,
    content: IslandContent,
    onIslandClick: () -> Unit,
    onOutsideClick: () -> Unit,
    onAnimationFinished: (expanded: Boolean) -> Unit,
) {
    val progress = remember { Animatable(if (expanded) 1f else 0f) }
    val currentOnFinished = rememberUpdatedState(onAnimationFinished)

    LaunchedEffect(expanded) {
        progress.animateTo(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.8f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
        currentOnFinished.value.invoke(expanded)
    }

    val p = progress.value
    val width = lerpFloat(geometry.collapsedWidth.value, geometry.expandedWidth.value, p)
    val height = lerpFloat(geometry.collapsedHeight.value, geometry.expandedHeight.value, p)
    val radius = lerpFloat(
        geometry.collapsedHeight.value / 2f,
        geometry.expandedCornerRadius.value,
        p,
    )
    val compactAlpha = (1f - p * 2f).coerceIn(0f, 1f)
    val expandedAlpha = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(onOutsideClick) {
                detectTapGestures(onTap = { onOutsideClick() })
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .size(width = width.dp, height = height.dp)
                .clip(RoundedCornerShape(radius.dp))
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onIslandClick,
                ),
        ) {
            // Treść zwiniętej wyspy – zanika w miarę rozwijania.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = compactAlpha },
            ) {
                content.Compact(Modifier.fillMaxSize())
            }

            // Treść rozwiniętej wyspy – układana od razu w docelowym rozmiarze i odsłaniana
            // przez rosnący kształt, więc tekst nie "pływa" podczas animacji.
            if (p > 0.02f) {
                Box(
                    modifier = Modifier
                        .requiredSize(geometry.expandedWidth, geometry.expandedHeight)
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = expandedAlpha }
                        .padding(top = geometry.collapsedHeight),
                ) {
                    content.Expanded(Modifier.fillMaxSize())
                }
            }
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
