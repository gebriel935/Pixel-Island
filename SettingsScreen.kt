package com.pixelisland.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.core.settings.IslandSettings
import com.pixelisland.app.ui.MainUiState
import com.pixelisland.app.ui.theme.PixelIslandTheme
import kotlin.math.roundToInt

private val ActiveColor = Color(0xFF3DDC84)
private val InactiveColor = Color(0xFF8A8F98)

/**
 * Ekran ustawień. Jedynym powtarzalnym motywem jest "tabletka" – czarny kształt wyspy:
 * pojawia się we wskaźniku stanu, a sekcje i przyciski mają tę samą, mocno zaokrągloną formę.
 */
@Composable
fun SettingsScreen(
    state: MainUiState,
    onIslandVisibleChange: (Boolean) -> Unit,
    onToggleExpanded: () -> Unit,
    onWidthChange: (Int) -> Unit,
    onHeightChange: (Int) -> Unit,
    onOffsetChange: (Int) -> Unit,
    onResetAppearance: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
) {
    var showServiceDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header()
            StatusSection(
                state = state,
                onIslandVisibleChange = onIslandVisibleChange,
                onToggleExpanded = onToggleExpanded,
                onEnableService = { showServiceDialog = true },
            )
            AppearanceSection(
                settings = state.settings,
                onWidthChange = onWidthChange,
                onHeightChange = onHeightChange,
                onOffsetChange = onOffsetChange,
                onReset = onResetAppearance,
            )
        }
    }

    if (showServiceDialog) {
        ServiceDialog(
            onDismiss = { showServiceDialog = false },
            onOpenAccessibilitySettings = {
                showServiceDialog = false
                onOpenAccessibilitySettings()
            },
            onOpenAppInfo = onOpenAppInfo,
        )
    }
}

@Composable
private fun Header() {
    Column(
        modifier = Modifier.padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.main_title),
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            text = stringResource(R.string.main_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusSection(
    state: MainUiState,
    onIslandVisibleChange: (Boolean) -> Unit,
    onToggleExpanded: () -> Unit,
    onEnableService: () -> Unit,
) {
    SectionCard {
        StatusPill(active = state.serviceConnected)
        Text(
            text = stringResource(
                if (state.serviceConnected) {
                    R.string.status_active_description
                } else {
                    R.string.status_inactive_description
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (state.serviceConnected) {
            SwitchRow(
                title = stringResource(R.string.setting_show_island),
                description = stringResource(R.string.setting_show_island_description),
                checked = state.settings.enabled,
                onCheckedChange = onIslandVisibleChange,
            )
            FilledTonalButton(
                onClick = onToggleExpanded,
                enabled = state.settings.enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(
                        if (state.islandExpanded) R.string.action_collapse else R.string.action_expand,
                    ),
                )
            }
        } else {
            Button(
                onClick = onEnableService,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_enable_service))
            }
        }
    }
}

@Composable
private fun AppearanceSection(
    settings: IslandSettings,
    onWidthChange: (Int) -> Unit,
    onHeightChange: (Int) -> Unit,
    onOffsetChange: (Int) -> Unit,
    onReset: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.section_appearance),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.appearance_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DpSlider(
            label = stringResource(R.string.appearance_width),
            valueDp = settings.collapsedWidthDp,
            range = IslandSettings.WIDTH_RANGE_DP,
            onCommit = onWidthChange,
        )
        DpSlider(
            label = stringResource(R.string.appearance_height),
            valueDp = settings.collapsedHeightDp,
            range = IslandSettings.HEIGHT_RANGE_DP,
            onCommit = onHeightChange,
        )
        DpSlider(
            label = stringResource(R.string.appearance_offset),
            valueDp = settings.verticalOffsetDp,
            range = IslandSettings.OFFSET_RANGE_DP,
            onCommit = onOffsetChange,
        )
        TextButton(
            onClick = onReset,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(text = stringResource(R.string.action_reset))
        }
    }
}

/** Suwak z wartością w dp. Podczas przeciągania zmienia tylko lokalny podgląd; zapis po puszczeniu. */
@Composable
private fun DpSlider(
    label: String,
    valueDp: Int,
    range: IntRange,
    onCommit: (Int) -> Unit,
) {
    var draft by remember(valueDp) { mutableFloatStateOf(valueDp.toFloat()) }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.appearance_value_dp, draft.roundToInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = draft,
            onValueChange = { draft = it },
            onValueChangeFinished = { onCommit(draft.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
private fun StatusPill(active: Boolean) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.Black)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (active) ActiveColor else InactiveColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(if (active) R.string.status_active else R.string.status_inactive),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
private fun ServiceDialog(
    onDismiss: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = onOpenAppInfo) {
                    Text(text = stringResource(R.string.dialog_open_app_info))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenAccessibilitySettings) {
                Text(text = stringResource(R.string.dialog_open_accessibility))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    PixelIslandTheme {
        SettingsScreen(
            state = MainUiState(serviceConnected = true),
            onIslandVisibleChange = {},
            onToggleExpanded = {},
            onWidthChange = {},
            onHeightChange = {},
            onOffsetChange = {},
            onResetAppearance = {},
            onOpenAccessibilitySettings = {},
            onOpenAppInfo = {},
        )
    }
}
