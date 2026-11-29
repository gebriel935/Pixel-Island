package com.pixelisland.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class MainActivity : ComponentActivity() {

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IslandStateRepository.loadConfiguration(this)
        requestNeededRuntimePermissions()
        restoreOverlayServiceIfEnabled()

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF64B5F6),
                    secondary = Color(0xFF1DB954),
                    background = Color(0xFF0A0B0E),
                    surface = Color(0xFF14171F)
                )
            ) {
                PixelIslandAppShell(
                    onRequestRuntimePermissions = { requestNeededRuntimePermissions() },
                    onToggleOverlayService = { shouldRun ->
                        val intent = Intent(this, IslandOverlayService::class.java)
                        if (shouldRun && (Settings.canDrawOverlays(this) || isAccessibilityServiceEnabled(this))) {
                            IslandStateRepository.setUserServiceEnabled(this, true)
                            runCatching { startForegroundService(intent) }
                        } else {
                            IslandStateRepository.setUserServiceEnabled(this, false)
                            runCatching { stopService(intent) }
                        }
                    }
                )
            }
        }
    }

    private fun restoreOverlayServiceIfEnabled() {
        if (IslandStateRepository.isUserServiceEnabledInPrefs(this) &&
            !IslandStateRepository.isServiceRunning.value &&
            (Settings.canDrawOverlays(this) || isAccessibilityServiceEnabled(this))
        ) {
            runCatching {
                startForegroundService(Intent(this, IslandOverlayService::class.java))
            }
        }
    }

    private fun requestNeededRuntimePermissions() {
        val permissionsToAsk = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToAsk.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToAsk.add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (permissionsToAsk.isNotEmpty()) {
            runtimePermissionsLauncher.launch(permissionsToAsk.toTypedArray())
        }
    }
}

@Composable
fun PixelIslandAppShell(
    onRequestRuntimePermissions: () -> Unit,
    onToggleOverlayService: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableIntStateOf(0) }

    var hasOverlayPermission by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var hasAccessibilityService by remember {
        mutableStateOf(isAccessibilityServiceEnabled(context))
    }
    var hasNotificationListener by remember {
        mutableStateOf(isNotificationListenerEnabled(context.packageName, context))
    }
    var hasBluetoothConnect by remember {
        mutableStateOf(checkBluetoothConnectPermission(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasAccessibilityService = isAccessibilityServiceEnabled(context)
                hasNotificationListener =
                    isNotificationListenerEnabled(context.packageName, context)
                hasBluetoothConnect = checkBluetoothConnectPermission(context)
                IslandStateRepository.syncInitialBatteryState(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        containerColor = Color(0xFF0A0B0E),
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF12141B),
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Pulpit") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Tune, contentDescription = null) },
                    label = { Text("Wygląd 9a") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Timer, contentDescription = null) },
                    label = { Text("Timer i Testy") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            PremiumHeaderBanner()

            when (selectedTab) {
                0 -> DashboardAndModulesTab(
                    hasOverlayPermission = hasOverlayPermission,
                    hasAccessibilityService = hasAccessibilityService,
                    hasNotificationListener = hasNotificationListener,
                    hasBluetoothConnect = hasBluetoothConnect,
                    onRequestRuntimePermissions = onRequestRuntimePermissions,
                    onToggleOverlayService = onToggleOverlayService
                )
                1 -> AppearancePersonalizationTab()
                2 -> TimerAndSimulationLabTab()
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PremiumHeaderBanner() {
    val isServiceRunning by IslandStateRepository.isServiceRunning.collectAsState()
    val appearance by IslandStateRepository.appearance.collectAsState()
    val accent = Color(appearance.accentColorHex)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.25f),
                        Color(0xFF151821),
                        Color(0xFF101218)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = accent.copy(alpha = 0.4f),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Pixel Island",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.22f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "PIXEL 9a • ANDROID 17",
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isServiceRunning) {
                        "Nakładka systemowa działa wokół przedniego aparatu"
                    } else {
                        "Włącz usługę poniżej, aby aktywować Dynamic Island"
                    },
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (isServiceRunning) Color(0xFF00E676) else Color(0xFFFF5252))
            )
        }
    }
}

@Composable
private fun DashboardAndModulesTab(
    hasOverlayPermission: Boolean,
    hasAccessibilityService: Boolean,
    hasNotificationListener: Boolean,
    hasBluetoothConnect: Boolean,
    onRequestRuntimePermissions: () -> Unit,
    onToggleOverlayService: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val isServiceRunning by IslandStateRepository.isServiceRunning.collectAsState()
    val modules by IslandStateRepository.modules.collectAsState()
    val media by IslandStateRepository.mediaInfo.collectAsState()
    val battery by IslandStateRepository.batteryInfo.collectAsState()
    val bluetooth by IslandStateRepository.bluetoothInfo.collectAsState()

    // Karta główna włącznika i uprawnień
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Status i uprawnienia systemowe",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            PermissionStatusRow(
                title = "Kliki przy kamerze (Usługa dostępności)",
                subtitle = if (hasAccessibilityService) {
                    "Aktywna • Wyspa może używać warstwy dostępności"
                } else {
                    "Włącz, aby przetestować klikalność wyspy na pasku statusu"
                },
                isGranted = hasAccessibilityService,
                buttonLabel = if (hasAccessibilityService) "Aktywna" else "Włącz",
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                }
            )

            PermissionStatusRow(
                title = "Nakładka ekranowa (WindowManager)",
                subtitle = if (hasOverlayPermission) {
                    "Uprawnienie aktywne"
                } else {
                    "Wymagane do wyświetlania wyspy"
                },
                isGranted = hasOverlayPermission,
                buttonLabel = if (hasOverlayPermission) "Ustawienia" else "Włącz",
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    runCatching { context.startActivity(intent) }
                }
            )

            PermissionStatusRow(
                title = "Spotify, MediaSession i Powiadomienia",
                subtitle = if (hasNotificationListener) {
                    "Dostęp do sesji audio i powiadomień aktywny"
                } else {
                    "Wymagane dla Spotify oraz podglądu wiadomości"
                },
                isGranted = hasNotificationListener,
                buttonLabel = if (hasNotificationListener) "Gotowe" else "Przyznaj",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        )
                    }
                }
            )

            PermissionStatusRow(
                title = "Słuchawki Bluetooth (BLUETOOTH_CONNECT)",
                subtitle = if (hasBluetoothConnect) {
                    "Wykrywanie nazwy i baterii słuchawek aktywne"
                } else {
                    "Wymagane na Androidzie 12–17 dla słuchawek"
                },
                isGranted = hasBluetoothConnect,
                buttonLabel = if (hasBluetoothConnect) "OK" else "Zezwól",
                onClick = onRequestRuntimePermissions
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Usługa nakładki Pixel Island",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = if (isServiceRunning) {
                            "Działa w tle • Dotknij wyspy, aby ją rozwinąć"
                        } else {
                            "Zatrzymana"
                        },
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = { enabled ->
                        if (enabled && !hasOverlayPermission && !hasAccessibilityService) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            runCatching { context.startActivity(intent) }
                        } else {
                            onToggleOverlayService(enabled)
                        }
                    }
                )
            }
        }
    }

    // Karta telemetrii na żywo
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Telemetria wyspy na żywo",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            TelemetryBadgeRow(
                icon = Icons.Default.MusicNote,
                title = "Sesja audio / Spotify",
                value = if (media.hasActiveSession) {
                    "${media.title} — ${media.artist}"
                } else {
                    "Brak aktywnego odtwarzania"
                },
                tint = Color(0xFF1DB954)
            )

            TelemetryBadgeRow(
                icon = Icons.Default.BatteryChargingFull,
                title = "Zasilanie i temperatura ogniwa",
                value = "${battery.level}% • ${battery.powerSource} • ${battery.temperatureCelsius}°C",
                tint = Color(0xFF00E676)
            )

            TelemetryBadgeRow(
                icon = Icons.Default.Headphones,
                title = "Audio Bluetooth",
                value = if (bluetooth.isConnected) {
                    val bat = if (bluetooth.batteryLevel in 0..100) " (${bluetooth.batteryLevel}%)" else ""
                    "Połączono: ${bluetooth.deviceName}$bat"
                } else {
                    "Brak połączonych słuchawek"
                },
                tint = Color(0xFF64B5F6)
            )
        }
    }

    // Karta przełączników modułów funkcyjnych
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Aktywne moduły wyspy",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            ModuleToggleRow(
                title = "Moduł Spotify i MediaSession",
                subtitle = "Okładka albumu, equalizer, pasek czasu i sterowanie muzyką",
                checked = modules.enableMediaModule,
                onCheckedChange = { enabled ->
                    IslandStateRepository.updateModules(context) {
                        it.copy(enableMediaModule = enabled)
                    }
                }
            )

            ModuleToggleRow(
                title = "Automatyczny zielony akcent dla Spotify",
                subtitle = "Zmienia podświetlenie wyspy na #1DB954 podczas grania ze Spotify",
                checked = modules.enableSpotifyAutoAccent,
                onCheckedChange = { enabled ->
                    IslandStateRepository.updateModules(context) {
                        it.copy(enableSpotifyAutoAccent = enabled)
                    }
                }
            )

            ModuleToggleRow(
                title = "Moduł słuchawek Bluetooth",
                subtitle = "Animacja połączenia i stan baterii słuchawek",
                checked = modules.enableBluetoothModule,
                onCheckedChange = { enabled ->
                    IslandStateRepository.updateModules(context) {
                        it.copy(enableBluetoothModule = enabled)
                    }
                }
            )

            ModuleToggleRow(
                title = "Moduł powiadomień przychodzących",
                subtitle = "Wyskakujący podgląd wiadomości bezpośrednio na wyspie",
                checked = modules.enableNotificationsModule,
                onCheckedChange = { enabled ->
                    IslandStateRepository.updateModules(context) {
                        it.copy(enableNotificationsModule = enabled)
                    }
                }
            )

            ModuleToggleRow(
                title = "Automatycznie rozwijaj przy nowym powiadomieniu",
                subtitle = "Otwiera pełny panel wyspy po nadejściu wiadomości",
                checked = modules.autoExpandOnNotification,
                onCheckedChange = { enabled ->
                    IslandStateRepository.updateModules(context) {
                        it.copy(autoExpandOnNotification = enabled)
                    }
                }
            )

            ModuleToggleRow(
                title = "Animacja podłączenia ładowarki",
                subtitle = "Pokazuje moc/źródło ładowania i procent baterii",
                checked = modules.enableBatteryModule,
                onCheckedChange = { enabled ->
                    IslandStateRepository.updateModules(context) {
                        it.copy(enableBatteryModule = enabled)
                    }
                }
            )

            ModuleToggleRow(
                title = "Wibracje haptyczne (Haptic Feedback)",
                subtitle = "Delikatny impuls przy dotknięciu i przytrzymaniu wyspy",
                checked = modules.enableHapticFeedback,
                onCheckedChange = { enabled ->
                    IslandStateRepository.updateModules(context) {
                        it.copy(enableHapticFeedback = enabled)
                    }
                }
            )
        }
    }
}

@Composable
private fun AppearancePersonalizationTab() {
    val context = LocalContext.current
    val appearance by IslandStateRepository.appearance.collectAsState()

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Szybkie profile wymiarów (Google Pixel 9a)",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        IslandStateRepository.updateAppearance(context) {
                            it.copy(
                                collapsedWidthDp = 114,
                                collapsedHeightDp = 34,
                                cameraDeadZoneDp = 26,
                                cornerRadiusDp = 26
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Kompakt", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        IslandStateRepository.updateAppearance(context) {
                            IslandAppearance(accentColorHex = it.accentColorHex)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pixel 9a Domyślny", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        IslandStateRepository.updateAppearance(context) {
                            it.copy(
                                collapsedWidthDp = 160,
                                collapsedHeightDp = 40,
                                expandedWidthDp = 376,
                                expandedHeightDp = 224,
                                cameraDeadZoneDp = 34
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Szeroki HUD", fontSize = 12.sp)
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            Text(
                text = "Precyzyjna kalibracja wycięcia kamery",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            LabeledSlider(
                label = "Przesunięcie poziome (Offset X): ${appearance.offsetXDp} dp",
                value = appearance.offsetXDp.toFloat(),
                valueRange = -100f..100f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(offsetXDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Przesunięcie pionowe (Offset Y): ${appearance.offsetYDp} dp",
                value = appearance.offsetYDp.toFloat(),
                valueRange = 0f..55f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(offsetYDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Strefa martwa obiektywu aparatu: ${appearance.cameraDeadZoneDp} dp",
                value = appearance.cameraDeadZoneDp.toFloat(),
                valueRange = 18f..54f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(cameraDeadZoneDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Szerokość zwiniętej wyspy: ${appearance.collapsedWidthDp} dp",
                value = appearance.collapsedWidthDp.toFloat(),
                valueRange = 96f..220f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(collapsedWidthDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Wysokość zwiniętej wyspy: ${appearance.collapsedHeightDp} dp",
                value = appearance.collapsedHeightDp.toFloat(),
                valueRange = 28f..56f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(collapsedHeightDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Szerokość rozwiniętego panelu: ${appearance.expandedWidthDp} dp",
                value = appearance.expandedWidthDp.toFloat(),
                valueRange = 300f..392f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(expandedWidthDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Wysokość rozwiniętego panelu: ${appearance.expandedHeightDp} dp",
                value = appearance.expandedHeightDp.toFloat(),
                valueRange = 170f..260f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(expandedHeightDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Promień zaokrąglenia rogów: ${appearance.cornerRadiusDp} dp",
                value = appearance.cornerRadiusDp.toFloat(),
                valueRange = 14f..42f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(cornerRadiusDp = v.toInt())
                    }
                }
            )

            LabeledSlider(
                label = "Grubość obramowania LED: ${"%.1f".format(appearance.borderWidthDp)} dp",
                value = appearance.borderWidthDp,
                valueRange = 0.5f..3.5f,
                onValueChange = { v ->
                    IslandStateRepository.updateAppearance(context) {
                        it.copy(borderWidthDp = v)
                    }
                }
            )

            Text(
                text = "Fizyka sprężystości animacji (Spring Bounce):",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val levels = listOf(0 to "Klasyczna", 1 to "Sprężysta", 2 to "Ultra Bounce")
                levels.forEach { (level, name) ->
                    FilterChip(
                        selected = appearance.springBounceLevel == level,
                        onClick = {
                            IslandStateRepository.updateAppearance(context) {
                                it.copy(springBounceLevel = level)
                            }
                        },
                        label = { Text(name) }
                    )
                }
            }

            Text(
                text = "Motyw kolorystyczny wyspy:",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            val colorPresets = listOf(
                0xFF64B5F6L to "Pixel Blue",
                0xFF1DB954L to "Spotify Green",
                0xFFBB86FCL to "Obsidian Violet",
                0xFFFFB74DL to "Amber Gold",
                0xFFFF7043L to "Coral Sunset",
                0xFFFFFFFFL to "Monochrome"
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                colorPresets.forEach { (hex, _) ->
                    val selected = appearance.accentColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) Color.White else Color.Black,
                                shape = CircleShape
                            )
                            .clickable {
                                IslandStateRepository.updateAppearance(context) {
                                    it.copy(accentColorHex = hex)
                                }
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerAndSimulationLabTab() {
    val timer by IslandStateRepository.timerInfo.collectAsState()
    val recentNotifications by IslandStateRepository.recentNotifications.collectAsState()

    // Karta Timera
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Sterowanie Timerem na wyspie",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m", 1800 to "30m").forEach { (sec, label) ->
                    Button(
                        onClick = { IslandStateRepository.startTimer(sec) },
                        modifier = Modifier.weight(1f),
                        contentPadding = ButtonDefaults.TextButtonContentPadding
                    ) {
                        Text(label, fontSize = 12.sp)
                    }
                }
            }

            if (timer.isActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (timer.isFinishedAlert) {
                            "Alarm: Czas minął!"
                        } else {
                            "Odliczanie: ${timer.formattedTime()}"
                        },
                        color = if (timer.isFinishedAlert) Color(0xFFFF5252) else Color(0xFFFFB74D),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { IslandStateRepository.addOneMinuteToTimer() }) {
                            Text("+1 min")
                        }
                        OutlinedButton(onClick = { IslandStateRepository.toggleTimerPause() }) {
                            Text(if (timer.isRunning) "Pauza" else "Wznów")
                        }
                        OutlinedButton(onClick = { IslandStateRepository.stopAndResetTimer() }) {
                            Text("Reset")
                        }
                    }
                }
            }
        }
    }

    // Centrum Testowe (symulacja wszystkich stanów bez czekania na zdarzenia zewnętrzne)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Centrum symulacji zdarzeń (Live Preview)",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Text(
                text = "Przetestuj natychmiast wszystkie animacje wyspy Pixel Island:",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp
            )

            Button(
                onClick = {
                    IslandStateRepository.updateMedia(
                        MediaInfo(
                            isPlaying = true,
                            title = "Midnight City",
                            artist = "M83 • Hurry Up, We're Dreaming",
                            album = "Hurry Up, We're Dreaming",
                            packageName = MediaNotificationListener.SPOTIFY_PACKAGE,
                            isSpotify = true,
                            durationMs = 243_000L,
                            positionMs = 112_000L
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.Black)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Symuluj odtwarzanie utworu w Spotify",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = {
                    IslandStateRepository.onBluetoothHeadsetEvent(
                        connected = true,
                        deviceName = "Pixel Buds Pro 2",
                        batteryLevel = 94
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Headphones, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Symuluj połączenie słuchawek Pixel Buds Pro 2 (94%)")
            }

            OutlinedButton(
                onClick = {
                    IslandStateRepository.postIslandNotification(
                        IslandNotificationInfo(
                            key = "sim_${System.currentTimeMillis()}",
                            appName = "Wiadomości",
                            packageName = "com.google.android.apps.messaging",
                            title = "Kasia",
                            text = "Wpadniesz dzisiaj przetestować nowy Pixel Island na Pixelu 9a?",
                            timestamp = System.currentTimeMillis(),
                            showPopup = true
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Symuluj przychodzące powiadomienie z komunikatora")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { IslandStateRepository.triggerChargingShowcase() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test ładowania")
                }
                OutlinedButton(
                    onClick = { IslandStateRepository.toggleExpanded() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Rozwiń / Zwiń")
                }
            }
        }
    }

    // Historia ostatnich powiadomień przechwyconych przez wyspę
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ostatnie powiadomienia na wyspie (${recentNotifications.size})",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                if (recentNotifications.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Wyczyść",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { IslandStateRepository.clearNotificationHistory() }
                    )
                }
            }

            if (recentNotifications.isEmpty()) {
                Text(
                    text = "Brak zapisanych powiadomień w bieżącej sesji.",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp
                )
            } else {
                recentNotifications.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1C202B))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.appName,
                                color = Color(0xFF64B5F6),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (item.text.isNotBlank()) {
                            Text(
                                text = item.text,
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isGranted) Color(0xFF00E676) else Color(0xFFFFB74D),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = subtitle,
                    color = if (isGranted) Color(0xFF00E676) else Color(0xFFFFB74D),
                    fontSize = 11.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(onClick = onClick) {
            Text(buttonLabel, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TelemetryBadgeRow(
    icon: ImageVector,
    title: String,
    value: String,
    tint: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1B1F2A))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = title, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
            Text(
                text = value,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ModuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 13.sp
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    if (IslandAccessibilityService.activeInstance != null) return true
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    val expectedComponent =
        "${context.packageName}/${IslandAccessibilityService::class.java.canonicalName}"
    val expectedShort = "${context.packageName}/.IslandAccessibilityService"
    return enabledServices.contains(expectedComponent) || enabledServices.contains(expectedShort)
}

private fun isNotificationListenerEnabled(
    packageName: String,
    context: Context
): Boolean {
    val flat = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    ) ?: return false
    return flat.contains(packageName)
}

private fun checkBluetoothConnectPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
