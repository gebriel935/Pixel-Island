package com.pixelisland.app.data

import android.content.Context
import android.os.SystemClock
import com.pixelisland.app.model.BatteryInfo
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.HeadphonesInfo
import com.pixelisland.app.model.IslandAppearance
import com.pixelisland.app.model.IslandOptions
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.PowerSource
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.system.TimerAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Skąd rysowana jest wyspa. */
enum class OverlayLayer { ACCESSIBILITY, APPLICATION }

/** Sterowanie odtwarzaczem; podpina je usługa nasłuchująca powiadomień. */
interface MediaControls {
    fun playPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
}

/**
 * Jedyne źródło stanu wyspy. Zapisują tu usługi systemowe i ekran ustawień,
 * a rysują z tego wyspa i podgląd w aplikacji. Wszystko działa na głównym wątku.
 */
object IslandRepository {

    private const val HISTORY_LIMIT = 50
    private const val SAMPLE_DURATION_MS = 9_000L
    private const val MISSED_TIMER_WINDOW_MS = 10 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferences: IslandPreferences
    private lateinit var alarm: TimerAlarm

    private var popupJob: Job? = null
    private var timerJob: Job? = null
    private var sampleJob: Job? = null

    private val _state = MutableStateFlow(IslandState())
    val state: StateFlow<IslandState> = _state.asStateFlow()

    private val _history = MutableStateFlow<List<NotificationInfo>>(emptyList())
    val history: StateFlow<List<NotificationInfo>> = _history.asStateFlow()

    private val _mutedPackages = MutableStateFlow<Set<String>>(emptySet())
    val mutedPackages: StateFlow<Set<String>> = _mutedPackages.asStateFlow()

    private val _knownPackages = MutableStateFlow<Set<String>>(emptySet())
    val knownPackages: StateFlow<Set<String>> = _knownPackages.asStateFlow()

    private val _activeLayer = MutableStateFlow<OverlayLayer?>(null)

    /** Warstwa, w której wyspa teraz działa, albo `null`, gdy żadna usługa nie jest uruchomiona. */
    val activeLayer: StateFlow<OverlayLayer?> = _activeLayer.asStateFlow()

    var mediaControls: MediaControls? = null

    fun initialize(context: Context) {
        if (::preferences.isInitialized) return
        preferences = IslandPreferences(context)
        alarm = TimerAlarm(context.applicationContext)
        _state.value = IslandState(
            appearance = preferences.loadAppearance(),
            options = preferences.loadOptions(),
        )
        _history.value = preferences.loadHistory()
        _mutedPackages.value = preferences.loadSet(IslandPreferences.KEY_MUTED)
        _knownPackages.value = preferences.loadSet(IslandPreferences.KEY_KNOWN_APPS)
        restoreTimer()
    }

    // --- Wyspa ---

    fun setActiveLayer(layer: OverlayLayer?) {
        _activeLayer.value = layer
        if (layer == null) collapse()
    }

    fun expand() = _state.update { it.copy(expanded = true, popup = null) }

    fun collapse() = _state.update { it.copy(expanded = false) }

    fun toggleExpanded() = if (_state.value.expanded) collapse() else expand()

    fun setLocked(locked: Boolean) = _state.update { it.copy(locked = locked) }

    fun dismissPopup() {
        popupJob?.cancel()
        _state.update { it.copy(popup = null) }
    }

    private fun showPopup(popup: IslandPopup, durationMs: Long) {
        popupJob?.cancel()
        _state.update { it.copy(popup = popup) }
        popupJob = scope.launch {
            delay(durationMs)
            _state.update { it.copy(popup = null) }
        }
    }

    // --- Muzyka ---

    fun setMedia(info: MediaInfo) {
        _state.update { it.copy(media = if (it.options.media) info else MediaInfo()) }
    }

    fun seekTo(positionMs: Long) {
        _state.update {
            it.copy(
                media = it.media.copy(
                    positionMs = positionMs,
                    positionTakenAt = SystemClock.elapsedRealtime(),
                ),
            )
        }
        mediaControls?.seekTo(positionMs)
    }

    // --- Zasilanie i słuchawki ---

    /** @param announce czy podłączenie ładowarki ma wyskoczyć (nie przy pierwszym odczycie) */
    fun setBattery(level: Int, charging: Boolean, source: PowerSource, announce: Boolean) {
        val startedCharging = charging && !_state.value.battery.isCharging
        _state.update { it.copy(battery = BatteryInfo(level, charging, source)) }
        if (announce && startedCharging && _state.value.options.charging) {
            showPopup(IslandPopup.CHARGING, 3_500L)
        }
    }

    fun setHeadphones(info: HeadphonesInfo, announce: Boolean) {
        val before = _state.value.headphones
        _state.update { it.copy(headphones = info) }
        val changed = before.isConnected != info.isConnected || before.name != info.name
        if (announce && changed && _state.value.options.headphones) {
            showPopup(IslandPopup.HEADPHONES, 3_500L)
        }
    }

    fun setHeadphonesBattery(level: Int) {
        if (level !in 0..100) return
        _state.update { it.copy(headphones = it.headphones.copy(batteryLevel = level)) }
    }

    // --- Powiadomienia ---

    fun postNotification(info: NotificationInfo, show: Boolean) {
        val options = _state.value.options
        if (!options.notifications) return
        if (!info.isSample) {
            rememberApp(info.packageName)
            if (options.keepHistory) {
                // Bez obrazków i odnośników do starych rozmów: historia ma być lekka.
                _history.update { items ->
                    (listOf(info) + items.filterNot { it.key == info.key }).take(HISTORY_LIMIT)
                }
                preferences.saveHistory(_history.value)
            }
        }
        if (!show) return
        _state.update { it.copy(notification = info) }
        when {
            _state.value.expanded -> Unit
            options.expandOnNotification -> expand()
            else -> showPopup(IslandPopup.NOTIFICATION, 5_000L)
        }
    }

    fun onNotificationRemoved(key: String) {
        _state.update {
            it.copy(
                notification = it.notification?.takeUnless { shown -> shown.key == key },
                call = if (it.call.key == key) CallInfo() else it.call,
                navigation = if (it.navigation.key == key) NavigationInfo() else it.navigation,
            )
        }
        if (_state.value.popup == IslandPopup.NOTIFICATION && _state.value.notification == null) dismissPopup()
    }

    fun clearNotification() {
        _state.update { it.copy(notification = null) }
        if (_state.value.popup == IslandPopup.NOTIFICATION) dismissPopup()
    }

    fun clearHistory() {
        _history.value = emptyList()
        preferences.saveHistory(emptyList())
    }

    fun setMuted(packageName: String, muted: Boolean) {
        _mutedPackages.update { if (muted) it + packageName else it - packageName }
        preferences.saveSet(IslandPreferences.KEY_MUTED, _mutedPackages.value)
        if (muted && _state.value.notification?.packageName == packageName) clearNotification()
    }

    private fun rememberApp(packageName: String) {
        if (packageName.isBlank() || packageName in _knownPackages.value) return
        _knownPackages.update { it + packageName }
        preferences.saveSet(IslandPreferences.KEY_KNOWN_APPS, _knownPackages.value)
    }

    // --- Rozmowy i nawigacja ---

    fun setCall(info: CallInfo) {
        if (!_state.value.options.calls) return
        _state.update { current ->
            // Aktualizacje tej samej rozmowy nie mogą zerować licznika.
            val sameCall = current.call.key == info.key && current.call.isOngoing && info.isOngoing
            val startedAt = when {
                info.startedAt > 0L -> info.startedAt
                sameCall -> current.call.startedAt
                info.isOngoing -> System.currentTimeMillis()
                else -> 0L
            }
            current.copy(call = info.copy(startedAt = startedAt))
        }
    }

    fun clearCall() = _state.update { it.copy(call = CallInfo()) }

    fun setNavigation(info: NavigationInfo) {
        if (!_state.value.options.navigation) return
        val isNewStep = _state.value.navigation.instruction != info.instruction
        _state.update { it.copy(navigation = info) }
        if (isNewStep && !_state.value.expanded) showPopup(IslandPopup.NAVIGATION, 4_500L)
    }

    fun clearNavigation() = _state.update { it.copy(navigation = NavigationInfo()) }

    // --- Minutnik ---

    fun startTimer(durationMs: Long) {
        if (durationMs <= 0L) return
        alarm.silence()
        runTimer(totalMs = durationMs, remainingMs = durationMs)
    }

    fun addToTimer(extraMs: Long) {
        val timer = _state.value.timer
        val now = SystemClock.elapsedRealtime()
        when (timer.phase) {
            TimerPhase.IDLE, TimerPhase.FINISHED -> startTimer(extraMs)
            TimerPhase.RUNNING -> runTimer(timer.totalMs + extraMs, timer.remainingAt(now) + extraMs)
            TimerPhase.PAUSED -> _state.update {
                it.copy(
                    timer = timer.copy(
                        totalMs = timer.totalMs + extraMs,
                        pausedRemainingMs = timer.pausedRemainingMs + extraMs,
                    ),
                )
            }
        }
    }

    fun toggleTimer() {
        val timer = _state.value.timer
        when (timer.phase) {
            TimerPhase.RUNNING -> {
                val remaining = timer.remainingAt(SystemClock.elapsedRealtime())
                stopTicking()
                _state.update {
                    it.copy(timer = timer.copy(phase = TimerPhase.PAUSED, pausedRemainingMs = remaining))
                }
            }
            TimerPhase.PAUSED -> runTimer(timer.totalMs, timer.pausedRemainingMs)
            TimerPhase.IDLE, TimerPhase.FINISHED -> Unit
        }
    }

    /** Zeruje minutnik, a jeśli dzwoni, wycisza alarm. */
    fun stopTimer() {
        stopTicking()
        alarm.silence()
        _state.update { it.copy(timer = TimerInfo()) }
    }

    private fun runTimer(totalMs: Long, remainingMs: Long) {
        stopTicking()
        val deadline = SystemClock.elapsedRealtime() + remainingMs
        _state.update {
            it.copy(timer = TimerInfo(TimerPhase.RUNNING, totalMs = totalMs, deadlineElapsed = deadline))
        }
        preferences.saveTimer(System.currentTimeMillis() + remainingMs, totalMs)
        // Alarm systemowy budzi telefon przy zgaszonym ekranie; korutyna jest dokładniejsza, gdy ekran świeci.
        alarm.schedule(deadline, ::finishTimer)
        timerJob = scope.launch {
            delay(remainingMs)
            finishTimer()
        }
    }

    private fun finishTimer() {
        if (_state.value.timer.phase != TimerPhase.RUNNING) return
        stopTicking()
        _state.update { it.copy(timer = it.timer.copy(phase = TimerPhase.FINISHED), expanded = false) }
        alarm.ring()
    }

    private fun stopTicking() {
        timerJob?.cancel()
        alarm.cancelSchedule()
        preferences.clearTimer()
    }

    private fun restoreTimer() {
        val (endsAt, totalMs) = preferences.loadTimer() ?: return
        val remaining = endsAt - System.currentTimeMillis()
        when {
            remaining > 0L -> runTimer(totalMs, remaining.coerceAtMost(totalMs))
            remaining > -MISSED_TIMER_WINDOW_MS -> {
                _state.update { it.copy(timer = TimerInfo(TimerPhase.RUNNING, totalMs)) }
                finishTimer()
            }
            else -> preferences.clearTimer()
        }
    }

    // --- Stoper ---

    fun toggleStopwatch() {
        val now = SystemClock.elapsedRealtime()
        _state.update {
            val watch = it.stopwatch
            it.copy(
                stopwatch = if (watch.isRunning) {
                    watch.copy(isRunning = false, accumulatedMs = watch.elapsedAt(now))
                } else {
                    watch.copy(isRunning = true, startedElapsed = now)
                },
            )
        }
    }

    fun recordLap() {
        val now = SystemClock.elapsedRealtime()
        _state.update {
            if (!it.stopwatch.isRunning) return@update it
            it.copy(stopwatch = it.stopwatch.copy(laps = listOf(it.stopwatch.elapsedAt(now)) + it.stopwatch.laps))
        }
    }

    fun resetStopwatch() = _state.update { it.copy(stopwatch = StopwatchInfo()) }

    // --- Ustawienia ---

    fun updateAppearance(change: (IslandAppearance) -> IslandAppearance) {
        _state.update { it.copy(appearance = change(it.appearance)) }
        preferences.saveAppearance(_state.value.appearance)
    }

    fun updateOptions(change: (IslandOptions) -> IslandOptions) {
        _state.update { current ->
            val options = change(current.options)
            current.copy(
                options = options,
                // Wyłączony moduł znika z wyspy od razu.
                media = if (options.media) current.media else MediaInfo(),
                call = if (options.calls) current.call else CallInfo(),
                navigation = if (options.navigation) current.navigation else NavigationInfo(),
                notification = if (options.notifications) current.notification else null,
            )
        }
        val options = _state.value.options
        preferences.saveOptions(options)
        if (!options.keepHistory && _history.value.isNotEmpty()) clearHistory()
    }

    // --- Podgląd na wyspie (przykładowe dane, które same znikają) ---

    fun showSample(sample: IslandState) {
        sampleJob?.cancel()
        clearSamples()
        _state.update {
            it.copy(
                expanded = false,
                media = if (sample.media.isActive) sample.media else it.media,
                call = if (sample.call.isActive) sample.call else it.call,
                navigation = if (sample.navigation.isActive) sample.navigation else it.navigation,
                notification = sample.notification ?: it.notification,
            )
        }
        sample.popup?.let { showPopup(it, 5_000L) }
        sampleJob = scope.launch {
            delay(SAMPLE_DURATION_MS)
            clearSamples()
        }
    }

    fun showPopupSample(popup: IslandPopup) {
        collapse()
        showPopup(popup, 4_000L)
    }

    private fun clearSamples() {
        _state.update {
            it.copy(
                media = if (it.media.isSample) MediaInfo() else it.media,
                call = if (it.call.isSample) CallInfo() else it.call,
                navigation = if (it.navigation.isSample) NavigationInfo() else it.navigation,
                notification = it.notification?.takeUnless { shown -> shown.isSample },
            )
        }
    }

    /** Odebranie w podglądzie tylko zmienia wygląd: nie ma prawdziwej rozmowy. */
    fun answerSample() {
        _state.update {
            if (!it.call.isSample) return@update it
            it.copy(call = it.call.copy(status = CallStatus.ONGOING, startedAt = System.currentTimeMillis()))
        }
    }
}
