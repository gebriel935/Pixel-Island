package com.pixelisland.app.system

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.data.OverlayLayer
import com.pixelisland.app.island.IslandBounds
import com.pixelisland.app.island.IslandSurface
import com.pixelisland.app.island.SystemIslandActions
import com.pixelisland.app.logic.CameraHole
import com.pixelisland.app.logic.IslandPlacement
import com.pixelisland.app.logic.placeOnCamera
import com.pixelisland.app.model.IslandAppearance
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Okno, w którym żyje wyspa.
 *
 * Zmiana rozmiaru okna w każdej klatce animacji przycina, dlatego okno rośnie raz, przed animacją,
 * i maleje raz, po niej. Animuje się tylko kształt rysowany w środku.
 *
 * W warstwie ułatwień dostępu (Android 13+) okno ma stałą szerokość ekranu, a dotyk odbiera
 * wyłącznie obszar samej wyspy; reszta przepuszcza dotyk do aplikacji pod spodem. W trybie zapasowym
 * Android na to nie pozwala, więc okno jest przycięte do wyspy.
 */
class IslandOverlayHost(
    private val context: Context,
    private val layer: OverlayLayer,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val monitor = SystemEventsMonitor(context, ::onScreenChanged)
    private val actions = SystemIslandActions(context, hasSystemButtons = layer == OverlayLayer.ACCESSIBILITY)
    private val usesTouchRegion =
        layer == OverlayLayer.ACCESSIBILITY && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    private var placement by mutableStateOf(IslandPlacement())
    private var view: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null
    private var screenOn = true

    /** Rozmiar, do którego wyspa zmierza, i rozmiar, na jaki okno musi mieć miejsce teraz. */
    private var targetWidth = 0
    private var targetHeight = 0
    private var secondSize = 0
    private var secondGap = 0
    private var roomWidth = 0
    private var roomHeight = 0
    private var animating = false

    private val displayManager = context.getSystemService(DisplayManager::class.java)

    /** Dane o aparacie mogą dojść albo zmienić się już po starcie usługi, bez zmiany konfiguracji. */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            if (computePlacement(IslandRepository.state.value.appearance) != placement) refresh()
        }
    }

    private data class WindowInputs(
        val enabled: Boolean,
        val hideInLandscape: Boolean,
        val appearance: IslandAppearance,
        val replying: Boolean,
    )

    fun start() {
        monitor.start()
        displayManager.registerDisplayListener(displayListener, null)
        IslandRepository.setActiveLayer(layer)
        scope.launch {
            IslandRepository.state
                .map { WindowInputs(it.options.enabled, it.options.hideInLandscape, it.appearance, it.replying) }
                .distinctUntilChanged()
                .collect { refresh() }
        }
    }

    fun stop() {
        scope.cancel()
        monitor.stop()
        displayManager.unregisterDisplayListener(displayListener)
        detach()
        if (IslandRepository.activeLayer.value == layer) IslandRepository.setActiveLayer(null)
    }

    fun onConfigurationChanged() = refresh()

    private fun refresh() {
        val state = IslandRepository.state.value
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        placement = computePlacement(state.appearance)
        Log.i(TAG, "Położenie wyspy: $placement")
        if (state.options.enabled && !(landscape && state.options.hideInLandscape)) {
            attach()
            applyWindow()
            applyTouchRegion()
        } else {
            detach()
        }
    }

    private fun attach() {
        if (view != null) return
        val newOwner = OverlayLifecycleOwner()
        val newView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(newOwner)
            setViewTreeViewModelStoreOwner(newOwner)
            setViewTreeSavedStateRegistryOwner(newOwner)
            setOnTouchListener { _, event ->
                // Przy pisaniu dotknięcia obok to najczęściej klawiatura, więc nie zamykają panelu.
                val outside = event.actionMasked == MotionEvent.ACTION_OUTSIDE
                if (outside && !IslandRepository.state.value.replying) IslandRepository.collapse()
                false
            }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(attached: View) = applyTouchRegion()
                override fun onViewDetachedFromWindow(detached: View) = Unit
            })
            setContent {
                val state by IslandRepository.state.collectAsState()
                IslandSurface(
                    state = state,
                    // W przyciętym oknie wyspa leży w jego rogu, a położenie ma samo okno.
                    placement = if (usesTouchRegion) placement else IslandPlacement(),
                    actions = actions,
                    freeform = usesTouchRegion,
                    onTargetBounds = ::onTargetBounds,
                    onSettled = ::onSettled,
                )
            }
        }
        // Zanim Compose poda rozmiar, okno ma wielkość zwiniętej wyspy.
        if (targetWidth == 0) {
            val density = context.resources.displayMetrics.density
            val appearance = IslandRepository.state.value.appearance
            targetWidth = (appearance.collapsedWidth * density).roundToInt()
            targetHeight = (appearance.collapsedHeight * density).roundToInt()
            roomWidth = targetWidth
            roomHeight = targetHeight
        }
        try {
            windowManager.addView(newView, layoutParams())
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "System nie pozwolił dodać okna wyspy", e)
            newOwner.destroy()
            return
        }
        view = newView
        owner = newOwner
        newOwner.setActive(screenOn)
    }

    private fun detach() {
        val current = view ?: return
        view = null
        windowManager.removeViewImmediate(current)
        owner?.destroy()
        owner = null
        targetWidth = 0
        secondSize = 0
        animating = false
        IslandRepository.collapse()
    }

    private fun onScreenChanged(isOn: Boolean) {
        screenOn = isOn
        if (!isOn) IslandRepository.collapse()
        // Ukryte okno nie świeci na ekranie zawsze włączonym i niczego nie rysuje.
        view?.visibility = if (isOn) View.VISIBLE else View.GONE
        owner?.setActive(isOn)
        // Pokazane na nowo okno musi jeszcze raz dostać obszar dotyku, inaczej zasłoniłoby cały pas ekranu.
        if (isOn) view?.post { applyTouchRegion() }
    }

    private fun onTargetBounds(bounds: IslandBounds) {
        targetWidth = bounds.widthPx
        targetHeight = bounds.heightPx
        secondSize = bounds.secondPx
        secondGap = bounds.gapPx
        roomWidth = max(roomWidth, targetWidth)
        roomHeight = max(roomHeight, targetHeight)
        animating = true
        applyWindow()
        applyTouchRegion()
    }

    private fun onSettled() {
        roomWidth = targetWidth
        roomHeight = targetHeight
        animating = false
        applyWindow()
    }

    private fun applyWindow() {
        val current = view ?: return
        val old = current.layoutParams as? WindowManager.LayoutParams ?: return
        val new = layoutParams()
        val sameFrame = old.width == new.width && old.height == new.height && old.x == new.x && old.y == new.y
        if (sameFrame && old.flags == new.flags) return
        windowManager.updateViewLayout(current, new)
    }

    private fun applyTouchRegion() {
        if (!usesTouchRegion || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val surface = view?.rootSurfaceControl ?: return
        val left = placement.screenWidthPx / 2 + placement.shiftFor(targetWidth) - targetWidth / 2
        val region = Region(Rect(left, placement.topPx, left + targetWidth, placement.topPx + targetHeight))
        if (secondSize > 0) {
            val secondLeft = left + targetWidth + secondGap
            region.union(Rect(secondLeft, placement.topPx, secondLeft + secondSize, placement.topPx + secondSize))
        }
        surface.setTouchableRegion(region)
    }

    private fun layoutParams(): WindowManager.LayoutParams {
        // Zapas na odbicie sprężyny, tylko na czas animacji.
        val density = context.resources.displayMetrics.density
        val slack = if (animating) (SPRING_ROOM_DP * density).roundToInt() else 0
        // Cień panelu i powiększenie pod palcem wychodzą poza wyspę. To miejsce przepuszcza dotyk.
        val effects = (EFFECTS_ROOM_DP * density).roundToInt()
        val flags = if (IslandRepository.state.value.replying) FLAGS and FLAG_NOT_FOCUSABLE.inv() else FLAGS
        val type = when (layer) {
            OverlayLayer.ACCESSIBILITY -> WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            OverlayLayer.APPLICATION -> WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val params = if (usesTouchRegion) {
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                placement.topPx + roomHeight + max(slack, effects),
                type,
                flags,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START }
        } else {
            WindowManager.LayoutParams(
                roomWidth + 2 * slack,
                roomHeight + slack,
                type,
                flags,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = placement.shiftFor(targetWidth)
                y = placement.topPx
            }
        }
        params.title = "PixelIsland"
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            params.fitInsetsTypes = 0
        } else {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        return params
    }

    private fun computePlacement(appearance: IslandAppearance): IslandPlacement {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
        val screenWidth = metrics.widthPixels
        val statusBar = statusBarHeight()
        if (layer == OverlayLayer.APPLICATION) {
            return IslandPlacement(
                topPx = statusBar + (BELOW_STATUS_BAR_DP * density).roundToInt(),
                screenWidthPx = screenWidth,
            )
        }
        if (!appearance.alignToCamera) {
            return IslandPlacement(
                topPx = (appearance.offsetY * density).roundToInt(),
                centerShiftPx = (appearance.offsetX * density).roundToInt(),
                screenWidthPx = screenWidth,
            )
        }
        return placeOnCamera(
            camera = display?.let(::findCamera),
            screenWidthPx = screenWidth,
            statusBarHeightPx = statusBar,
            pillHeightPx = (appearance.collapsedHeight * density).roundToInt(),
        )
    }

    private fun statusBarHeight(): Int {
        val resources = context.resources
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else (24 * resources.displayMetrics.density).roundToInt()
    }

    private companion object {
        const val TAG = "PixelIsland"
        const val SPRING_ROOM_DP = 56f
        const val EFFECTS_ROOM_DP = 36f
        const val FLAG_NOT_FOCUSABLE = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        const val BELOW_STATUS_BAR_DP = 4f

        /**
         * Okno nie przejmuje klawiatury ani przycisku Wstecz (poza pisaniem odpowiedzi), sięga pod aparat
         * i dowiaduje się o dotknięciu obok, co zwija panel.
         */
        const val FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}

/** Środek otworu aparatu u góry ekranu. Dokładny kształt znamy od Androida 12. */
internal fun findCamera(display: Display): CameraHole? {
    val cutout = display.cutout ?: return null
    val top = cutout.boundingRectTop
    if (top.isEmpty) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val bounds = RectF()
        @Suppress("DEPRECATION") // Wersja bez drugiego argumentu jest dopiero od Androida 15.
        cutout.cutoutPath?.computeBounds(bounds, true)
        // Ekran może mieć też wycięcie u dołu; wtedy kształt obejmuje cały ekran i zostaje prostokąt.
        if (!bounds.isEmpty && bounds.bottom <= top.bottom + 1) {
            return CameraHole(bounds.centerX().roundToInt(), bounds.centerY().roundToInt())
        }
    }
    return CameraHole(top.centerX(), top.centerY())
}
