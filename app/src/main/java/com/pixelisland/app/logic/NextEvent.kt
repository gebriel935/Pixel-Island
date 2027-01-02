package com.pixelisland.app.logic

import com.pixelisland.app.model.CalendarInfo

/** Od tej chwili wyspa odlicza do wydarzenia. */
const val EVENT_SOON_MS = 15 * 60_000L

/** Tyle po rozpoczęciu wydarzenie jeszcze zostaje na wyspie, żeby spóźniony zobaczył, dokąd iść. */
const val EVENT_GRACE_MS = 2 * 60_000L

/** Najbliższe wydarzenie z [events] w chwili [now]. */
fun nextEvent(events: List<CalendarInfo>, now: Long): CalendarInfo =
    events.filter { it.beginAt + EVENT_GRACE_MS > now }
        .minByOrNull { it.beginAt }
        ?.let { it.copy(isSoon = it.beginAt - now <= EVENT_SOON_MS) }
        ?: CalendarInfo()

/** Kiedy trzeba sprawdzić jeszcze raz: gdy zacznie się odliczanie albo gdy wydarzenie zejdzie z wyspy. */
fun nextEventChange(event: CalendarInfo): Long =
    if (event.isSoon) event.beginAt + EVENT_GRACE_MS else event.beginAt - EVENT_SOON_MS
