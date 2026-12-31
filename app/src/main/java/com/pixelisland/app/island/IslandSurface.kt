package com.pixelisland.app.island

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.logic.IslandPlacement
import com.pixelisland.app.model.CompactContent
import com.pixelisland.app.model.IslandMode
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.compactContent
import com.pixelisland.app.model.mode
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Wyspa: jeden czarny kształt, który płynnie zmienia rozmiar, a w nim treść zależna od [IslandState].
 * Tego samego kodu używa prawdziwa nakładka i podgląd w ustawieniach.
 *
 * @param onTargetSize wywoływane przed animacją, z rozmiarem, do którego wyspa zmierza
 * @param onSettled wywoływane po zakończeniu animacji
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IslandSurface(
    state: IslandState,
    placement: IslandPlacement,
    actions: IslandActions,
    modifier: Modifier = Modifier,
    onTargetSize: (widthPx: Int, heightPx: Int) -> Unit = { _, _ -> },
    onSettled: () -> Unit = {},
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val appearance = state.appearance
    val mode = state.mode()
    val accent = accentOf(state)

    // Panele mają wysokość swojej treści. Zapamiętujemy ją, żeby kolejne otwarcie ruszało od razu.
    val panelHeights = remember { mutableStateMapOf<String, Int>() }
    val targetWidth = with(density) { widthOf(mode, state).roundToPx() }
    val targetHeight = with(density) {
        if (mode.isPill) appearance.collapsedHeight.dp.roundToPx() else panelHeights[mode.heightKey] ?: 150.dp.roundToPx()
    }

    val width = remember { Animatable(targetWidth.toFloat()) }
    val height = remember { Animatable(targetHeight.toFloat()) }
    val reportTarget by rememberUpdatedState(onTargetSize)
    val reportSettled by rememberUpdatedState(onSettled)
    val damping = when (appearance.bounce) {
        0 -> Spring.DampingRatioNoBouncy
        2 -> 0.62f
        else -> 0.8f
    }

    LaunchedEffect(targetWidth, targetHeight) {
        reportTarget(targetWidth, targetHeight)
        coroutineScope {
            // Wysokość jest odrobinę wolniejsza od szerokości: kształt najpierw się otwiera, potem opada.
            launch { width.animateTo(targetWidth.toFloat(), spring(damping, 420f)) }
            launch { height.animateTo(targetHeight.toFloat(), spring(damping, 340f)) }
        }
        reportSettled()
    }

    fun tick() {
        if (state.options.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val onTap = {
        tick()
        when (mode) {
            is IslandMode.Notification -> state.notification?.let(actions::openNotification)
            IslandMode.Navigation -> actions.openNavigation(state.navigation)
            IslandMode.IncomingCall -> actions.openCall(state.call)
            IslandMode.TimerFinished -> actions.stopTimer()
            IslandMode.Expanded -> actions.collapse()
            else -> actions.expand()
        }
        Unit
    }
    val onSwipe by rememberUpdatedState { dx: Float, dy: Float ->
        val sideways = abs(dx) > abs(dy)
        when {
            sideways && mode is IslandMode.Notification -> actions.dismissPopup()
            sideways && state.media.isActive && mode == IslandMode.Compact -> {
                tick()
                if (dx < 0) actions.nextTrack() else actions.previousTrack()
            }
            sideways -> Unit
            dy > 0 && mode != IslandMode.Expanded -> actions.expand()
            dy < 0 && mode == IslandMode.Expanded -> actions.collapse()
            dy < 0 && mode != IslandMode.Compact -> actions.dismissPopup()
        }
    }

    val shape = remember(appearance.cornerRadius, density) {
        IslandShape(with(density) { appearance.cornerRadius.dp.toPx() })
    }
    val description = stringResource(R.string.island_description)

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(placement.shiftFor(width.value.roundToInt()), placement.topPx) }
                // Animowane wartości czytamy dopiero przy układaniu, więc klatki nie przebudowują treści.
                .layout { measurable, _ ->
                    val w = width.value.roundToInt().coerceAtLeast(0)
                    val h = height.value.roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    this.shape = shape
                    clip = true
                }
                .background(IslandColors.Body)
                .then(
                    if (appearance.borderWidth > 0f) {
                        Modifier.border(appearance.borderWidth.dp, accent.copy(alpha = 0.7f), shape)
                    } else {
                        Modifier
                    },
                )
                .pointerInput(Unit) {
                    val threshold = 24.dp.toPx()
                    var dx = 0f
                    var dy = 0f
                    detectDragGestures(
                        onDragStart = {
                            dx = 0f
                            dy = 0f
                        },
                        onDragEnd = { if (maxOf(abs(dx), abs(dy)) > threshold) onSwipe(dx, dy) },
                    ) { change, amount ->
                        change.consume()
                        dx += amount.x
                        dy += amount.y
                    }
                }
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onLongClick = {
                        if (state.options.haptics) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        actions.openSettings()
                    },
                    onClick = onTap,
                )
                .semantics { contentDescription = description },
        ) {
            AnimatedContent(
                targetState = mode,
                contentKey = { it.key },
                contentAlignment = Alignment.TopCenter,
                transitionSpec = {
                    val origin = TransformOrigin(0.5f, 0f)
                    val enter = fadeIn(tween(200, delayMillis = 60)) +
                        scaleIn(tween(260, delayMillis = 30), initialScale = 0.9f, transformOrigin = origin)
                    val exit = fadeOut(tween(110)) + scaleOut(tween(140), targetScale = 0.94f, transformOrigin = origin)
                    (enter togetherWith exit).using(null)
                },
                modifier = Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true),
                label = "island",
            ) { shown ->
                Box(
                    Modifier
                        .width(widthOf(shown, state))
                        .onSizeChanged { if (!shown.isPill) panelHeights[shown.heightKey] = it.height },
                ) {
                    IslandContent(shown, state, accent, actions)
                }
            }
        }
    }
}

@Composable
private fun IslandContent(mode: IslandMode, state: IslandState, accent: Color, actions: IslandActions) {
    when (mode) {
        IslandMode.Compact -> CompactIsland(state, accent)
        IslandMode.Headphones, IslandMode.Charging, IslandMode.TimerFinished -> PillIsland(mode, state, actions)
        IslandMode.IncomingCall -> IncomingCallIsland(state, actions)
        IslandMode.Navigation -> NavigationIsland(state)
        IslandMode.Expanded -> ExpandedIsland(state, accent, actions)
        is IslandMode.Notification -> state.notification?.let { NotificationIsland(it, state, actions) }
    }
}

private fun widthOf(mode: IslandMode, state: IslandState): Dp {
    val appearance = state.appearance
    return when (mode) {
        IslandMode.Compact -> when (state.compactContent()) {
            CompactContent.NONE -> appearance.collapsedWidth
            CompactContent.MEDIA -> appearance.collapsedWidth + 50
            else -> appearance.collapsedWidth + 84
        }
        // Węższe komunikaty zostawiają na widoku godzinę i ikony paska stanu.
        IslandMode.Charging, IslandMode.TimerFinished -> minOf(284, appearance.expandedWidth)
        IslandMode.Headphones -> minOf(330, appearance.expandedWidth)
        else -> appearance.expandedWidth
    }.dp
}

/** Akcent z okładki, gdy gra muzyka; w pozostałych przypadkach kolor wybrany w ustawieniach. */
internal fun accentOf(state: IslandState): Color {
    val fromArtwork = state.media.artworkAccent
    return if (state.options.artworkAccent && state.media.isActive && fromArtwork != null) {
        Color(fromArtwork)
    } else {
        Color(state.appearance.accent)
    }
}
