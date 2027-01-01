package com.pixelisland.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.JoinRight
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.data.OverlayLayer
import com.pixelisland.app.model.IslandOptions
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.system.IslandLauncher

/** Zgody, od których zależy działanie wyspy. */
data class SetupStatus(
    val overlayReady: Boolean,
    val notificationsReady: Boolean,
    val headsetBatteryReady: Boolean,
) {
    val isComplete: Boolean get() = overlayReady && notificationsReady
}

private enum class HomeDialog { ACCESSIBILITY, LOCKED_SWITCH }

@Composable
fun HomeScreen(options: IslandOptions, layer: OverlayLayer?, setup: SetupStatus, onSetupChanged: () -> Unit) {
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf<HomeDialog?>(null) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenTitle("Pixel Island")

        MainSwitch(options.enabled, layer) { enabled ->
            IslandRepository.updateOptions { it.copy(enabled = enabled) }
            IslandLauncher.sync(context)
        }

        if (!setup.isComplete) {
            SectionTitle("Dokończ konfigurację")
            SetupSteps(setup, onAccessibility = { dialog = HomeDialog.ACCESSIBILITY })
            TextButton(onClick = { dialog = HomeDialog.LOCKED_SWITCH }) { Text("Przełącznik jest wyszarzony?") }
        }

        if (layer != null && options.enabled) {
            SectionTitle("Wypróbuj na wyspie")
            TryRow()
        }

        SectionTitle("Co pokazuje wyspa")
        ModuleSwitches(options, setup, onSetupChanged)

        SectionTitle("Ulubione aplikacje")
        FavoritesGroup()

        SectionTitle("Zachowanie")
        SettingsGroup(
            listOf(
                {
                    SwitchRow("Przytrzymaj, aby rozwinąć", options.holdToExpand, { on ->
                        IslandRepository.updateOptions { it.copy(holdToExpand = on) }
                    }, "Jak w iPhonie: dotknięcie otwiera aplikację")
                },
                {
                    SwitchRow("Druga wyspa", options.secondIsland, { on ->
                        IslandRepository.updateOptions { it.copy(secondIsland = on) }
                    }, "Kółko obok, gdy trwają dwie rzeczy naraz")
                },
                {
                    SwitchRow("Ukryj w poziomie", options.hideInLandscape, { on ->
                        IslandRepository.updateOptions { it.copy(hideInLandscape = on) }
                    }, "Wyspa nie zasłania filmów i gier")
                },
                {
                    SwitchRow("Wibracja przy dotknięciu", options.haptics, { on ->
                        IslandRepository.updateOptions { it.copy(haptics = on) }
                    })
                },
            ),
        )
        Spacer(Modifier.height(32.dp))
    }

    when (dialog) {
        HomeDialog.ACCESSIBILITY -> AccessibilityDialog(
            onDismiss = { dialog = null },
            onOpen = {
                dialog = null
                context.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            },
        )
        HomeDialog.LOCKED_SWITCH -> LockedSwitchDialog(
            onDismiss = { dialog = null },
            onOpenAppInfo = {
                dialog = null
                context.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, forThisApp = true)
            },
            onUseFallback = {
                dialog = null
                context.openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, forThisApp = true)
            },
        )
        null -> Unit
    }
}

@Composable
private fun MainSwitch(enabled: Boolean, layer: OverlayLayer?, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val on = enabled && layer != null
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = if (on) colors.primaryContainer else colors.surfaceContainerHighest,
        contentColor = if (on) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange)
                .heightIn(min = 80.dp)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        !enabled -> "Wyspa jest wyłączona"
                        layer == null -> "Wyspa czeka na zgodę"
                        else -> "Wyspa działa"
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                if (enabled && layer == OverlayLayer.APPLICATION) {
                    Text("Tryb zapasowy, pod paskiem stanu", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Switch(checked = enabled, onCheckedChange = null)
        }
    }
}

@Composable
private fun SetupSteps(setup: SetupStatus, onAccessibility: () -> Unit) {
    val context = LocalContext.current
    val rows = buildList<@Composable () -> Unit> {
        if (!setup.overlayReady) {
            add {
                StepRow(
                    "Wyspa przy aparacie",
                    "Włącz Pixel Island w ustawieniach ułatwień dostępu.",
                    "Włącz",
                    onAccessibility,
                )
            }
        }
        if (!setup.notificationsReady) {
            add {
                StepRow(
                    "Powiadomienia i muzyka",
                    "Daj dostęp do powiadomień. Z niego korzystają też rozmowy, nawigacja i odtwarzacz.",
                    "Zezwól",
                ) { context.openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
            }
        }
    }
    SettingsGroup(rows)
}

@Composable
private fun StepRow(title: String, description: String, button: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowText(title, description, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Button(onClick = onClick) { Text(button) }
    }
}

@Composable
private fun TryRow() {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TryChip("Dwie naraz", Icons.Rounded.JoinRight) { IslandRepository.showSample(Samples.two()) }
        TryChip("Muzyka", Icons.Rounded.MusicNote) { IslandRepository.showSample(Samples.media()) }
        TryChip("Powiadomienie", Icons.Rounded.Notifications) { IslandRepository.showSample(Samples.notification()) }
        TryChip("Połączenie", Icons.Rounded.Call) { IslandRepository.showSample(Samples.call()) }
        TryChip("Na żywo", Icons.Rounded.DeliveryDining) { IslandRepository.showSample(Samples.live()) }
        TryChip("Nawigacja", Icons.Rounded.Navigation) { IslandRepository.showSample(Samples.navigation()) }
        TryChip("Ładowanie", Icons.Rounded.BatteryChargingFull) {
            IslandRepository.showPopupSample(IslandPopup.CHARGING)
        }
        TryChip("Odblokowanie", Icons.Rounded.LockOpen) { IslandRepository.showPopupSample(IslandPopup.UNLOCKED) }
        TryChip("Słuchawki", Icons.Rounded.Headphones) { IslandRepository.showPopupSample(IslandPopup.HEADPHONES) }
    }
}

@Composable
private fun TryChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
    )
}

@Composable
private fun ModuleSwitches(options: IslandOptions, setup: SetupStatus, onSetupChanged: () -> Unit) {
    val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onSetupChanged()
    }
    val rows = buildList<@Composable () -> Unit> {
        add {
            SwitchRow("Muzyka", options.media, { on -> IslandRepository.updateOptions { it.copy(media = on) } },
                "Okładka, pasek utworu i sterowanie")
        }
        if (options.media) {
            add {
                SwitchRow("Kolor z okładki", options.artworkAccent, { on ->
                    IslandRepository.updateOptions { it.copy(artworkAccent = on) }
                })
            }
        }
        add {
            SwitchRow("Rozmowy", options.calls, { on -> IslandRepository.updateOptions { it.copy(calls = on) } },
                "Odbieranie, odrzucanie i czas rozmowy")
        }
        add {
            SwitchRow("Nawigacja", options.navigation, { on ->
                IslandRepository.updateOptions { it.copy(navigation = on) }
            }, "Kolejny manewr z Map Google")
        }
        add {
            SwitchRow("Aktywności na żywo", options.liveActivities, { on ->
                IslandRepository.updateOptions { it.copy(liveActivities = on) }
            }, "Dostawy, przejazdy i odliczanie z innych aplikacji")
        }
        add {
            SwitchRow("Pobieranie", options.downloads, { on ->
                IslandRepository.updateOptions { it.copy(downloads = on) }
            }, "Pierścień postępu pobierania i wysyłania plików")
        }
        add {
            SwitchRow("Latarka", options.torch, { on ->
                IslandRepository.updateOptions { it.copy(torch = on) }
            }, "Gdy świeci, z regulacją jasności")
        }
        add {
            SwitchRow("Słuchawki", options.headphones, { on ->
                IslandRepository.updateOptions { it.copy(headphones = on) }
            }, "Podłączenie i rozłączenie")
        }
        if (options.headphones && !setup.headsetBatteryReady && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add {
                ActionRow("Bateria słuchawek", "Wymaga zgody na urządzenia w pobliżu", {
                    askBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }) { Text("Zezwól", color = MaterialTheme.colorScheme.primary) }
            }
        }
        add {
            SwitchRow("Ładowanie i słaba bateria", options.charging, { on ->
                IslandRepository.updateOptions { it.copy(charging = on) }
            })
        }
        add {
            SwitchRow("Tryb dźwięku", options.soundModes, { on ->
                IslandRepository.updateOptions { it.copy(soundModes = on) }
            }, "Dzwonek, wibracje i Nie przeszkadzać")
        }
        add {
            SwitchRow("Głośność", options.volume, { on ->
                IslandRepository.updateOptions { it.copy(volume = on) }
            }, "Pasek przy zmianie głośności multimediów")
        }
        add {
            SwitchRow("Odblokowanie", options.unlock, { on ->
                IslandRepository.updateOptions { it.copy(unlock = on) }
            }, "Kłódka otwiera się po odblokowaniu telefonu")
        }
        add {
            SwitchRow("Bateria w spoczynku", options.batteryWhenIdle, { on ->
                IslandRepository.updateOptions { it.copy(batteryWhenIdle = on) }
            }, "Procent baterii, gdy nic innego się nie dzieje")
        }
    }
    SettingsGroup(rows)
}

@Composable
private fun AccessibilityDialog(onDismiss: () -> Unit, onOpen: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Usługa ułatwień dostępu") },
        text = {
            Text(
                "Android pozwala rysować przy aparacie, nad paskiem stanu, tylko usługom ułatwień dostępu. " +
                    "Ta sama usługa robi zrzut ekranu i blokuje telefon, ale tylko gdy dotkniesz tych przycisków " +
                    "na wyspie. Nie czyta ekranu i nie widzi, co robisz w innych aplikacjach.\n\nNa następnym ekranie znajdź Pixel Island i włącz przełącznik.",
            )
        },
        confirmButton = { TextButton(onClick = onOpen) { Text("Otwórz ustawienia") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Nie teraz") } },
    )
}

@Composable
private fun LockedSwitchDialog(onDismiss: () -> Unit, onOpenAppInfo: () -> Unit, onUseFallback: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wyszarzony przełącznik") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Android blokuje te zgody aplikacjom instalowanym spoza sklepu. Aby je odblokować, otwórz " +
                        "informacje o aplikacji, dotknij menu ⋮ w prawym górnym rogu i wybierz " +
                        "„Zezwól na ustawienia z ograniczeniami”.",
                )
                TextButton(onClick = onOpenAppInfo) { Text("Informacje o aplikacji") }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Jeśli masz włączoną Zaawansowaną ochronę, Android nie pozwoli na usługę ułatwień dostępu. " +
                        "Możesz wtedy użyć trybu zapasowego: wyspa pojawi się tuż pod paskiem stanu.",
                )
                TextButton(onClick = onUseFallback) { Text("Użyj trybu zapasowego") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } },
    )
}

private fun Context.openSettings(action: String, forThisApp: Boolean = false) {
    val intent = Intent(action)
    if (forThisApp) intent.data = Uri.fromParts("package", packageName, null)
    startActivity(intent)
}
