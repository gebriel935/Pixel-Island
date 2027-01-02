package com.pixelisland.app.data

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.pixelisland.app.model.BatteryInfo
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.HeadphonesInfo
import com.pixelisland.app.model.IslandAppearance
import com.pixelisland.app.model.IslandOptions
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.PowerSource
import com.pixelisland.app.model.RingerMode
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.model.TorchInfo
import com.pixelisland.app.model.currentPanel
import com.pixelisland.app.model.panels
import com.pixelisland.app.system.TimerAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    fun custom(actionId: String)
}

/** Latarka; podpina ją monitor zdarzeń, gdy telefon ma lampę. */
interface TorchControls {
    fun setOn(on: Boolean)
    fun setLevel(level: Int)
}

/**
 * Jedyne źródło stanu wyspy. Zapisują tu usługi systemowe i ekran ustawień,
 * a rysują z tego wyspa i podgląd w aplikacji. Wszystko działa na głównym wątku.
 */
object IslandRepository {

    const val MAX_FAVORITES = 5
    private const val HISTORY_LIMIT = 50
    private val LOW_BATTERY_LEVELS = listOf(20, 10, 5)
    private const val SAMPLE_DURATION_MS = 9_000L
    private const val NOTIFICATION_LIFETIME_MS = 3 * 60_000L
    private const val MISSED_TIMER_WINDOW_MS = 10 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferences: IslandPreferences
    private lateinit var alarm: TimerAlarm

    private var popupJob: Job? = null
    private var notificationJob: Job? = null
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

    private val _favorites = MutableStateFlow<List<String>>(emptyList())

    /** Aplikacje w szybkim panelu, w kolejności wybranej przez użytkownika. */
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    var mediaControls: MediaControls? = null
    var torchControls: TorchControls? = null

    /** Wszystkie trwające aktywności; w stanie jest tylko najważniejsza z nich. */
    private val liveByKey = LinkedHashMap<String, LiveInfo>()

    fun initialize(context: Context) {
        if (::preferences.isInitialized) return
        load(context)
    }

    /** Wczytuje zapisany stan od zera, tak jak po starcie procesu. Osobno tylko po to, żeby testy mogły go powtórzyć. */
    @VisibleForTesting
    internal fun load(context: Context) {
        listOf(popupJob, notificationJob, timerJob, sampleJob).forEach { it?.cancel() }
        liveByKey.clear()
        preferences = IslandPreferences(context)
        alarm = TimerAlarm(context.applicationContext)
        _state.value = IslandState(
            appearance = preferences.loadAppearance(),
            options = preferences.loadOptions(),
        )
        _history.value = preferences.loadHistory()
        _mutedPackages.value = preferences.loadSet(IslandPreferences.KEY_MUTED)
        _knownPackages.value = preferences.loadSet(IslandPreferences.KEY_KNOWN_APPS)
        _favorites.value = preferences.loadFavorites()
        restoreTimer()
    }

    // --- Wyspa ---

    fun setActiveLayer(layer: OverlayLayer?) {
        _activeLayer.value = layer
        if (layer == null) collapse()
    }

    fun expand(panel: IslandPanel? = null) =
        _state.update { it.copy(expanded = true, panel = panel, popup = null, replying = false) }

    fun collapse() = _state.update { it.copy(expanded = false, panel = null, replying = false) }

    /** Przechodzi do sąsiedniego panelu; na końcach listy nic się nie dzieje. */
    fun movePanel(step: Int) = _state.update {
        val panels = it.panels()
        val target = panels.getOrNull(panels.indexOf(it.currentPanel()) + step) ?: return@update it
        it.copy(panel = target, replying = false)
    }

    fun startReply() = _state.update {
        if (it.notification?.canReply != true) return@update it
        it.copy(expanded = true, panel = IslandPanel.NOTIFICATION, popup = null, replying = true)
    }

    fun cancelReply() = _state.update { it.copy(replying = false) }

    fun finishReply(sent: Boolean) {
        if (!sent) return cancelReply()
        collapse()
        _state.update { it.copy(notification = null) }
        showPopup(IslandPopup.REPLY_SENT, 1_800L)
    }

    fun toggleExpanded() = if (_state.value.expanded) collapse() else expand()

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
        val before = _state.value.battery.level
        val startedCharging = charging && !_state.value.battery.isCharging
        _state.update { it.copy(battery = BatteryInfo(level, charging, source)) }
        if (!announce || !_state.value.options.charging) return
        if (startedCharging) showPopup(IslandPopup.CHARGING, 3_500L)
        val crossedLow = LOW_BATTERY_LEVELS.any { before > it && level <= it }
        if (!charging && crossedLow) showPopup(IslandPopup.LOW_BATTERY, 4_000L)
    }

    // --- Latarka, dźwięk, odblokowanie ---

    fun setTorch(info: TorchInfo) = _state.update { it.copy(torch = info) }

    fun setRinger(mode: RingerMode, announce: Boolean) {
        val changed = _state.value.sound.ringer != mode
        _state.update { it.copy(sound = it.sound.copy(ringer = mode)) }
        if (announce && changed && _state.value.options.soundModes) showPopup(IslandPopup.SOUND_MODE, 2_200L)
    }

    fun setDoNotDisturb(on: Boolean, announce: Boolean) {
        val changed = _state.value.sound.doNotDisturb != on
        _state.update { it.copy(sound = it.sound.copy(doNotDisturb = on)) }
        if (announce && changed && _state.value.options.soundModes) showPopup(IslandPopup.FOCUS, 2_200L)
    }

    fun setVolume(volume: Float, announce: Boolean) {
        _state.update { it.copy(sound = it.sound.copy(volume = volume.coerceIn(0f, 1f))) }
        if (announce && !_state.value.expanded && _state.value.options.volume) showPopup(IslandPopup.VOLUME, 1_900L)
    }

    /**
     * Kłódka otwiera się tylko po prawdziwym odblokowaniu i nie zasłania ważniejszego komunikatu.
     * @return czy coś się zmieniło
     */
    fun setLock(locked: Boolean, secured: Boolean): Boolean {
        val before = _state.value
        if (before.locked == locked && before.secured == secured) return false
        _state.update { it.copy(locked = locked, secured = secured) }
        if (before.locked && !locked && before.popup == null && before.options.unlock) {
            showPopup(IslandPopup.UNLOCKED, 1_700L)
        }
        return true
    }

    // --- Aktywności na żywo ---

    fun setLive(info: LiveInfo) {
        val options = _state.value.options
        val wanted = if (info.isPromoted || info.progress == null) options.liveActivities else options.downloads
        if (!wanted) return removeLive(info.key)
        // Aktualizacja nie zmienia kolejności: liczy się, kiedy aktywność się zaczęła.
        liveByKey[info.key] = info.copy(postedAt = liveByKey[info.key]?.postedAt ?: info.postedAt)
        publishLive()
    }

    fun removeLive(key: String) {
        if (liveByKey.remove(key) != null) publishLive()
    }

    private fun publishLive() {
        val best = liveByKey.values.maxWithOrNull(compareBy({ it.isPromoted }, { it.postedAt }))
        _state.update { it.copy(live = best) }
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
        // W trakcie pisania nie podmieniamy rozmowy, bo odpowiedź trafiłaby do kogoś innego.
        if (_state.value.replying && _state.value.notification?.key != info.key) return
        _state.update { it.copy(notification = info) }
        expireNotification(info)
        when {
            _state.value.expanded -> Unit
            options.expandOnNotification -> expand(IslandPanel.NOTIFICATION)
            else -> showPopup(IslandPopup.NOTIFICATION, 6_000L)
        }
    }

    /** Po kilku minutach wiadomość zostaje już tylko w historii i nie zasłania szybkiego panelu. */
    private fun expireNotification(info: NotificationInfo) {
        notificationJob?.cancel()
        notificationJob = scope.launch {
            delay(NOTIFICATION_LIFETIME_MS)
            state.first { !it.expanded }
            if (_state.value.notification === info) clearNotification()
        }
    }

    fun onNotificationRemoved(key: String) {
        removeLive(key)
        // Nie zabieramy pola odpowiedzi w trakcie pisania, nawet gdy powiadomienie zniknie z listy.
        if (_state.value.replying && _state.value.notification?.key == key) return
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
        // Dzwoniący telefon zamyka otwarty panel, żeby był od razu widoczny. Pisanej odpowiedzi nie przerywa.
        val startsRinging = info.isIncoming && !(_state.value.call.isIncoming && _state.value.call.key == info.key)
        if (startsRinging && !_state.value.replying) collapse()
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
        _state.update { it.copy(timer = it.timer.copy(phase = TimerPhase.FINISHED)) }
        if (!_state.value.replying) collapse()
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

    fun setFavorites(packages: List<String>) {
        _favorites.value = packages.take(MAX_FAVORITES)
        preferences.saveFavorites(_favorites.value)
    }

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
        if (!options.liveActivities) liveByKey.values.removeAll { it.isPromoted || it.progress == null }
        if (!options.downloads) liveByKey.values.removeAll { !it.isPromoted && it.progress != null }
        publishLive()
        if (!options.keepHistory && _history.value.isNotEmpty()) clearHistory()
    }

    // --- Podgląd na wyspie (przykładowe dane, które same znikają) ---

    fun showSample(sample: IslandState) {
        sampleJob?.cancel()
        clearSamples()
        sample.live?.let { liveByKey[it.key] = it }
        publishLive()
        _state.update {
            it.copy(
                expanded = false,
                panel = null,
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
        liveByKey.values.removeAll { it.isSample }
        publishLive()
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
