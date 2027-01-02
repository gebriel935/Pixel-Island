package com.pixelisland.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.system.IslandLauncher
import com.pixelisland.app.system.findCamera
import com.pixelisland.app.ui.AppearanceScreen
import com.pixelisland.app.ui.ClockScreen
import com.pixelisland.app.ui.HomeScreen
import com.pixelisland.app.ui.NotificationsScreen
import com.pixelisland.app.ui.PixelIslandTheme
import com.pixelisland.app.ui.SetupStatus

/** Ustawienia. Sama wyspa żyje w usłudze, więc działa także po zamknięciu tego ekranu. */
class MainActivity : ComponentActivity() {

    /** Zakładka, o którą poprosiła wyspa; zerowana po przejściu do niej. */
    private var requestedTab by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) requestedTab = intent.getStringExtra(EXTRA_TAB)
        setContent { PixelIslandTheme { AppShell(requestedTab, onTabOpened = { requestedTab = null }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requestedTab = intent.getStringExtra(EXTRA_TAB)
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_CLOCK = "CLOCK"
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Wyspa", Icons.Rounded.SmartButton),
    NOTIFICATIONS("Powiadomienia", Icons.Rounded.Notifications),
    APPEARANCE("Wygląd", Icons.Rounded.Palette),
    CLOCK("Czas", Icons.Rounded.Timer),
}

@Composable
private fun AppShell(requestedTab: String?, onTabOpened: () -> Unit) {
    val context = LocalContext.current
    val state by IslandRepository.state.collectAsStateWithLifecycle()
    val layer by IslandRepository.activeLayer.collectAsStateWithLifecycle()
    var setup by remember { mutableStateOf(readSetup(context)) }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }

    LaunchedEffect(requestedTab) {
        val target = Tab.entries.firstOrNull { it.name == requestedTab } ?: return@LaunchedEffect
        tab = target
        onTabOpened()
    }

    // Zgody zmienia się w Ustawieniach systemu, więc sprawdzamy je po każdym powrocie.
    LifecycleResumeEffect(Unit) {
        setup = readSetup(context)
        IslandLauncher.sync(context)
        onPauseOrDispose {}
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        icon = { Icon(entry.icon, contentDescription = null) },
                        label = { Text(entry.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.HOME -> HomeScreen(state.options, layer, setup, onSetupChanged = { setup = readSetup(context) })
                Tab.NOTIFICATIONS -> NotificationsScreen(state.options)
                Tab.APPEARANCE -> AppearanceScreen(state.appearance, remember { cameraOf(context) })
                Tab.CLOCK -> ClockScreen(state.timers, state.stopwatch, state.options.calendar)
            }
        }
    }
}

private fun readSetup(context: Context) = SetupStatus(
    // Tryb zapasowy też działa, ale dopiero usługa pozwala wyspie stać przy aparacie, więc nadal ją proponujemy.
    overlayReady = IslandLauncher.isAccessibilityEnabled(context),
    notificationsReady = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context),
    headsetBatteryReady = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED,
)

private fun cameraOf(context: Context) = context.getSystemService(DisplayManager::class.java)
    .getDisplay(Display.DEFAULT_DISPLAY)?.let(::findCamera)
