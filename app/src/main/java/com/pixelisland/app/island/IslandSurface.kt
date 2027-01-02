package com.pixelisland.app.island

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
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
import com.pixelisland.app.logic.insetUnderCorner
import com.pixelisland.app.logic.neckBetween
import com.pixelisland.app.model.IslandActivity
import com.pixelisland.app.model.IslandMode
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.mode
import com.pixelisland.app.model.panel
import com.pixelisland.app.model.secondActivity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Miejsce, które zajmie wyspa po animacji. [secondPx] to średnica kółka obok albo 0. */
data class IslandBounds(val widthPx: Int, val heightPx: Int, val secondPx: Int = 0, val gapPx: Int = 0)

private val SecondGap = 7.dp

/**
 * Wyspa: jeden czarny kształt, który płynnie zmienia rozmiar, a w nim treść zależna od [IslandState].
 * Tego samego kodu używa prawdziwa nakładka i podgląd w ustawieniach.
 *
 * @param freeform okno jest szersze od wyspy, więc jest miejsce na drugie kółko, cień i powiększenie pod palcem
 * @param onTargetBounds wywoływane przed animacją, z rozmiarem, do którego wyspa zmierza
 * @param onSettled wywoływane po zakończeniu animacji
 */
@Composable
fun IslandSurface(
    state: IslandState,
    placement: IslandPlacement,
    actions: IslandActions,
    modifier: Modifier = Modifier,
    freeform: Boolean = true,
    onTargetBounds: (IslandBounds) -> Unit = {},
    onSettled: () -> Unit = {},
) {
    val density = LocalDensity.current
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val mode = state.mode()
    val accent = accentOf(state)
    val second = if (freeform) state.secondActivity() else null

    // Panele mają wysokość swojej treści. Zapamiętujemy ją, żeby kolejne otwarcie ruszało od razu.
    val panelHeights = remember { mutableStateMapOf<String, Int>() }
    val pillPx = with(density) { state.appearance.collapsedHeight.dp.roundToPx() }
    val targetWidth = with(density) { widthOf(mode, state, screenWidth).roundToPx() }
    val targetHeight = if (mode.isPill) pillPx else panelHeights[mode.heightKey] ?: with(density) { 120.dp.roundToPx() }

    val width = remember { Animatable(targetWidth.toFloat()) }
    val height = remember { Animatable(targetHeight.toFloat()) }
    val split = remember { Animatable(if (second != null) 1f else 0f) }
    val reportTarget by rememberUpdatedState(onTargetBounds)
    val reportSettled by rememberUpdatedState(onSettled)

    LaunchedEffect(targetWidth, targetHeight, second != null) {
        val gap = with(density) { SecondGap.roundToPx() }
        reportTarget(IslandBounds(targetWidth, targetHeight, if (second != null) pillPx else 0, gap))
        val growing = targetHeight > height.value + 1f || targetWidth > width.value + 1f
        val motion = islandMotion(state.appearance.bounce, growing)
        coroutineScope {
            // Wysokość jest odrobinę wolniejsza od szerokości: kształt najpierw się otwiera, potem opada.
            launch { width.animateTo(targetWidth.toFloat(), spring(motion.damping, motion.stiffness)) }
            launch { height.animateTo(targetHeight.toFloat(), spring(motion.damping, motion.stiffness * 0.84f)) }
        }
        reportSettled()
    }
    LaunchedEffect(second != null) {
        split.animateTo(if (second != null) 1f else 0f, if (second != null) spring(0.66f, 190f) else spring(0.95f, 420f))
    }

    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                // Szyjka łączy tylko dwie równe krople. Gdy wyspa rośnie w dół, kółko chowa się pod nią bez szyjki.
                if (openness(height.value, pillPx) < 0.03f) {
                    drawNeck(placement, width.value, pillPx.toFloat(), split.value, SecondGap.toPx())
                }
            },
    ) {
        SecondIslandBubble(second, state, accent, placement, width, height, pillPx, split, actions)
        MainIsland(state, mode, accent, placement, actions, freeform, width, height, pillPx, screenWidth, panelHeights)
    }
}

/** 0 dla tabletki, 1 dla panelu. */
private fun openness(heightPx: Float, pillPx: Int): Float = ((heightPx - pillPx) / pillPx).coerceIn(0f, 1f)

private class Motion(val damping: Float, val stiffness: Float)

/** Otwieranie jest sprężyste i trochę „żeluje”, a zamykanie szybsze i spokojniejsze. */
private fun islandMotion(bounce: Int, growing: Boolean): Motion = when (bounce) {
    0 -> Motion(Spring.DampingRatioNoBouncy, if (growing) 320f else 400f)
    2 -> Motion(if (growing) 0.58f else 0.7f, if (growing) 230f else 300f)
    else -> Motion(if (growing) 0.7f else 0.82f, if (growing) 250f else 330f)
}

// --- Druga wyspa ---

/** Szyjka łącząca wyspę z odrywającym się kółkiem: im dalej, tym cieńsza, aż pęka. */
private fun DrawScope.drawNeck(placement: IslandPlacement, widthPx: Float, pillPx: Float, split: Float, gapPx: Float) {
    val radius = pillPx / 2f
    val distance = split * (gapPx + 2f * radius)
    val neck = neckBetween(radius, distance, tension = (1f - split / 0.94f).coerceIn(0f, 1f)) ?: return
    val originX = size.width / 2f + placement.shiftFor(widthPx.roundToInt()) + widthPx / 2f - radius
    val originY = placement.topPx + radius
    val path = Path().apply {
        moveTo(originX + neck.x1, originY + neck.y1)
        cubicTo(
            originX + neck.handleX1, originY + neck.handleY1,
            originX + neck.handleX2, originY + neck.handleY2,
            originX + neck.x2, originY + neck.y2,
        )
        lineTo(originX + neck.x2, originY - neck.y2)
        cubicTo(
            originX + neck.handleX2, originY - neck.handleY2,
            originX + neck.handleX1, originY - neck.handleY1,
            originX + neck.x1, originY - neck.y1,
        )
        close()
    }
    drawPath(path, IslandColors.Body)
}

@Composable
private fun BoxScope.SecondIslandBubble(
    activity: IslandActivity?,
    state: IslandState,
    accent: Color,
    placement: IslandPlacement,
    width: Animatable<Float, AnimationVector1D>,
    height: Animatable<Float, AnimationVector1D>,
    pillPx: Int,
    split: Animatable<Float, AnimationVector1D>,
    actions: IslandActions,
) {
    // Gdy aktywność się kończy, kółko wraca do wyspy jeszcze ze swoją treścią.
    var lastActivity by remember { mutableStateOf(activity) }
    if (activity != null && activity != lastActivity) lastActivity = activity
    val shown = lastActivity ?: return
    if (activity == null && !split.isRunning && split.value < 0.01f) return
    val description = stringResource(R.string.second_island_description)

    Box(
        Modifier
            .align(Alignment.TopCenter)
            .offset {
                val diameter = state.appearance.collapsedHeight.dp.toPx()
                // Im bardziej wyspa jest otwarta, tym głębiej kółko chowa się pod jej rogiem.
                val open = openness(height.value, pillPx)
                val inset = open * (insetUnderCorner(state.appearance.cornerRadius.dp.toPx(), diameter / 2f) + 4.dp.toPx())
                val travel = split.value * (1f - open) * (SecondGap.toPx() + diameter)
                val center = placement.shiftFor(width.value.roundToInt()) + width.value / 2f - diameter / 2f + travel - inset
                IntOffset(center.roundToInt(), placement.topPx + inset.roundToInt())
            }
            .size(state.appearance.collapsedHeight.dp)
            .clip(CircleShape)
            .background(IslandColors.Body)
            .pressable(description) { actions.expand(shown.panel()) }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.graphicsLayer {
                val appeared = ((split.value - 0.35f) / 0.5f).coerceIn(0f, 1f)
                alpha = appeared
                scaleX = 0.5f + 0.5f * appeared
                scaleY = scaleX
            },
        ) {
            SecondIsland(shown, state, accent)
        }
    }
}

// --- Główna wyspa ---

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.MainIsland(
    state: IslandState,
    mode: IslandMode,
    accent: Color,
    placement: IslandPlacement,
    actions: IslandActions,
    freeform: Boolean,
    width: Animatable<Float, AnimationVector1D>,
    height: Animatable<Float, AnimationVector1D>,
    pillPx: Int,
    screenWidth: Int,
    panelHeights: MutableMap<String, Int>,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val appearance = state.appearance
    val shape = remember(appearance.cornerRadius, density) {
        IslandShape(with(density) { appearance.cornerRadius.dp.toPx() })
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // Zwinięta wyspa rośnie pod palcem, zapowiadając, że zaraz się otworzy.
    val swell by animateFloatAsState(
        if (pressed && freeform && mode.isPill) 1f else 0f,
        spring(0.6f, 420f),
        label = "swell",
    )
    val description = stringResource(R.string.island_description)

    fun buzz(kind: Int) {
        if (state.options.haptics) view.performHapticFeedback(kind)
    }

    val onSwipe by rememberUpdatedState { dx: Float, dy: Float ->
        handleSwipe(dx, dy, state, mode, actions) { buzz(HapticFeedbackConstants.CLOCK_TICK) }
    }

    /** Tyle jest cienia i obrysu. */
    fun openness(): Float = openness(height.value, pillPx)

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
                scaleX = 1f + 0.055f * swell
                scaleY = 1f + 0.09f * swell
                transformOrigin = TransformOrigin(0.5f, 0.35f)
                this.shape = shape
                clip = true
                shadowElevation = if (freeform) 16.dp.toPx() * openness() else 0f
            }
            .background(IslandColors.Body)
            .drawWithContent {
                drawContent()
                // Cienka linia oddziela panel od czarnej tapety. Połowę grubości obcina sam kształt.
                val outline = shape.createOutline(size, layoutDirection, this)
                val hairline = 0.13f * openness()
                if (appearance.borderWidth > 0f) {
                    drawOutline(outline, accent.copy(alpha = 0.7f), style = Stroke(2f * appearance.borderWidth.dp.toPx()))
                } else if (hairline > 0f) {
                    drawOutline(outline, Color.White.copy(alpha = hairline), style = Stroke(1.5.dp.toPx()))
                }
            }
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
                interactionSource = source,
                indication = null,
                onLongClick = {
                    buzz(HapticFeedbackConstants.LONG_PRESS)
                    handleHold(state, mode, actions)
                },
                onClick = {
                    buzz(HapticFeedbackConstants.CLOCK_TICK)
                    handleTap(state, mode, actions)
                },
            )
            .semantics { contentDescription = description },
    ) {
        AnimatedContent(
            targetState = mode,
            contentKey = { it.key },
            contentAlignment = Alignment.TopCenter,
            transitionSpec = { contentMotion() },
            modifier = Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true),
            label = "island",
        ) { shown ->
            val shownWidth = widthOf(shown, state, screenWidth)
            Box(
                Modifier
                    .width(shownWidth)
                    .onSizeChanged { if (!shown.isPill) panelHeights[shown.heightKey] = it.height }
                    .blurWhileChanging(this),
            ) {
                IslandContent(shown, state, shownWidth, accent, actions)
            }
        }
    }
}

private fun AnimatedContentTransitionScope<IslandMode>.contentMotion(): ContentTransform {
    val origin = TransformOrigin(0.5f, 0.1f)
    val enter = fadeIn(tween(240, delayMillis = 70)) +
        scaleIn(spring(0.78f, 260f), initialScale = 0.78f, transformOrigin = origin)
    val exit = fadeOut(tween(130)) + scaleOut(tween(190), targetScale = 0.86f, transformOrigin = origin)
    return (enter togetherWith exit).using(null)
}

/** Stara treść rozmywa się i znika, a nowa wyostrza. Wymaga Androida 12; wcześniej zostaje samo przenikanie. */
@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun Modifier.blurWhileChanging(scope: AnimatedVisibilityScope): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    val amount by scope.transition.animateFloat({ tween(300) }, label = "blur") {
        if (it == EnterExitState.Visible) 0f else 1f
    }
    return graphicsLayer {
        val radius = amount * 11.dp.toPx()
        renderEffect = if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Decal) else null
    }
}

private fun handleTap(state: IslandState, mode: IslandMode, actions: IslandActions) {
    when (mode) {
        is IslandMode.Notification -> state.notification?.let(actions::openNotification)
        IslandMode.Navigation -> actions.openNavigation(state.navigation)
        IslandMode.IncomingCall -> actions.openCall(state.call)
        IslandMode.TimerFinished -> actions.stopTimer(state.timer.id)
        is IslandMode.Expanded -> if (!state.replying) actions.collapse()
        is IslandMode.Toast -> actions.expand()
        is IslandMode.Compact -> {
            val activity = mode.activity
            if (state.options.holdToExpand && activity != null) actions.openActivity(activity, state) else actions.expand()
        }
    }
}

private fun handleHold(state: IslandState, mode: IslandMode, actions: IslandActions) {
    when (mode) {
        is IslandMode.Notification -> actions.expand(IslandPanel.NOTIFICATION)
        is IslandMode.Expanded -> Unit
        else -> if (state.options.holdToExpand) actions.expand() else actions.openSettings()
    }
}

private fun handleSwipe(dx: Float, dy: Float, state: IslandState, mode: IslandMode, actions: IslandActions, tick: () -> Unit) {
    val sideways = abs(dx) > abs(dy)
    when {
        sideways && mode is IslandMode.Expanded -> if (!state.replying) {
            tick()
            actions.movePanel(if (dx < 0) 1 else -1)
        }
        sideways && mode is IslandMode.Notification -> actions.dismissPopup()
        sideways && state.media.isActive && mode is IslandMode.Compact -> {
            tick()
            if (dx < 0) actions.nextTrack() else actions.previousTrack()
        }
        sideways -> Unit
        dy > 0 && mode is IslandMode.Notification -> actions.expand(IslandPanel.NOTIFICATION)
        dy > 0 && mode !is IslandMode.Expanded -> actions.expand()
        dy < 0 && mode is IslandMode.Expanded -> actions.collapse()
        dy < 0 && mode !is IslandMode.Compact -> actions.dismissPopup()
    }
}

@Composable
private fun IslandContent(mode: IslandMode, state: IslandState, width: Dp, accent: Color, actions: IslandActions) {
    when (mode) {
        is IslandMode.Compact -> CompactIsland(mode.activity, state, accent)
        is IslandMode.Toast -> ToastIsland(mode.popup, state)
        IslandMode.TimerFinished -> TimerFinishedIsland(state)
        IslandMode.IncomingCall -> if (state.call.isActive) CallIsland(state, actions)
        IslandMode.Navigation -> NavigationIsland(state.navigation, state, width)
        is IslandMode.Expanded -> ExpandedIsland(mode.panel, state, width, accent, actions)
        is IslandMode.Notification -> state.notification?.let { NotificationIsland(it, state, width, actions) }
    }
}

private fun widthOf(mode: IslandMode, state: IslandState, screenWidthDp: Int): Dp {
    val widest = minOf(state.appearance.expandedWidth, screenWidthDp - 16)
    return when (mode) {
        is IslandMode.Compact -> compactWidth(mode.activity, state)
        is IslandMode.Toast -> toastWidth(mode.popup, state)
        IslandMode.TimerFinished -> 300
        else -> widest
    }.coerceAtMost(widest).dp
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
