package com.pixelisland.app.island

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixelisland.app.R
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.system.AppLookup
import java.util.Date

@Composable
internal fun QuickIsland(state: IslandState, actions: IslandActions) {
    val context = LocalContext.current
    val now by rememberNow(true, 1_000L, System::currentTimeMillis)
    var choosingTime by remember { mutableStateOf(false) }
    val favorites by IslandRepository.favorites.collectAsState()

    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        CameraRow(
            state.appearance.collapsedHeight.dp,
            state.appearance.cameraGap.dp,
            horizontalPadding = Side + 4.dp,
            start = { Label(DateFormat.getTimeFormat(context).format(Date(now))) },
            end = {
                val color = batteryColor(state.battery.level, state.battery.isCharging)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label("${state.battery.level}%", color)
                    BatteryGlyph(state.battery.level, color)
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp)) {
            val tile = Modifier.weight(1f)
            if (state.torch.isAvailable) {
                QuickTile(TorchFeature.icon, stringResource(TorchFeature.title), tile, state.torch.isOn) {
                    actions.setTorch(!state.torch.isOn)
                }
            }
            QuickTile(TimerFeature.icon, stringResource(TimerFeature.title), tile, choosingTime) {
                choosingTime = !choosingTime
            }
            QuickTile(StopwatchFeature.icon, stringResource(StopwatchFeature.title), tile) {
                if (state.stopwatch.isActive) actions.expand(IslandPanel.STOPWATCH) else actions.toggleStopwatch()
            }
            if (actions.hasSystemButtons) {
                QuickTile(Icons.Rounded.Screenshot, stringResource(R.string.screenshot), tile, onClick = actions::takeScreenshot)
                QuickTile(Icons.Rounded.Lock, stringResource(R.string.lock_phone), tile, onClick = actions::lockScreen)
            }
            QuickTile(Icons.Rounded.Settings, stringResource(R.string.settings), tile, onClick = actions::openSettings)
        }
        if (choosingTime) {
            // Przy komplecie minutników nowy by się nie zmieścił, więc nie udajemy, że można go dodać.
            if (state.timers.size < IslandRepository.MAX_TIMERS) Row(
                Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(1, 5, 10, 25).forEach { minutes ->
                    TextButtonPill(
                        stringResource(R.string.minutes_short, minutes),
                        { actions.startTimer(minutes * 60_000L) },
                        Modifier.weight(1f),
                        container = IslandColors.Orange.copy(alpha = 0.3f),
                        content = IslandColors.Orange,
                    )
                }
            }
            TextButtonPill(
                stringResource(R.string.reminder_write),
                actions::startReminder,
                Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 8.dp),
                container = IslandColors.Blue.copy(alpha = 0.3f),
                content = IslandColors.Blue,
            )
        }
        if (state.calendar.exists) NextEventRow(state, actions)
        if (favorites.isNotEmpty()) FavoriteApps(favorites, actions)
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .pressable(label, onClick)
            .semantics(mergeDescendants = true) { role = Role.Button },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(if (active) Color.White else IslandColors.Raised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (active) Color.Black else Color.White, modifier = Modifier.size(25.dp))
        }
        Text(
            label,
            style = IslandType.Tile,
            color = IslandColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp),
        )
    }
}

@Composable
private fun FavoriteApps(packages: List<String>, actions: IslandActions) {
    val context = LocalContext.current
    val apps = remember { AppLookup(context.applicationContext) }
    Row(
        Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
    ) {
        packages.forEach { packageName ->
            val label = remember(packageName) { apps.label(packageName) }
            Picture(
                remember(packageName) { apps.icon(packageName) },
                Icons.Rounded.Apps,
                50.dp,
                CircleShape,
                Modifier.pressable(label) { actions.openApp(packageName) }.semantics { contentDescription = label },
            )
        }
    }
}
