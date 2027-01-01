package com.pixelisland.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.island.IslandSurface
import com.pixelisland.app.island.NoIslandActions
import com.pixelisland.app.logic.IslandPlacement
import com.pixelisland.app.logic.CameraHole
import com.pixelisland.app.model.IslandAppearance
import com.pixelisland.app.model.IslandState
import kotlin.math.roundToInt

private val Accents = listOf(
    0xFF8AB4F8L to "Błękit",
    0xFF7FD6C2L to "Mięta",
    0xFFB9A7FFL to "Fiolet",
    0xFFFFB84DL to "Bursztyn",
    0xFFFF8F7AL to "Koral",
    0xFFFFFFFFL to "Biel",
)

@Composable
fun AppearanceScreen(appearance: IslandAppearance, camera: CameraHole?) {
    fun change(update: (IslandAppearance) -> IslandAppearance) = IslandRepository.updateAppearance(update)

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenTitle("Wygląd")
        PreviewStage(appearance)

        SectionTitle("Kolor")
        AccentRow(appearance.accent) { accent -> change { it.copy(accent = accent) } }

        SectionTitle("Animacja")
        BounceRow(appearance.bounce) { bounce -> change { it.copy(bounce = bounce) } }

        SectionTitle("Rozmiar")
        SizePresets(appearance, ::change)
        Spacer(Modifier.height(12.dp))
        SettingsGroup(
            listOf(
                { SliderRow("Szerokość", appearance.collapsedWidth, 36..180, "dp") { v -> change { it.copy(collapsedWidth = v) } } },
                { SliderRow("Wysokość", appearance.collapsedHeight, 28..48, "dp") { v -> change { it.copy(collapsedHeight = v) } } },
                { SliderRow("Szerokość panelu", appearance.expandedWidth, 300..400, "dp") { v -> change { it.copy(expandedWidth = v) } } },
                { SliderRow("Zaokrąglenie panelu", appearance.cornerRadius, 16..56, "dp") { v -> change { it.copy(cornerRadius = v) } } },
                { SliderRow("Obramowanie", appearance.borderWidth.roundToInt(), 0..3, "dp") { v -> change { it.copy(borderWidth = v.toFloat()) } } },
            ),
        )

        SectionTitle("Położenie")
        PositionGroup(appearance, camera, ::change)

        TextButton(
            onClick = { IslandRepository.updateAppearance { IslandAppearance() } },
            modifier = Modifier.padding(top = 8.dp),
        ) { Text("Przywróć domyślny wygląd") }
        Spacer(Modifier.height(32.dp))
    }
}

/** Górny fragment telefonu z prawdziwą wyspą w środku. Działa, nawet zanim użytkownik da zgody. */
@Composable
private fun PreviewStage(appearance: IslandAppearance) {
    var shown by rememberSaveable { mutableIntStateOf(0) }
    val state = remember(appearance, shown) {
        val base = when (shown) {
            0 -> IslandState()
            1 -> Samples.two()
            2 -> Samples.media()
            else -> Samples.notification()
        }
        base.copy(expanded = shown == 2, appearance = appearance)
    }
    val colors = MaterialTheme.colorScheme
    val screenWidth = LocalConfiguration.current.screenWidthDp

    Column {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(264.dp)
                .clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                .background(colors.secondaryContainer)
                .clipToBounds()
                .semantics { contentDescription = "Podgląd wyspy" },
        ) {
            // Podgląd jest węższy od ekranu, więc zmniejszamy skalę, żeby proporcje się zgadzały.
            val scale = maxWidth.value / screenWidth
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
                val inner = LocalDensity.current
                val top = with(inner) { 10.dp.roundToPx() }
                val width = with(density) { maxWidth.roundToPx() }
                IslandSurface(state, IslandPlacement(topPx = top, screenWidthPx = width), NoIslandActions)
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, top + (appearance.collapsedHeight / 2f).dp.toPx())
                    drawCircle(Color(0xFF17181C), radius = 12.5.dp.toPx(), center = center)
                    drawCircle(Color(0xFF2B3040), radius = 5.dp.toPx(), center = center)
                }
            }
        }
        ChoiceRow(listOf("Spoczynek", "Dwie naraz", "Muzyka", "Wiadomość"), shown, Modifier.padding(top = 12.dp)) { shown = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceRow(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = index == selected,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                icon = {},
                label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
            )
        }
    }
}

@Composable
private fun BounceRow(bounce: Int, onSelect: (Int) -> Unit) {
    ChoiceRow(listOf("Spokojna", "Sprężysta", "Żywa"), bounce, onSelect = onSelect)
}

private class SizePreset(val label: String, val width: Int, val height: Int, val corner: Int)

private val Presets = listOf(
    SizePreset("Jak w iPhonie", 122, 36, 42),
    SizePreset("Mała", 92, 32, 36),
    SizePreset("Sam aparat", 36, 36, 42),
)

@Composable
private fun SizePresets(appearance: IslandAppearance, change: ((IslandAppearance) -> IslandAppearance) -> Unit) {
    // Własny rozmiar z suwaków nie pasuje do żadnego zestawu, więc nic nie jest wtedy zaznaczone.
    val selected = Presets.indexOfFirst { it.width == appearance.collapsedWidth && it.height == appearance.collapsedHeight }
    ChoiceRow(Presets.map { it.label }, selected) { index ->
        val preset = Presets[index]
        change { it.copy(collapsedWidth = preset.width, collapsedHeight = preset.height, cornerRadius = preset.corner) }
    }
}

@Composable
private fun AccentRow(selected: Long, onSelect: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Accents.forEach { (value, name) ->
            val isSelected = value == selected
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(value))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(value) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black)
            }
        }
    }
}

@Composable
private fun PositionGroup(
    appearance: IslandAppearance,
    camera: CameraHole?,
    change: ((IslandAppearance) -> IslandAppearance) -> Unit,
) {
    val metrics = LocalContext.current.resources.displayMetrics
    val rows = buildList<@Composable () -> Unit> {
        add {
            SwitchRow("Dopasuj do aparatu", appearance.alignToCamera, { on ->
                change { current ->
                    if (on || camera == null) {
                        current.copy(alignToCamera = on)
                    } else {
                        // Ręczne ustawienie zaczyna się dokładnie tam, gdzie wyspa jest teraz.
                        current.copy(
                            alignToCamera = false,
                            offsetX = ((camera.centerX - metrics.widthPixels / 2) / metrics.density).roundToInt(),
                            offsetY = (camera.centerY / metrics.density - current.collapsedHeight / 2f)
                                .roundToInt().coerceAtLeast(0),
                        )
                    }
                }
            }, "Wyspa sama ustawia się na środku otworu")
        }
        if (!appearance.alignToCamera) {
            add { SliderRow("W poziomie", appearance.offsetX, -150..150, "dp") { v -> change { it.copy(offsetX = v) } } }
            add { SliderRow("Od góry", appearance.offsetY, 0..60, "dp") { v -> change { it.copy(offsetY = v) } } }
        }
        add { SliderRow("Miejsce na aparat", appearance.cameraGap, 20..56, "dp") { v -> change { it.copy(cameraGap = v) } } }
    }
    SettingsGroup(rows)
}
