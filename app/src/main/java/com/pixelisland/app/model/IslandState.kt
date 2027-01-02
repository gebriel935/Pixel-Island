package com.pixelisland.app.model

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap

/**
 * Cały stan wyspy w jednym miejscu. Czas (minutnik, stoper, utwór, rozmowa) nie jest tu
 * odliczany co sekundę: przechowujemy punkty odniesienia, a aktualną wartość liczą funkcje
 * przyjmujące bieżący czas. Dzięki temu nic się nie spóźnia i nic nie budzi procesora w tle.
 */
data class IslandState(
    val expanded: Boolean = false,
    /** Wybrany panel; `null` oznacza najważniejszy z tych, które teraz są. */
    val panel: IslandPanel? = null,
    /** Trwa pisanie odpowiedzi, więc okno wyspy przejmuje klawiaturę. */
    val replying: Boolean = false,
    /** Użytkownik wybiera, na jak długo odłożyć powiadomienie. */
    val snoozing: Boolean = false,
    val popup: IslandPopup? = null,
    /** Widać ekran blokady. */
    val locked: Boolean = false,
    /** Telefon czeka na PIN, palec albo twarz, więc prywatna treść może wymagać ukrycia. */
    val secured: Boolean = false,
    val media: MediaInfo = MediaInfo(),
    val battery: BatteryInfo = BatteryInfo(),
    /** Uruchomione minutniki, w kolejności dodania. */
    val timers: List<TimerInfo> = emptyList(),
    val stopwatch: StopwatchInfo = StopwatchInfo(),
    val call: CallInfo = CallInfo(),
    val navigation: NavigationInfo = NavigationInfo(),
    val calendar: CalendarInfo = CalendarInfo(),
    val live: LiveInfo? = null,
    val torch: TorchInfo = TorchInfo(),
    val sound: SoundInfo = SoundInfo(),
    val headphones: HeadphonesInfo = HeadphonesInfo(),
    /** Powiadomienie, które właśnie przyszło albo jest oglądane w panelu. */
    val notification: NotificationInfo? = null,
    /** Nieotwarte powiadomienia, od najstarszego. */
    val inbox: List<NotificationInfo> = emptyList(),
    /** Kiedy uciszyć muzykę (SystemClock.elapsedRealtime) albo 0, gdy nic nie jest ustawione. */
    val musicSleepAt: Long = 0L,
    val appearance: IslandAppearance = IslandAppearance(),
    val options: IslandOptions = IslandOptions(),
) {
    /** Najważniejszy minutnik: ten, który dzwoni, potem najbliższy końca, a na końcu wstrzymany. */
    val timer: TimerInfo
        get() = timers.firstOrNull { it.phase == TimerPhase.FINISHED }
            ?: timers.filter { it.phase == TimerPhase.RUNNING }.minByOrNull { it.deadlineElapsed }
            ?: timers.firstOrNull { it.phase == TimerPhase.PAUSED }
            ?: TimerInfo()

    /**
     * Czy schować treść. Decydują ustawienia telefonu ([hiddenByPhone]), a opcja w aplikacji
     * może ukryć więcej, ale nigdy nie pokaże tego, co telefon ukrywa.
     */
    fun hidesContent(hiddenByPhone: Boolean): Boolean =
        secured && (hiddenByPhone || options.hideContentWhenLocked)
}

/** Krótkie komunikaty, które same znikają. */
enum class IslandPopup {
    NOTIFICATION, NAVIGATION, HEADPHONES, CHARGING, LOW_BATTERY, UNLOCKED, SOUND_MODE, FOCUS, VOLUME, REPLY_SENT,
    SNOOZED, REMINDER_SET,
}

data class MediaInfo(
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val isPlaying: Boolean = false,
    val artwork: Bitmap? = null,
    val artworkAccent: Int? = null,
    val durationMs: Long = 0L,
    val canSeek: Boolean = false,
    /** Pozycja w chwili [positionTakenAt] (SystemClock.elapsedRealtime). */
    val positionMs: Long = 0L,
    val positionTakenAt: Long = 0L,
    val speed: Float = 1f,
    /** Dodatkowe przyciski odtwarzacza, np. polubienie albo losowa kolejność. */
    val actions: List<MediaAction> = emptyList(),
    val isSample: Boolean = false,
) {
    val isActive: Boolean get() = title.isNotBlank()

    fun positionAt(nowElapsed: Long): Long {
        val moved = if (isPlaying) ((nowElapsed - positionTakenAt).coerceAtLeast(0L) * speed).toLong() else 0L
        val position = (positionMs + moved).coerceAtLeast(0L)
        return if (durationMs > 0L) position.coerceAtMost(durationMs) else position
    }

    fun progressAt(nowElapsed: Long): Float =
        if (durationMs > 0L) (positionAt(nowElapsed).toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

data class MediaAction(val id: String, val label: String, val icon: Bitmap)

enum class PowerSource { BATTERY, WIRED, USB, WIRELESS }

data class BatteryInfo(
    val level: Int = 100,
    val isCharging: Boolean = false,
    val source: PowerSource = PowerSource.BATTERY,
)

enum class TimerPhase { IDLE, RUNNING, PAUSED, FINISHED }

data class TimerInfo(
    val phase: TimerPhase = TimerPhase.IDLE,
    val totalMs: Long = 0L,
    /** Chwila zakończenia (SystemClock.elapsedRealtime), gdy minutnik działa. */
    val deadlineElapsed: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val id: Int = 0,
    /** Nazwa nadana przez użytkownika, może być pusta. */
    val label: String = "",
) {
    val isActive: Boolean get() = phase == TimerPhase.RUNNING || phase == TimerPhase.PAUSED

    fun remainingAt(nowElapsed: Long): Long = when (phase) {
        TimerPhase.RUNNING -> (deadlineElapsed - nowElapsed).coerceAtLeast(0L)
        TimerPhase.PAUSED -> pausedRemainingMs
        TimerPhase.IDLE, TimerPhase.FINISHED -> 0L
    }

    fun progressAt(nowElapsed: Long): Float =
        if (totalMs > 0L) (remainingAt(nowElapsed).toFloat() / totalMs).coerceIn(0f, 1f) else 0f
}

data class StopwatchInfo(
    val isRunning: Boolean = false,
    val startedElapsed: Long = 0L,
    val accumulatedMs: Long = 0L,
    val laps: List<Long> = emptyList(),
) {
    val isActive: Boolean get() = isRunning || accumulatedMs > 0L

    fun elapsedAt(nowElapsed: Long): Long =
        accumulatedMs + if (isRunning) (nowElapsed - startedElapsed).coerceAtLeast(0L) else 0L
}

/** Przypomnienie wpisane przez użytkownika; [at] to System.currentTimeMillis. */
data class ReminderInfo(val id: Int, val text: String, val at: Long)

/** Najbliższe wydarzenie z kalendarza telefonu. Czasy to System.currentTimeMillis. */
data class CalendarInfo(
    val eventId: Long = 0L,
    val title: String = "",
    val location: String = "",
    val beginAt: Long = 0L,
    val endAt: Long = 0L,
    /** Zaczyna się niedługo, więc wyspa odlicza. */
    val isSoon: Boolean = false,
) {
    val exists: Boolean get() = beginAt > 0L
    val isActive: Boolean get() = exists && isSoon

    fun remainingAt(nowWallClock: Long): Long = (beginAt - nowWallClock).coerceAtLeast(0L)
}

enum class CallStatus { NONE, INCOMING, ONGOING }

data class CallInfo(
    val key: String = "",
    val status: CallStatus = CallStatus.NONE,
    val callerName: String = "",
    val appName: String = "",
    val avatar: Bitmap? = null,
    /** Początek rozmowy (System.currentTimeMillis). */
    val startedAt: Long = 0L,
    val contentIntent: PendingIntent? = null,
    val answerIntent: PendingIntent? = null,
    val declineIntent: PendingIntent? = null,
    val isSample: Boolean = false,
) {
    val isIncoming: Boolean get() = status == CallStatus.INCOMING
    val isOngoing: Boolean get() = status == CallStatus.ONGOING
    val isActive: Boolean get() = status != CallStatus.NONE

    fun durationAt(nowWallClock: Long): Long =
        if (startedAt > 0L) (nowWallClock - startedAt).coerceAtLeast(0L) else 0L
}

data class NavigationInfo(
    val key: String = "",
    val instruction: String = "",
    val distance: String = "",
    val summary: String = "",
    val packageName: String = "",
    val maneuver: Bitmap? = null,
    val contentIntent: PendingIntent? = null,
    val isSample: Boolean = false,
) {
    val isActive: Boolean get() = instruction.isNotBlank()
}

/**
 * Aktywność na żywo z innej aplikacji: dostawa, przejazd, pobieranie, odliczanie.
 * Powstaje z trwającego powiadomienia i znika razem z nim.
 */
data class LiveInfo(
    val key: String = "",
    val packageName: String = "",
    val appName: String = "",
    val title: String = "",
    val text: String = "",
    /** Krótki tekst obok aparatu, np. „5 min”. */
    val shortText: String = "",
    /** 0–1 albo `null`, gdy aplikacja nie podaje postępu. */
    val progress: Float? = null,
    /** Punkt odniesienia zegara (System.currentTimeMillis) albo 0, gdy nic nie odlicza. */
    val clockBase: Long = 0L,
    val clockCountsDown: Boolean = false,
    /** Aplikacja sama oznaczyła to jako aktywność na żywo; zwykłe pobieranie pliku jest mniej ważne. */
    val isPromoted: Boolean = false,
    val icon: Bitmap? = null,
    val contentIntent: PendingIntent? = null,
    val actions: List<NotificationAction> = emptyList(),
    val postedAt: Long = 0L,
    /** Telefon ukrywa treść tego powiadomienia na ekranie blokady. */
    val hiddenOnLock: Boolean = false,
    val isSample: Boolean = false,
) {
    val hasClock: Boolean get() = clockBase > 0L

    fun clockAt(nowWallClock: Long): Long =
        (if (clockCountsDown) clockBase - nowWallClock else nowWallClock - clockBase).coerceAtLeast(0L)
}

data class TorchInfo(
    val isAvailable: Boolean = false,
    val isOn: Boolean = false,
    val level: Int = 1,
    /** 1 oznacza, że telefon nie pozwala regulować jasności. */
    val maxLevel: Int = 1,
)

enum class RingerMode { SOUND, VIBRATE, SILENT }

data class SoundInfo(
    val ringer: RingerMode = RingerMode.SOUND,
    val doNotDisturb: Boolean = false,
    /** Głośność multimediów 0–1. */
    val volume: Float = 0f,
)

data class HeadphonesInfo(
    val isConnected: Boolean = false,
    val name: String = "",
    /** 0–100 albo -1, gdy urządzenie nie podaje stanu baterii. */
    val batteryLevel: Int = -1,
)

data class NotificationAction(val label: String, val intent: PendingIntent)

/** Gdzie wysłać odpowiedź wpisaną na wyspie. */
data class ReplyTarget(val intent: PendingIntent, val inputs: List<RemoteInput>)

data class NotificationInfo(
    val key: String = "",
    val packageName: String = "",
    val appName: String = "",
    val title: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    val picture: Bitmap? = null,
    val appIcon: Bitmap? = null,
    val contentIntent: PendingIntent? = null,
    val actions: List<NotificationAction> = emptyList(),
    val reply: ReplyTarget? = null,
    /** Podpowiedzi odpowiedzi od systemu; puste, gdy telefon ich nie przygotował. */
    val smartReplies: List<String> = emptyList(),
    val autoCancel: Boolean = false,
    /** Telefon ukrywa treść tego powiadomienia na ekranie blokady. */
    val hiddenOnLock: Boolean = false,
    val isSample: Boolean = false,
) {
    val canReply: Boolean get() = reply != null || isSample
}

/** Co wyspa pokazuje i jak się zachowuje. */
data class IslandOptions(
    val enabled: Boolean = true,
    val media: Boolean = true,
    val artworkAccent: Boolean = true,
    val notifications: Boolean = true,
    val expandOnNotification: Boolean = false,
    val calls: Boolean = true,
    val navigation: Boolean = true,
    val liveActivities: Boolean = true,
    val downloads: Boolean = true,
    val torch: Boolean = true,
    val soundModes: Boolean = true,
    val volume: Boolean = true,
    val unlock: Boolean = true,
    /** Druga aktywność dostaje własne kółko obok wyspy. */
    val secondIsland: Boolean = true,
    /** Dotknięcie otwiera aplikację, a przytrzymanie rozwija wyspę. */
    val holdToExpand: Boolean = false,
    val headphones: Boolean = true,
    val charging: Boolean = true,
    val haptics: Boolean = true,
    val batteryWhenIdle: Boolean = false,
    val hideInLandscape: Boolean = true,
    val hideContentWhenLocked: Boolean = false,
    val keepHistory: Boolean = true,
    /** Powiadomienia pokazuje tylko wyspa, bez wyskakującego dymka Androida. */
    val hideSystemPopups: Boolean = false,
    /** Odliczanie do wydarzeń z kalendarza; wymaga zgody na kalendarz, więc domyślnie wyłączone. */
    val calendar: Boolean = false,
)

/** Wygląd i położenie. Wymiary w dp. */
data class IslandAppearance(
    val collapsedWidth: Int = 122,
    val collapsedHeight: Int = 36,
    val expandedWidth: Int = 388,
    val cameraGap: Int = 34,
    val cornerRadius: Int = 42,
    val borderWidth: Float = 0f,
    val alignToCamera: Boolean = true,
    val offsetX: Int = 0,
    val offsetY: Int = 8,
    /** 0 = spokojna, 1 = sprężysta, 2 = mocno sprężysta. */
    val bounce: Int = 1,
    val accent: Long = 0xFF8AB4F8L,
)
