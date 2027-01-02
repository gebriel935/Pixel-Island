package com.pixelisland.app.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import android.os.SystemClock
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.island.rememberNow
import com.pixelisland.app.island.reminderTimeLabel
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.logic.formatStopwatch
import com.pixelisland.app.logic.nextOccurrence
import com.pixelisland.app.logic.reminderTimes
import com.pixelisland.app.model.ReminderInfo
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.system.CalendarMonitor
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.roundToInt

@Composable
fun ClockScreen(timers: List<TimerInfo>, stopwatch: StopwatchInfo, calendarOn: Boolean) {
    val reminders by IslandRepository.reminders.collectAsState()
    Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp)) {
        ScreenTitle("Czas")
        SectionTitle("Minutniki")
        TimersCard(timers)
        SectionTitle("Przypomnienia")
        RemindersCard(reminders)
        SectionTitle("Kalendarz")
        CalendarCard(calendarOn)
        SectionTitle("Stoper")
        StopwatchCard(stopwatch)
        Spacer(Modifier.height(32.dp))
    }
}

/** Alarmy i przypomnienia przychodzą jako powiadomienia, więc o zgodę pytamy dopiero przy pierwszym z nich. */
@Composable
private fun rememberNotificationRequest(): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationManagerCompat.from(context).areNotificationsEnabled()
        ) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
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
private fun TimersCard(timers: List<TimerInfo>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        timers.forEachIndexed { index, timer ->
            key(timer.id) { GroupRow(isFirst = index == 0, isLast = false) { TimerRow(timer) } }
        }
        GroupRow(isFirst = timers.isEmpty(), isLast = true) { NewTimer(timers.size < IslandRepository.MAX_TIMERS) }
    }
}

@Composable
private fun NewTimer(hasRoom: Boolean) {
    var minutes by rememberSaveable { mutableFloatStateOf(5f) }
    var name by rememberSaveable { mutableStateOf("") }
    val askNotifications = rememberNotificationRequest()
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BigTime(formatCountdown(minutes.roundToInt() * 60_000L))
        Slider(
            value = minutes,
            onValueChange = { minutes = it.roundToInt().toFloat() },
            valueRange = 1f..90f,
            modifier = Modifier.semantics { contentDescription = "Minuty" },
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(IslandRepository.TIMER_LABEL_LIMIT) },
            label = { Text("Nazwa (opcjonalnie)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                if (IslandRepository.startTimer(minutes.roundToInt() * 60_000L, name)) name = ""
                askNotifications()
            },
            enabled = hasRoom,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp),
        ) { Text(if (hasRoom) "Uruchom minutnik" else "Najwyżej ${IslandRepository.MAX_TIMERS} naraz") }
    }
}

@Composable
private fun TimerRow(timer: TimerInfo) {
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (timer.label.isNotEmpty()) Text(timer.label, style = MaterialTheme.typography.titleMedium)
        if (timer.phase == TimerPhase.FINISHED) {
            BigTime("0:00")
            Button(
                onClick = { IslandRepository.stopTimer(timer.id) },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp),
            ) { Text("Wyłącz alarm") }
        } else {
            val running = timer.phase == TimerPhase.RUNNING
            val now by rememberNow(running, 250L, SystemClock::elapsedRealtime)
            BigTime(formatCountdown(timer.remainingAt(now)))
            ButtonsRow {
                FilledTonalButton({ IslandRepository.stopTimer(timer.id) }, Modifier.weight(1f)) { Text("Anuluj") }
                FilledTonalButton({ IslandRepository.addToTimer(60_000L, timer.id) }, Modifier.weight(1f)) { Text("+1 min") }
                Button({ IslandRepository.toggleTimer(timer.id) }, Modifier.weight(1f)) { Text(if (running) "Pauza" else "Wznów") }
            }
        }
    }
}

@Composable
private fun RemindersCard(reminders: List<ReminderInfo>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        reminders.forEachIndexed { index, reminder ->
            key(reminder.id) {
                GroupRow(isFirst = index == 0, isLast = false) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RowText(reminder.text, dateAndTime(reminder.at), Modifier.weight(1f))
                        IconButton({ IslandRepository.removeReminder(reminder.id) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Usuń przypomnienie: ${reminder.text}")
                        }
                    }
                }
            }
        }
        GroupRow(isFirst = reminders.isEmpty(), isLast = true) { NewReminder() }
    }
}

@Composable
private fun dateAndTime(at: Long): String = DateUtils.formatDateTime(
    LocalContext.current, at,
    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewReminder() {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    val askNotifications = rememberNotificationRequest()
    fun save(at: ZonedDateTime) {
        if (IslandRepository.addReminder(text, at.toInstant().toEpochMilli())) text = ""
        askNotifications()
    }

    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(200) },
            label = { Text("O czym przypomnieć?") },
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ready = text.isNotBlank()
            reminderTimes(ZonedDateTime.now()).forEach { (time, _) ->
                FilledTonalButton(
                    onClick = {
                        reminderTimes(ZonedDateTime.now()).firstOrNull { it.first == time }?.let { save(it.second) }
                    },
                    enabled = ready,
                ) { Text(reminderTimeLabel(time)) }
            }
            FilledTonalButton(
                onClick = {
                    val now = ZonedDateTime.now()
                    TimePickerDialog(
                        context,
                        { _, hour, minute -> save(nextOccurrence(LocalTime.of(hour, minute), ZonedDateTime.now())) },
                        now.hour, now.minute, DateFormat.is24HourFormat(context),
                    ).show()
                },
                enabled = ready,
            ) { Text("Wybierz godzinę") }
        }
    }
}

@Composable
private fun CalendarCard(on: Boolean) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(CalendarMonitor.canRead(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = CalendarMonitor.canRead(context)
        onPauseOrDispose {}
    }
    fun turn(enabled: Boolean) = IslandRepository.updateOptions { it.copy(calendar = enabled) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        turn(granted)
    }
    GroupRow(isFirst = true, isLast = true) {
        SwitchRow(
            "Najbliższe wydarzenie",
            // Cofnięta zgoda wyłącza funkcję, więc przełącznik też musi to pokazywać.
            on && allowed,
            { enabled -> if (enabled && !allowed) ask.launch(Manifest.permission.READ_CALENDAR) else turn(enabled) },
            "Odliczanie na 15 minut przed i wiersz w szybkim panelu",
        )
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
