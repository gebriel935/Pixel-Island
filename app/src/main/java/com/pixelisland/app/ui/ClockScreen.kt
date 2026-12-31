package com.pixelisland.app.ui

import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.island.rememberNow
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.logic.formatStopwatch
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import kotlin.math.roundToInt

@Composable
fun ClockScreen(timer: TimerInfo, stopwatch: StopwatchInfo) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenTitle("Czas")
        SectionTitle("Minutnik")
        TimerCard(timer)
        SectionTitle("Stoper")
        StopwatchCard(stopwatch)
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun BigTime(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.displaySmall.copy(
            fontSize = 60.sp,
            lineHeight = 68.sp,
            fontWeight = FontWeight.Normal,
            fontFeatureSettings = "tnum",
        ),
    )
}

@Composable
private fun TimerCard(timer: TimerInfo) {
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableFloatStateOf(5f) }
    // Alarm dzwoni jako powiadomienie, więc o zgodę pytamy dopiero przy pierwszym minutniku.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    GroupRow(isFirst = true, isLast = true) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (timer.phase) {
                TimerPhase.IDLE -> {
                    BigTime(formatCountdown(minutes.roundToInt() * 60_000L))
                    Slider(
                        value = minutes,
                        onValueChange = { minutes = it.roundToInt().toFloat() },
                        valueRange = 1f..90f,
                        modifier = Modifier.semantics { contentDescription = "Minuty" },
                    )
                    Button(
                        onClick = {
                            IslandRepository.startTimer(minutes.roundToInt() * 60_000L)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !NotificationManagerCompat.from(context).areNotificationsEnabled()
                            ) {
                                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp),
                    ) { Text("Uruchom minutnik") }
                }

                TimerPhase.RUNNING, TimerPhase.PAUSED -> {
                    val running = timer.phase == TimerPhase.RUNNING
                    val now by rememberNow(running, 250L, SystemClock::elapsedRealtime)
                    BigTime(formatCountdown(timer.remainingAt(now)))
                    ButtonsRow {
                        FilledTonalButton(IslandRepository::stopTimer, Modifier.weight(1f)) { Text("Anuluj") }
                        FilledTonalButton({ IslandRepository.addToTimer(60_000L) }, Modifier.weight(1f)) { Text("+1 min") }
                        Button(IslandRepository::toggleTimer, Modifier.weight(1f)) { Text(if (running) "Pauza" else "Wznów") }
                    }
                }

                TimerPhase.FINISHED -> {
                    BigTime("0:00")
                    Button(
                        onClick = IslandRepository::stopTimer,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp),
                    ) { Text("Wyłącz alarm") }
                }
            }
        }
    }
}

@Composable
private fun ButtonsRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun StopwatchCard(stopwatch: StopwatchInfo) {
    GroupRow(isFirst = true, isLast = true) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val now by rememberNow(stopwatch.isRunning, 33L, SystemClock::elapsedRealtime)
            BigTime(formatStopwatch(stopwatch.elapsedAt(now)))
            ButtonsRow {
                if (stopwatch.isRunning) {
                    FilledTonalButton(IslandRepository::recordLap, Modifier.weight(1f)) { Text("Międzyczas") }
                } else {
                    FilledTonalButton(
                        IslandRepository::resetStopwatch,
                        Modifier.weight(1f),
                        enabled = stopwatch.isActive,
                    ) { Text("Wyzeruj") }
                }
                Button(IslandRepository::toggleStopwatch, Modifier.weight(1f)) {
                    Text(if (stopwatch.isRunning) "Pauza" else if (stopwatch.isActive) "Wznów" else "Start")
                }
            }
            stopwatch.laps.forEachIndexed { index, lap ->
                // Pokazujemy czas samego okrążenia i czas łączny.
                val previous = stopwatch.laps.getOrElse(index + 1) { 0L }
                Row(
                    Modifier.fillMaxWidth().padding(top = if (index == 0) 16.dp else 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val numbers = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum")
                    Text("${stopwatch.laps.size - index}", style = numbers, modifier = Modifier.weight(0.4f))
                    Text(formatStopwatch(lap - previous), style = numbers, modifier = Modifier.weight(1f))
                    Text(formatStopwatch(lap), style = numbers, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
