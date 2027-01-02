package com.pixelisland.app.ui

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixelisland.app.MediaNotificationListener
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.IslandOptions
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.system.AppLookup
import com.pixelisland.app.system.PopupConsent
import com.pixelisland.app.system.openApp
import com.pixelisland.app.system.sendFromIsland

@Composable
fun NotificationsScreen(options: IslandOptions) {
    val context = LocalContext.current
    val apps = remember { AppLookup(context.applicationContext) }
    val history by IslandRepository.history.collectAsState()
    val muted by IslandRepository.mutedPackages.collectAsState()
    val known by IslandRepository.knownPackages.collectAsState()
    var showApps by rememberSaveable { mutableStateOf(false) }
    val knownApps = remember(known) { known.map { it to apps.label(it) }.sortedBy { it.second.lowercase() } }

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
        item { ScreenTitle("Powiadomienia") }
        item { NotificationSwitches(options) }

        if (knownApps.isNotEmpty()) {
            item { SectionTitle("Aplikacje na wyspie") }
            item {
                GroupRow(isFirst = true, isLast = !showApps) {
                    ActionRow(
                        if (showApps) "Zwiń listę" else "Wybierz aplikacje",
                        if (muted.isEmpty()) "Wszystkie włączone" else "Wyłączone: ${muted.size}",
                        { showApps = !showApps },
                    ) { Icon(if (showApps) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null) }
                }
            }
            if (showApps) {
                itemsIndexed(knownApps, key = { _, app -> "app:" + app.first }) { index, (packageName, label) ->
                    Box(Modifier.padding(top = 2.dp)) {
                        GroupRow(isFirst = false, isLast = index == knownApps.lastIndex) {
                            SwitchRow(
                                label,
                                packageName !in muted,
                                { on -> IslandRepository.setMuted(packageName, muted = !on) },
                                leading = { AppIcon(apps, packageName) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) { SectionTitle("Historia") }
                if (history.isNotEmpty()) {
                    // Przycisk jest wyższy od nagłówka, więc przesuwamy go na tę samą linię tekstu.
                    TextButton(IslandRepository::clearHistory, Modifier.offset(y = 10.dp)) { Text("Wyczyść") }
                }
            }
        }
        if (history.isEmpty()) {
            item {
                Text(
                    if (options.keepHistory) {
                        "Tu pojawią się powiadomienia, które pokaże wyspa. Zostają tylko w tym telefonie."
                    } else {
                        "Historia jest wyłączona."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
        itemsIndexed(history, key = { _, item -> "history:" + listOf(item.key, item.title, item.text) }) { index, item ->
            Box(Modifier.padding(top = if (index == 0) 0.dp else 2.dp)) {
                GroupRow(isFirst = index == 0, isLast = index == history.lastIndex) {
                    HistoryRow(item, apps) {
                        val current = MediaNotificationListener.instance?.refreshed(item) ?: item
                        if (current.contentIntent?.sendFromIsland(context) != true) context.openApp(item.packageName)
                        IslandRepository.clearNotification(item.key)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationSwitches(options: IslandOptions) {
    val changePopups = rememberPopupSwitch()
    val rows = buildList<@Composable () -> Unit> {
        add {
            SwitchRow("Pokazuj na wyspie", options.notifications, { on ->
                IslandRepository.updateOptions { it.copy(notifications = on) }
            }, "Bez cichych powiadomień i pasków postępu")
        }
        if (options.notifications) {
            add {
                SwitchRow("Od razu otwieraj panel", options.expandOnNotification, { on ->
                    IslandRepository.updateOptions { it.copy(expandOnNotification = on) }
                })
            }
            add {
                SwitchRow("Zawsze ukrywaj treść na blokadzie", options.hideContentWhenLocked, { on ->
                    IslandRepository.updateOptions { it.copy(hideContentWhenLocked = on) }
                }, "Gdy wyłączone, decydują ustawienia telefonu")
            }
            if (PopupConsent.isSupported) {
                add {
                    SwitchRow(
                        "Ukryj systemowe dymki", options.hideSystemPopups, changePopups,
                        "Powiadomienie wyskakuje tylko na wyspie. Dźwięk i lista powiadomień zostają",
                    )
                }
            }
            add {
                SwitchRow("Zapisuj historię", options.keepHistory, { on ->
                    IslandRepository.updateOptions { it.copy(keepHistory = on) }
                }, "Ostatnie 50. Wyłączenie usuwa zapisane")
            }
        }
    }
    SettingsGroup(rows)
}

/** Przełącznik dymków. Przy pierwszym włączeniu tłumaczy, o co zapyta Android, i prowadzi przez wybór urządzenia. */
@Composable
private fun rememberPopupSwitch(): (Boolean) -> Unit {
    val context = LocalContext.current
    var step by remember { mutableStateOf<PopupStep?>(null) }
    val askSystem = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}
    val askNearby = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        step = if (granted) PopupStep.DEVICES else null
    }

    fun turn(on: Boolean) {
        IslandRepository.updateOptions { it.copy(hideSystemPopups = on) }
        MediaNotificationListener.instance?.syncPopups()
    }

    when (step) {
        PopupStep.EXPLAIN -> AlertDialog(
            onDismissRequest = { step = null },
            title = { Text("Dymki tylko na wyspie") },
            text = {
                Text(
                    "Android pozwala na to tylko aplikacjom połączonym z urządzeniem Bluetooth, na przykład ze " +
                        "słuchawkami albo zegarkiem. Wybierzesz jedno ze sparowanych i potwierdzisz to w pytaniu systemu. " +
                        "Nie musi być włączone.\n\n" +
                        "Pixel Island wyłączy potem „Wyświetlaj na ekranie” w powiadomieniach innych aplikacji. " +
                        "Dźwięk, wibracja i lista powiadomień zostają, a rozmowy i budziki się nie zmieniają. " +
                        "Pierwszy dymek z każdej aplikacji może się jeszcze pokazać.\n\n" +
                        "Zanim odinstalujesz Pixel Island, wyłącz ten przełącznik, żeby dymki wróciły.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) askNearby.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }) { Text("Dalej") }
            },
            dismissButton = { TextButton(onClick = { step = null }) { Text("Nie teraz") } },
        )

        PopupStep.DEVICES -> DeviceDialog(
            onDismiss = { step = null },
            onChoose = { device ->
                step = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PopupConsent.request(
                        context, device,
                        onAsk = { askSystem.launch(IntentSenderRequest.Builder(it).build()) },
                        onResult = { granted -> if (granted) turn(true) },
                    )
                }
            },
        )

        null -> Unit
    }
    return { on -> if (on && !PopupConsent.isGranted(context)) step = PopupStep.EXPLAIN else turn(on) }
}

private enum class PopupStep { EXPLAIN, DEVICES }

@Composable
private fun DeviceDialog(onDismiss: () -> Unit, onChoose: (PopupConsent.Device) -> Unit) {
    val context = LocalContext.current
    val devices = remember { PopupConsent.pairedDevices(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (devices.isEmpty()) "Brak sparowanych urządzeń" else "Wybierz urządzenie") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (devices.isEmpty()) {
                    Text(
                        "Włącz Bluetooth i sparuj dowolne urządzenie. Bez niego dymki można wyłączyć ręcznie: przytrzymaj " +
                            "powiadomienie na liście, otwórz jego ustawienia i wyłącz „Wyświetlaj na ekranie”.",
                    )
                }
                devices.forEach { device ->
                    Text(
                        device.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { onChoose(device) }.padding(vertical = 14.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } },
    )
}

@Composable
private fun HistoryRow(item: NotificationInfo, apps: AppLookup, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        AppIcon(apps, item.packageName)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.text.isNotBlank()) {
                Text(
                    item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                item.appName + ", " + relativeTime(item.timestamp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

private fun relativeTime(timestamp: Long): CharSequence {
    val now = System.currentTimeMillis()
    return if (now - timestamp < DateUtils.MINUTE_IN_MILLIS) {
        "przed chwilą"
    } else {
        DateUtils.getRelativeTimeSpanString(timestamp, now, DateUtils.MINUTE_IN_MILLIS)
    }
}

@Composable
private fun AppIcon(apps: AppLookup, packageName: String) {
    val icon = remember(packageName) { apps.icon(packageName)?.asImageBitmap() }
    if (icon == null) {
        Spacer(Modifier.size(36.dp))
    } else {
        Image(icon, contentDescription = null, modifier = Modifier.size(36.dp).clip(CircleShape))
    }
}
