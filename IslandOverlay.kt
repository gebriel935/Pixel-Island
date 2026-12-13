package com.pixelisland.app.overlay

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.pixelisland.app.core.settings.IslandSettings
import com.pixelisland.app.island.IslandContent
import com.pixelisland.app.island.IslandController
import com.pixelisland.app.island.IslandGeometry
import com.pixelisland.app.island.ui.IslandHost
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Okno wyspy: [ComposeView] dodany do [WindowManager] jako nakładka systemowa.
 *
 * Okno ma zawsze możliwie mały rozmiar, żeby nie przechwytywać dotyku nad treścią innych
 * aplikacji: gdy wyspa jest zwinięta, okno ma wymiary samej "tabletki". Przy rozwijaniu
 * okno powiększa się NAJPIERW, a animację Compose uruchamiamy chwilę później; przy zwijaniu
 * okno zmniejsza się dopiero po zakończeniu animacji.
 *
 * Klasa nie zna usługi dostępności – dostaje [WindowManager] i typ okna z zewnątrz,
 * więc ten sam kod da się podpiąć pod inny typ gospodarza.
 */
internal class IslandOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val controller: IslandController,
    private val windowType: Int = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
) {

    private val lifecycleOwner = OverlayLifecycleOwner()

    private var settings = IslandSettings()
    private var content: IslandContent = controller.content.value

    // Stany Compose – ich zmiana odświeża UI wyspy.
    private var geometry by mutableStateOf(computeGeometry())
    private var visuallyExpanded by mutableStateOf(false)

    private var windowExpanded = false
    private var attached = false
    private var released = false

    private val rootView: ComposeView = createRootView()

    init {
        lifecycleOwner.start()
    }

    /** Nowe ustawienia: aktualizuje wymiary i pokazuje albo ukrywa wyspę. */
    fun applySettings(newSettings: IslandSettings) {
        if (released) return
        settings = newSettings
        refreshLayout()
        syncAttachment()
    }

    /** Zmieniła się wybrana treść – może mieć inną wysokość w stanie rozwiniętym. */
    fun onContentChanged(newContent: IslandContent) {
        if (released) return
        content = newContent
        refreshLayout()
    }

    /** Obrót ekranu itp.: przelicza wymiary, a w orientacji poziomej ukrywa wyspę. */
    fun onConfigurationChanged() {
        if (released) return
        refreshLayout()
        syncAttachment()
    }

    fun setExpanded(expanded: Boolean) {
        if (released) return
        if (expanded) {
            if (!attached) {
                // Wyspa jest ukryta – nie ma czego rozwijać.
                controller.collapse()
                return
            }
            windowExpanded = true
            updateWindow()
            // Stan wizualny ustawiamy po zmianie rozmiaru okna, żeby animacja nie była przycinana.
            rootView.post { if (windowExpanded) visuallyExpanded = true }
        } else {
            visuallyExpanded = false
            // Okno zmniejszy się po zakończeniu animacji (zob. handleAnimationFinished).
        }
    }

    /** Usuwa okno i kończy cykl życia. Po wywołaniu obiekt jest nieużywalny. */
    fun release() {
        if (released) return
        detach()
        released = true
        lifecycleOwner.stop()
    }

    private fun handleAnimationFinished(expanded: Boolean) {
        if (!expanded && !visuallyExpanded && windowExpanded) {
            windowExpanded = false
            updateWindow()
        }
    }

    private fun refreshLayout() {
        geometry = computeGeometry()
        updateWindow()
    }

    private fun syncAttachment() {
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (settings.enabled && !landscape) attach() else detach()
    }

    private fun attach() {
        if (attached || released) return
        try {
            windowManager.addView(rootView, buildLayoutParams(windowExpanded))
            attached = true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nie udało się dodać okna wyspy", e)
        }
    }

    private fun detach() {
        if (!attached) return
        try {
            windowManager.removeViewImmediate(rootView)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nie udało się usunąć okna wyspy", e)
        }
        attached = false
        windowExpanded = false
        visuallyExpanded = false
        controller.collapse()
    }

    private fun updateWindow() {
        if (!attached) return
        try {
            windowManager.updateViewLayout(rootView, buildLayoutParams(windowExpanded))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nie udało się zaktualizować okna wyspy", e)
        }
    }

    private fun computeGeometry(): IslandGeometry {
        val metrics = context.resources.displayMetrics
        return IslandGeometry.from(
            settings = settings,
            screenWidthDp = metrics.widthPixels / metrics.density,
            contentHeightDp = content.expandedContentHeight.value,
        )
    }

    private fun buildLayoutParams(expanded: Boolean): WindowManager.LayoutParams {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val current = geometry
        val margin = OVERSHOOT_MARGIN_DP * density

        val windowWidth: Int
        val windowHeight: Int
        if (expanded) {
            // Zapas wokół wyspy mieści lekkie "odbicie" sprężyny podczas rozwijania.
            windowWidth = min(
                (current.expandedWidth.value * density + 2 * margin).roundToInt(),
                metrics.widthPixels,
            )
            windowHeight = (current.expandedHeight.value * density + margin).roundToInt()
        } else {
            windowWidth = (current.collapsedWidth.value * density).roundToInt()
            windowHeight = (current.collapsedHeight.value * density).roundToInt()
        }

        return WindowManager.LayoutParams(
            windowWidth,
            windowHeight,
            windowType,
            WINDOW_FLAGS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = topOffsetPx(density)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = WINDOW_TITLE
        }
    }

    /** Pozycja górnej krawędzi wyspy: środek "tabletki" wypada na środku aparatu. */
    private fun topOffsetPx(density: Float): Int {
        val pillHeightPx = (geometry.collapsedHeight.value * density).roundToInt()
        val centerY = ScreenMetrics.topCutoutCenterY(context)
            ?: (ScreenMetrics.statusBarHeightPx(context) / 2)
        val manualOffsetPx = (settings.verticalOffsetDp * density).roundToInt()
        return (centerY - pillHeightPx / 2 + manualOffsetPx).coerceAtLeast(0)
    }

    private fun createRootView(): ComposeView {
        val view = ComposeView(context)
        view.setViewTreeLifecycleOwner(lifecycleOwner)
        view.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        view.setViewTreeViewModelStoreOwner(lifecycleOwner)
        // FLAG_WATCH_OUTSIDE_TOUCH: dotknięcie poza oknem zwija rozwiniętą wyspę.
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                controller.collapse()
            }
            false
        }
        view.setContent { OverlayContent() }
        return view
    }

    @Composable
    private fun OverlayContent() {
        val currentContent by controller.content.collectAsState()
        IslandHost(
            geometry = geometry,
            expanded = visuallyExpanded,
            content = currentContent,
            onIslandClick = { controller.toggle() },
            onOutsideClick = { controller.collapse() },
            onAnimationFinished = { expanded -> handleAnimationFinished(expanded) },
        )
    }

    private companion object {
        const val TAG = "PixelIsland"
        const val WINDOW_TITLE = "PixelIslandOverlay"
        const val OVERSHOOT_MARGIN_DP = 16f

        // Okno nie bierze fokusu (nie zasłania klawiatury ani przycisków nawigacji), a dotyk
        // poza nim trafia do aplikacji pod spodem. LAYOUT_NO_LIMITS pozwala sięgnąć górnej
        // krawędzi ekranu, czyli obszaru paska stanu i aparatu.
        const val WINDOW_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
