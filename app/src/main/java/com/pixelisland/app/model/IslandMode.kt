package com.pixelisland.app.model

/** Co w danej chwili rysuje wyspa. [key] rozróżnia treści, między którymi robimy przejście. */
sealed class IslandMode(val key: String) {
    data object Compact : IslandMode("compact")
    data object Expanded : IslandMode("expanded")
    data object IncomingCall : IslandMode("call")
    data object TimerFinished : IslandMode("timer")
    data object Headphones : IslandMode("headphones")
    data object Charging : IslandMode("charging")
    data object Navigation : IslandMode("navigation")
    data class Notification(val notificationKey: String) : IslandMode("notification:$notificationKey")

    /** Tryby o wysokości zwiniętej wyspy; pozostałe mierzą swoją treść. */
    val isPill: Boolean
        get() = this == Compact || this == Headphones || this == Charging || this == TimerFinished

    /** Wszystkie powiadomienia dzielą jedną zapamiętaną wysokość, więc pamięć nie rośnie z ich liczbą. */
    val heightKey: String
        get() = if (this is Notification) "notification" else key
}

/** Kolejność ważności: otwarty panel, dzwoniący telefon, koniec minutnika, krótkie komunikaty. */
fun IslandState.mode(): IslandMode = when {
    expanded -> IslandMode.Expanded
    call.isIncoming -> IslandMode.IncomingCall
    timer.phase == TimerPhase.FINISHED -> IslandMode.TimerFinished
    popup == IslandPopup.NOTIFICATION && notification != null -> IslandMode.Notification(notification.key)
    popup == IslandPopup.NAVIGATION && navigation.isActive -> IslandMode.Navigation
    popup == IslandPopup.HEADPHONES -> IslandMode.Headphones
    popup == IslandPopup.CHARGING -> IslandMode.Charging
    else -> IslandMode.Compact
}

/** Co stoi po bokach aparatu, gdy wyspa jest zwinięta. */
enum class CompactContent { NONE, CALL, NAVIGATION, MEDIA, TIMER, STOPWATCH, BATTERY }

fun IslandState.compactContent(): CompactContent = when {
    call.isOngoing -> CompactContent.CALL
    navigation.isActive -> CompactContent.NAVIGATION
    media.isActive && media.isPlaying -> CompactContent.MEDIA
    timer.isActive -> CompactContent.TIMER
    stopwatch.isActive -> CompactContent.STOPWATCH
    options.batteryWhenIdle -> CompactContent.BATTERY
    else -> CompactContent.NONE
}
