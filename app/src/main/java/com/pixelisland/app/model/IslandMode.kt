package com.pixelisland.app.model

/** Rzeczy, które trwają i mogą zająć zwiniętą wyspę albo kółko obok niej. */
enum class IslandActivity { CALL, NAVIGATION, LIVE, MEDIA, TIMER, CALENDAR, STOPWATCH, TORCH }

/** Panele otwartej wyspy. Każdy pokazuje jedną rzecz; przesunięcie w bok przechodzi do następnego. */
enum class IslandPanel { CALL, NAVIGATION, LIVE, MEDIA, TIMER, CALENDAR, STOPWATCH, TORCH, NOTIFICATION, QUICK, REMINDER }

/** Co w danej chwili rysuje wyspa. [key] rozróżnia treści, między którymi robimy przejście. */
sealed class IslandMode(val key: String) {
    data class Compact(val activity: IslandActivity?) : IslandMode("compact:$activity")
    /** [item] rozróżnia powiadomienia w tym samym panelu, żeby przejście między nimi było widoczne. */
    data class Expanded(val panel: IslandPanel, val item: String = "") : IslandMode("expanded:$panel:$item")
    data class Toast(val popup: IslandPopup) : IslandMode("toast:$popup")
    data object IncomingCall : IslandMode("call")
    data object TimerFinished : IslandMode("timer")
    data object Navigation : IslandMode("navigation")
    data class Notification(val notificationKey: String) : IslandMode("notification:$notificationKey")

    /** Tryby o wysokości zwiniętej wyspy; pozostałe mierzą swoją treść. */
    val isPill: Boolean
        get() = this is Compact || this is Toast || this == TimerFinished

    /** Wszystkie powiadomienia dzielą jedną zapamiętaną wysokość, więc pamięć nie rośnie z ich liczbą. */
    val heightKey: String
        get() = when (this) {
            is Notification -> "notification"
            is Expanded -> "expanded:$panel"
            else -> key
        }
}

/**
 * Kolejność ważności trwających funkcji, od najważniejszej, i warunek, kiedy każda z nich trwa.
 * Aktywność na żywo ma dwa miejsca: dostawa jest ważniejsza od muzyki, a zwykłe pobieranie pliku mniej ważne.
 */
enum class IslandRank(val activity: IslandActivity, val isActive: (IslandState) -> Boolean) {
    CALL(IslandActivity.CALL, { it.call.isOngoing }),
    NAVIGATION(IslandActivity.NAVIGATION, { it.navigation.isActive }),
    LIVE(IslandActivity.LIVE, { it.live?.isPromoted == true }),
    MEDIA(IslandActivity.MEDIA, { it.media.isActive && it.media.isPlaying }),
    TIMER(IslandActivity.TIMER, { state -> state.timers.any { it.isActive } }),
    CALENDAR(IslandActivity.CALENDAR, { it.calendar.isActive }),
    STOPWATCH(IslandActivity.STOPWATCH, { it.stopwatch.isActive }),
    DOWNLOAD(IslandActivity.LIVE, { it.live?.isPromoted == false }),
    TORCH(IslandActivity.TORCH, { it.torch.isOn && it.options.torch }),
}

/** Trwające aktywności, od najważniejszej. */
fun IslandState.activities(): List<IslandActivity> = IslandRank.entries.filter { it.isActive(this) }.map { it.activity }

/** Aktywność w kółku obok zwiniętej wyspy. */
fun IslandState.secondActivity(): IslandActivity? =
    if (options.secondIsland && mode() is IslandMode.Compact) activities().getOrNull(1) else null

fun IslandActivity.panel(): IslandPanel = when (this) {
    IslandActivity.CALL -> IslandPanel.CALL
    IslandActivity.NAVIGATION -> IslandPanel.NAVIGATION
    IslandActivity.LIVE -> IslandPanel.LIVE
    IslandActivity.MEDIA -> IslandPanel.MEDIA
    IslandActivity.TIMER -> IslandPanel.TIMER
    IslandActivity.CALENDAR -> IslandPanel.CALENDAR
    IslandActivity.STOPWATCH -> IslandPanel.STOPWATCH
    IslandActivity.TORCH -> IslandPanel.TORCH
}

/**
 * Panele dostępne w otwartej wyspie. Szybki panel jest zawsze, więc lista nigdy nie jest pusta.
 * Za nim jest najwyżej pisanie przypomnienia, które z niego wychodzi i samo znika po zamknięciu.
 */
fun IslandState.panels(): List<IslandPanel> = buildList {
    if (call.isIncoming) add(IslandPanel.CALL)
    activities().forEach { add(it.panel()) }
    if (notificationPages().isNotEmpty()) add(IslandPanel.NOTIFICATION)
    // Wstrzymana muzyka nie zajmuje zwiniętej wyspy, ale można ją wznowić z panelu.
    if (media.isActive && !media.isPlaying) add(IslandPanel.MEDIA)
    add(IslandPanel.QUICK)
    if (panel == IslandPanel.REMINDER) add(IslandPanel.REMINDER)
}

fun IslandState.currentPanel(): IslandPanel {
    val available = panels()
    // Dawniejsze powiadomienia czekają obok, ale nie zasłaniają szybkiego panelu.
    return panel?.takeIf { it in available }
        ?: available.first { it != IslandPanel.NOTIFICATION || notification != null }
}

/** Powiadomienia do przeglądania w panelu, od najstarszego. Najnowsze sąsiaduje z szybkim panelem. */
fun IslandState.notificationPages(): List<NotificationInfo> {
    val shown = notification ?: return inbox
    return if (inbox.any { it.key == shown.key }) inbox else inbox + shown
}

/** Powiadomienie, które widać w panelu. */
fun IslandState.shownNotification(): NotificationInfo? = notification ?: inbox.lastOrNull()

/**
 * Przesunięcie w bok. Najpierw przechodzi między powiadomieniami, a dopiero potem do sąsiedniego panelu.
 * Wejście do powiadomień zawsze zaczyna się od najnowszego.
 */
fun IslandState.moved(step: Int): IslandState {
    val current = currentPanel()
    val pages = notificationPages()
    if (current == IslandPanel.NOTIFICATION) {
        val index = pages.indexOfFirst { it.key == shownNotification()?.key }
        pages.getOrNull(index + step)?.let {
            return copy(panel = current, notification = it, replying = false, snoozing = false)
        }
    }
    val available = panels()
    val target = available.getOrNull(available.indexOf(current) + step) ?: return this
    return copy(
        panel = target,
        notification = if (target == IslandPanel.NOTIFICATION) pages.last() else notification,
        replying = false,
        snoozing = false,
    )
}

/** Kolejność ważności: otwarty panel, dzwoniący telefon, koniec minutnika, krótkie komunikaty. */
fun IslandState.mode(): IslandMode = when {
    expanded -> {
        val panel = currentPanel()
        IslandMode.Expanded(panel, if (panel == IslandPanel.NOTIFICATION) shownNotification()?.key.orEmpty() else "")
    }
    call.isIncoming -> IslandMode.IncomingCall
    timer.phase == TimerPhase.FINISHED -> IslandMode.TimerFinished
    popup == IslandPopup.NOTIFICATION && notification != null -> IslandMode.Notification(notification.key)
    popup == IslandPopup.NAVIGATION && navigation.isActive -> IslandMode.Navigation
    popup != null && popup != IslandPopup.NOTIFICATION && popup != IslandPopup.NAVIGATION -> IslandMode.Toast(popup)
    else -> IslandMode.Compact(activities().firstOrNull())
}
