package com.pixelisland.app

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class CollapsedPillMode {
    NOTIFICATION_POPUP,
    BLUETOOTH_POPUP,
    CHARGING_POPUP,
    TIMER_FINISHED_ALERT,
    COMPACT_STATUS
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay(onOverlaySizeChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val view = LocalView.current

    val isExpanded by IslandStateRepository.isExpanded.collectAsState()
    val media by IslandStateRepository.mediaInfo.collectAsState()
    val battery by IslandStateRepository.batteryInfo.collectAsState()
    val timer by IslandStateRepository.timerInfo.collectAsState()
    val bluetooth by IslandStateRepository.bluetoothInfo.collectAsState()
    val notification by IslandStateRepository.notificationInfo.collectAsState()
    val modules by IslandStateRepository.modules.collectAsState()
    val appearance by IslandStateRepository.appearance.collectAsState()

    val spotifyGreen = Color(0xFF1DB954)
    val baseAccent = if (modules.enableSpotifyAutoAccent && media.isSpotify && media.hasActiveSession) {
        spotifyGreen
    } else {
        Color(appearance.accentColorHex)
    }

    val pillMode = when {
        notification.showPopup -> CollapsedPillMode.NOTIFICATION_POPUP
        bluetooth.showPopupAnimation -> CollapsedPillMode.BLUETOOTH_POPUP
        battery.showChargingAnimation -> CollapsedPillMode.CHARGING_POPUP
        timer.isFinishedAlert -> CollapsedPillMode.TIMER_FINISHED_ALERT
        else -> CollapsedPillMode.COMPACT_STATUS
    }

    val hasSideWidgets = media.isPlaying || timer.isActive || bluetooth.isConnected

    val targetWidth = when {
        isExpanded -> appearance.expandedWidthDp.dp
        pillMode == CollapsedPillMode.NOTIFICATION_POPUP -> (appearance.expandedWidthDp - 16).dp
        pillMode == CollapsedPillMode.BLUETOOTH_POPUP -> (appearance.collapsedWidthDp + 116).dp
        pillMode == CollapsedPillMode.CHARGING_POPUP -> (appearance.collapsedWidthDp + 96).dp
        pillMode == CollapsedPillMode.TIMER_FINISHED_ALERT -> (appearance.collapsedWidthDp + 108).dp
        hasSideWidgets -> (appearance.collapsedWidthDp + 76).dp
        else -> appearance.collapsedWidthDp.dp
    }

    val targetHeight = when {
        isExpanded -> appearance.expandedHeightDp.dp
        pillMode == CollapsedPillMode.NOTIFICATION_POPUP -> 68.dp
        pillMode == CollapsedPillMode.BLUETOOTH_POPUP -> (appearance.collapsedHeightDp + 10).dp
        pillMode == CollapsedPillMode.CHARGING_POPUP -> (appearance.collapsedHeightDp + 8).dp
        pillMode == CollapsedPillMode.TIMER_FINISHED_ALERT -> (appearance.collapsedHeightDp + 8).dp
        else -> appearance.collapsedHeightDp.dp
    }

    val damping = when (appearance.springBounceLevel) {
        0 -> Spring.DampingRatioNoBouncy
        2 -> 0.48f
        else -> Spring.DampingRatioLowBouncy
    }

    val animatedWidth by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = spring(
            dampingRatio = damping,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "island_width"
    )

    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = spring(
            dampingRatio = damping,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "island_height"
    )

    val borderBrush = when {
        pillMode == CollapsedPillMode.TIMER_FINISHED_ALERT -> Brush.horizontalGradient(
            listOf(Color(0xFFFF5252), Color(0xFFFFB74D))
        )
        pillMode == CollapsedPillMode.CHARGING_POPUP -> Brush.horizontalGradient(
            listOf(Color(0xFF00E676), Color(0xFF64B5F6))
        )
        pillMode == CollapsedPillMode.BLUETOOTH_POPUP -> Brush.horizontalGradient(
            listOf(Color(0xFF64B5F6), Color(0xFFBB86FC))
        )
        pillMode == CollapsedPillMode.NOTIFICATION_POPUP -> Brush.horizontalGradient(
            listOf(baseAccent, Color(0xFFFFB74D))
        )
        isExpanded -> Brush.horizontalGradient(
            listOf(
                baseAccent.copy(alpha = appearance.glowAlpha),
                Color(0xFF323642),
                baseAccent.copy(alpha = appearance.glowAlpha)
            )
        )
        else -> Brush.horizontalGradient(
            listOf(
                Color(0xFF282B34),
                baseAccent.copy(alpha = (appearance.glowAlpha * 0.55f).coerceIn(0.15f, 0.9f))
            )
        )
    }

    val shape = RoundedCornerShape(appearance.cornerRadiusDp.dp)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .width(animatedWidth)
            .height(animatedHeight)
            .onSizeChanged { onOverlaySizeChanged() }
            .clip(shape)
            .background(Color(0xFF050507))
            .border(appearance.borderWidthDp.dp, borderBrush, shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (modules.enableHapticFeedback) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    if (pillMode == CollapsedPillMode.NOTIFICATION_POPUP && !isExpanded) {
                        val pending = notification.contentIntent
                        if (pending != null && sendPendingIntentSafely(context, pending)) {
                            IslandStateRepository.dismissCurrentNotificationPopup()
                            return@combinedClickable
                        }
                    }
                    IslandStateRepository.toggleExpanded()
                },
                onLongClick = {
                    if (modules.enableHapticFeedback) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    val openApp = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(openApp) }
                }
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = Pair(isExpanded, pillMode),
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith
                    fadeOut(animationSpec = tween(140))
            },
            label = "island_state_transition"
        ) { (expanded, mode) ->
            if (expanded) {
                ExpandedIslandDashboard(
                    context = context,
                    media = media,
                    battery = battery,
                    timer = timer,
                    bluetooth = bluetooth,
                    notification = notification,
                    accentColor = baseAccent
                )
            } else {
                CollapsedIslandBar(
                    mode = mode,
                    media = media,
                    battery = battery,
                    timer = timer,
                    bluetooth = bluetooth,
                    notification = notification,
                    cameraDeadZoneDp = appearance.cameraDeadZoneDp,
                    accentColor = baseAccent
                )
            }
        }
    }
}

@Composable
private fun CollapsedIslandBar(
    mode: CollapsedPillMode,
    media: MediaInfo,
    battery: BatteryInfo,
    timer: TimerInfo,
    bluetooth: BluetoothHeadsetInfo,
    notification: IslandNotificationInfo,
    cameraDeadZoneDp: Int,
    accentColor: Color
) {
    when (mode) {
        CollapsedPillMode.NOTIFICATION_POPUP -> {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Powiadomienie",
                            tint = accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = notification.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "• ${notification.appName}",
                                color = accentColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        if (notification.text.isNotBlank()) {
                            Text(
                                text = notification.text,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { IslandStateRepository.dismissCurrentNotificationPopup() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Zamknij",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        CollapsedPillMode.BLUETOOTH_POPUP -> {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = "Słuchawki Bluetooth",
                        tint = if (bluetooth.isConnected) Color(0xFF64B5F6) else Color(0xFFFF8A65),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = bluetooth.deviceName,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val statusLabel = when {
                    !bluetooth.isConnected -> "Rozłączono"
                    bluetooth.batteryLevel in 0..100 -> "${bluetooth.batteryLevel}%"
                    else -> "Połączono"
                }
                Text(
                    text = statusLabel,
                    color = if (bluetooth.isConnected) Color(0xFF00E676) else Color(0xFFFF8A65),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        CollapsedPillMode.CHARGING_POPUP -> {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.BatteryChargingFull,
                        contentDescription = "Ładowanie",
                        tint = Color(0xFF00E676),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = battery.powerSource,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Text(
                    text = "${battery.level}%",
                    color = Color(0xFF00E676),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        CollapsedPillMode.TIMER_FINISHED_ALERT -> {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Koniec czasu",
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Koniec odliczania!",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "00:00",
                    color = Color(0xFFFF5252),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        CollapsedPillMode.COMPACT_STATUS -> {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Lewa strona obok obiektywu Pixel 9a: Okładka / Equalizer Spotify lub dioda statusu
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (media.isPlaying) {
                        if (media.albumArt != null) {
                            Image(
                                bitmap = media.albumArt.asImageBitmap(),
                                contentDescription = "Okładka",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        AudioEqualizerBars(color = accentColor)
                    } else if (bluetooth.isConnected) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = "Bluetooth",
                            tint = accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.85f))
                        )
                    }
                }

                // Strefa martwa dla fizycznego wycięcia przedniego aparatu Google Pixel 9a
                Spacer(modifier = Modifier.width(cameraDeadZoneDp.dp))

                // Prawa strona: Timer, poziom baterii słuchawek lub bateria telefonu
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (timer.isActive) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Timer",
                            tint = Color(0xFFFFB74D),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = timer.formattedTime(),
                            color = Color(0xFFFFB74D),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = "${battery.level}%",
                            color = if (battery.isCharging) {
                                Color(0xFF00E676)
                            } else {
                                Color.White.copy(alpha = 0.88f)
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedIslandDashboard(
    context: Context,
    media: MediaInfo,
    battery: BatteryInfo,
    timer: TimerInfo,
    bluetooth: BluetoothHeadsetInfo,
    notification: IslandNotificationInfo,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 16.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Wiersz 1: Status baterii, słuchawek Bluetooth oraz szybki widżet Timera
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (battery.isCharging) {
                            Icons.Default.BatteryChargingFull
                        } else {
                            Icons.Default.BatteryFull
                        },
                        contentDescription = "Bateria",
                        tint = if (battery.isCharging) Color(0xFF00E676) else accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${battery.level}%",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (bluetooth.isConnected) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A2230))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = "Słuchawki",
                            tint = Color(0xFF64B5F6),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        val btLabel = if (bluetooth.batteryLevel in 0..100) {
                            "${bluetooth.deviceName.take(12)} • ${bluetooth.batteryLevel}%"
                        } else {
                            bluetooth.deviceName.take(14)
                        }
                        Text(
                            text = btLabel,
                            color = Color(0xFF90CAF9),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            if (timer.isActive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (timer.isFinishedAlert) Color(0xFF3B1515) else Color(0xFF262116)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Timer",
                        tint = if (timer.isFinishedAlert) Color(0xFFFF5252) else Color(0xFFFFB74D),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = timer.formattedTime(),
                        color = if (timer.isFinishedAlert) Color(0xFFFF5252) else Color(0xFFFFB74D),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "+1 min",
                        tint = Color.White,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable { IslandStateRepository.addOneMinuteToTimer() }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (timer.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Wstrzymaj/Wznów",
                        tint = Color.White,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { IslandStateRepository.toggleTimerPause() }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Resetuj",
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier
                            .size(15.dp)
                            .clickable { IslandStateRepository.stopAndResetTimer() }
                    )
                }
            }
        }

        // Wiersz 2: Odtwarzacz Spotify / MediaSession z okładką albumu
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        val targetPkg = media.packageName.ifBlank {
                            MediaNotificationListener.SPOTIFY_PACKAGE
                        }
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPkg)
                        if (launchIntent != null) {
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(launchIntent) }
                            IslandStateRepository.setExpanded(false)
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (media.albumArt != null) {
                        Image(
                            bitmap = media.albumArt.asImageBitmap(),
                            contentDescription = "Okładka albumu",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Muzyka",
                            tint = accentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (media.isSpotify) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF1DB954).copy(alpha = 0.22f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "SPOTIFY",
                                    color = Color(0xFF1DB954),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = media.title.ifBlank { "Brak aktywnej muzyki" },
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = media.artist.ifBlank { "Dotknij, aby otworzyć Spotify" },
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { IslandStateRepository.onPreviousCommand?.invoke() },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Poprzedni utwór",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = { IslandStateRepository.onPlayPauseCommand?.invoke() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.25f))
                ) {
                    Icon(
                        imageVector = if (media.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Odtwórz / Wstrzymaj",
                        tint = accentColor
                    )
                }
                IconButton(
                    onClick = { IslandStateRepository.onNextCommand?.invoke() },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Następny utwór",
                        tint = Color.White
                    )
                }
            }
        }

        // Wiersz 3: Ostatnie powiadomienie (jeśli istnieje) oraz wielofunkcyjny pasek postępu
        if (notification.title.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF14161D))
                    .clickable {
                        val pending = notification.contentIntent
                        if (pending != null && sendPendingIntentSafely(context, pending)) {
                            IslandStateRepository.dismissCurrentNotificationPopup()
                            IslandStateRepository.setExpanded(false)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${notification.title}: ${notification.text}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = notification.appName,
                    color = accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        val activeProgress = when {
            timer.isActive -> timer.progressFraction
            media.durationMs > 0L -> media.progressFraction
            else -> battery.level / 100f
        }

        LinearProgressIndicator(
            progress = { activeProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = when {
                timer.isFinishedAlert -> Color(0xFFFF5252)
                timer.isActive -> Color(0xFFFFB74D)
                else -> accentColor
            },
            trackColor = Color.White.copy(alpha = 0.14f)
        )
    }
}

@Composable
private fun AudioEqualizerBars(color: Color) {
    val transition = rememberInfiniteTransition(label = "spotify_eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(340, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(270, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(410, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_3"
    )
    val bar4 by transition.animateFloat(
        initialValue = 0.75f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(310, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_4"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(bar1, bar2, bar3, bar4).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((14 * fraction).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

private fun sendPendingIntentSafely(context: Context, pendingIntent: PendingIntent): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
                .toBundle()
            pendingIntent.send(context, 0, null, null, null, null, options)
        } else {
            pendingIntent.send()
        }
        true
    } catch (_: Exception) {
        false
    }
}
