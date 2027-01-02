package com.pixelisland.app.data

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.pixelisland.app.model.CalendarInfo
import com.pixelisland.app.model.CallInfo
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
import com.pixelisland.app.model.ReminderInfo
import com.pixelisland.app.model.RingerMode
import com.pixelisland.app.model.TorchInfo
import com.pixelisland.app.model.moved
import com.pixelisland.app.system.AlarmKind
import com.pixelisland.app.system.ReminderNotifier
import com.pixelisland.app.system.TimerAlarm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Skąd rysowana jest wyspa. */
enum class OverlayLayer { ACCESSIBILITY, APPLICATION }

/**
 * Jedyne źródło stanu wyspy. Zapisują tu usługi systemowe i ekran ustawień,
 * a rysują z tego wyspa i podgląd w aplikacji. Wszystko działa na głównym wątku.
 *
 * To tylko wspólne wejście: każdą funkcją zajmuje się jej własna część (`*Part`), a łączy je [IslandStore].
 */
object IslandRepository {

    const val MAX_FAVORITES = 5
    const val MAX_TIMERS = ClockPart.MAX_TIMERS
    const val TIMER_LABEL_LIMIT = ClockPart.LABEL_LIMIT

    private val store = IslandStore()
    private val media = MediaPart(store)
    private val musicSleep = MusicSleepPart(store, media)
    private val device = DevicePart(store)
    private val live = LivePart(store)
    private val calls = CallsPart(store)
    private val navigation = NavigationPart(store)
    private val notifications = NotificationsPart(store, live)
    private val clock = ClockPart(store)
    private val plannedReminders = RemindersPart(store)
    private val samples = SamplesPart(store, live)

    val state: StateFlow<IslandState> = store.state.asStateFlow()

    private val _activeLayer = MutableStateFlow<OverlayLayer?>(null)

    /** Warstwa, w której wyspa teraz działa, albo `null`, gdy żadna usługa nie jest uruchomiona. */
    val activeLayer: StateFlow<OverlayLayer?> = _activeLayer.asStateFlow()

    private val _favorites = MutableStateFlow<List<String>>(emptyList())

    /** Aplikacje w szybkim panelu, w kolejności wybranej przez użytkownika. */
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    fun initialize(context: Context) {
        if (!store.isLoaded) load(context)
    }

    /** Wczytuje zapisany stan od zera, tak jak po starcie procesu. Osobno tylko po to, żeby testy mogły go powtórzyć. */
    @VisibleForTesting
    internal fun load(context: Context) {
        store.load(IslandPreferences(context))
        live.load()
        samples.load()
        notifications.load()
        _favorites.value = store.preferences.loadFavorites()
        val app = context.applicationContext
        clock.load(TimerAlarm(app, AlarmKind.TIMER))
        musicSleep.load(TimerAlarm(app, AlarmKind.MUSIC_SLEEP))
        plannedReminders.load(TimerAlarm(app, AlarmKind.REMINDER), ReminderNotifier(app))
    }

    /** Telefon obudził aplikację o ustawionej porze. */
    fun onAlarm(kind: AlarmKind) = when (kind) {
        AlarmKind.TIMER -> clock.onAlarm()
        AlarmKind.MUSIC_SLEEP -> musicSleep.onAlarm()
        AlarmKind.REMINDER -> plannedReminders.onAlarm()
    }

    // --- Wyspa ---

    fun setActiveLayer(layer: OverlayLayer?) {
        _activeLayer.value = layer
        if (layer == null) collapse()
    }

    fun expand(panel: IslandPanel? = null) = store.expand(panel)

    fun collapse() = store.collapse()

    fun toggleExpanded() = if (store.current.expanded) collapse() else expand()

    /** Przechodzi do sąsiedniego powiadomienia albo panelu; na końcach listy nic się nie dzieje. */
    fun movePanel(step: Int) {
        store.update { it.moved(step) }
        notifications.onBrowsed()
    }

    fun dismissPopup() = store.dismissPopup()

    // --- Muzyka ---

    var mediaControls: MediaControls? by media::controls

    fun setMedia(info: MediaInfo) = media.set(info)
    fun seekTo(positionMs: Long) = media.seekTo(positionMs)

    /** Za [durationMs] muzyka łagodnie ucichnie i się zatrzyma. */
    fun startMusicSleep(durationMs: Long) = musicSleep.start(durationMs)
    fun stopMusicSleep() = musicSleep.stop()

    // --- Telefon: bateria, słuchawki, latarka, dźwięk, blokada ---

    var torchControls: TorchControls? by device::torchControls

    fun setBattery(level: Int, charging: Boolean, source: PowerSource, announce: Boolean) =
        device.setBattery(level, charging, source, announce)

    fun setHeadphones(info: HeadphonesInfo, announce: Boolean) = device.setHeadphones(info, announce)
    fun setHeadphonesBattery(level: Int) = device.setHeadphonesBattery(level)
    fun setTorch(info: TorchInfo) = device.setTorch(info)
    fun setRinger(mode: RingerMode, announce: Boolean) = device.setRinger(mode, announce)
    fun setDoNotDisturb(on: Boolean, announce: Boolean) = device.setDoNotDisturb(on, announce)
    fun setVolume(volume: Float, announce: Boolean) = 
        // Ściszanie do snu to nie przycisk głośności, więc wyspa o nim nie mówi.
        device.setVolume(volume, announce && !musicSleep.isFading)

    /** @return czy coś się zmieniło */
    fun setLock(locked: Boolean, secured: Boolean): Boolean = device.setLock(locked, secured)

    // --- Aktywności na żywo ---

    fun setLive(info: LiveInfo) = live.set(info)
    fun removeLive(key: String) = live.remove(key)

    // --- Powiadomienia ---

    val history: StateFlow<List<NotificationInfo>> = notifications.history.asStateFlow()
    val mutedPackages: StateFlow<Set<String>> = notifications.mutedPackages.asStateFlow()
    val knownPackages: StateFlow<Set<String>> = notifications.knownPackages.asStateFlow()

    fun postNotification(info: NotificationInfo, show: Boolean) = notifications.post(info, show)
    fun rememberNotification(info: NotificationInfo) = notifications.remember(info)
    fun onNotificationRemoved(key: String) = notifications.onRemoved(key)
    fun clearNotification(key: String) = notifications.clear(key)
    fun keepNotifications(keys: Set<String>) = notifications.keepOnly(keys)
    fun startSnooze() = notifications.startSnooze()
    fun cancelSnooze() = notifications.cancelSnooze()
    fun finishSnooze(key: String, done: Boolean) = notifications.finishSnooze(key, done)
    fun clearHistory() = notifications.clearHistory()
    fun setMuted(packageName: String, muted: Boolean) = notifications.setMuted(packageName, muted)
    fun startReply() = notifications.startReply()
    fun cancelReply() = notifications.cancelReply()
    fun finishReply(sent: Boolean) = notifications.finishReply(sent)

    // --- Rozmowy i nawigacja ---

    fun setCall(info: CallInfo) = calls.set(info)
    fun clearCall() = calls.clear()
    fun setNavigation(info: NavigationInfo) = navigation.set(info)
    fun clearNavigation() = navigation.clear()

    // --- Minutnik i stoper ---

    /** Bez podanego numeru polecenia dotyczą najważniejszego minutnika. */
    fun startTimer(durationMs: Long, label: String = ""): Boolean = clock.startTimer(durationMs, label)
    fun addToTimer(extraMs: Long, id: Int = store.current.timer.id) = clock.addToTimer(extraMs, id)
    fun toggleTimer(id: Int = store.current.timer.id) = clock.toggleTimer(id)
    fun stopTimer(id: Int = store.current.timer.id) = clock.stopTimer(id)
    fun dismissFinishedTimers() = clock.dismissFinished()
    fun toggleStopwatch() = clock.toggleStopwatch()
    fun recordLap() = clock.recordLap()
    fun resetStopwatch() = clock.resetStopwatch()

    // --- Przypomnienia i kalendarz ---

    val reminders: StateFlow<List<ReminderInfo>> = plannedReminders.planned.asStateFlow()

    fun startReminder() = plannedReminders.startWriting()
    fun addReminder(text: String, at: Long): Boolean = plannedReminders.add(text, at)
    fun confirmReminder() = plannedReminders.confirmOnIsland()
    fun removeReminder(id: Int) = plannedReminders.remove(id)

    fun setCalendar(info: CalendarInfo) = store.update { it.copy(calendar = info) }

    // --- Ustawienia ---

    fun setFavorites(packages: List<String>) {
        _favorites.value = packages.take(MAX_FAVORITES)
        store.preferences.saveFavorites(_favorites.value)
    }

    /** Kanały powiadomień, którym wyłączyliśmy dymki, i te, których nie wolno ruszać. */
    fun loadChannels(key: String): Set<String> = store.preferences.loadSet(key)
    fun saveChannels(key: String, channels: Set<String>) = store.preferences.saveSet(key, channels)

    fun updateAppearance(change: (IslandAppearance) -> IslandAppearance) {
        store.update { it.copy(appearance = change(it.appearance)) }
        store.preferences.saveAppearance(store.current.appearance)
    }

    fun updateOptions(change: (IslandOptions) -> IslandOptions) {
        store.update { current ->
            val options = change(current.options)
            current.copy(
                options = options,
                // Wyłączony moduł znika z wyspy od razu.
                media = if (options.media) current.media else MediaInfo(),
                call = if (options.calls) current.call else CallInfo(),
                navigation = if (options.navigation) current.navigation else NavigationInfo(),
                notification = if (options.notifications) current.notification else null,
                inbox = if (options.notifications) current.inbox else emptyList(),
                snoozing = current.snoozing && options.notifications,
            )
        }
        val options = store.current.options
        store.preferences.saveOptions(options)
        live.applyOptions(options)
        if (!options.media) musicSleep.stop()
        if (!options.keepHistory && history.value.isNotEmpty()) clearHistory()
    }

    // --- Podgląd na wyspie ---

    fun showSample(sample: IslandState) = samples.show(sample)
    fun showPopupSample(popup: IslandPopup) = samples.showPopup(popup)
    fun answerSample() = calls.answerSample()
}
