package com.pixelisland.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pixelisland.app.ui.MainViewModel
import com.pixelisland.app.ui.settings.SettingsScreen
import com.pixelisland.app.ui.theme.PixelIslandTheme

/**
 * Jedyna Activity: ekran ustawień. Sama wyspa nie żyje tutaj – rysuje ją usługa dostępności
 * ([com.pixelisland.app.overlay.IslandAccessibilityService]), dlatego działa też po
 * zamknięciu tej aplikacji.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val container = (application as PixelIslandApp).container
        viewModelFactory {
            initializer { MainViewModel(container) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            PixelIslandTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    state = state,
                    onIslandVisibleChange = viewModel::setIslandVisible,
                    onToggleExpanded = viewModel::toggleExpanded,
                    onWidthChange = viewModel::setCollapsedWidth,
                    onHeightChange = viewModel::setCollapsedHeight,
                    onOffsetChange = viewModel::setVerticalOffset,
                    onResetAppearance = viewModel::resetAppearance,
                    onOpenAccessibilitySettings = { openAccessibilitySettings() },
                    onOpenAppInfo = { openAppInfo() },
                )
            }
        }
    }

    private fun openAccessibilitySettings() {
        launchSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openAppInfo() {
        launchSettings(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ),
        )
    }

    private fun launchSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Brak ekranu ustawień dla $intent", e)
            Toast.makeText(this, R.string.error_cannot_open_settings, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val TAG = "PixelIsland"
    }
}
