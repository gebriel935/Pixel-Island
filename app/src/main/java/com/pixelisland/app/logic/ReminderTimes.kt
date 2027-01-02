package com.pixelisland.app.logic

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Pora do wyboru jednym dotknięciem. */
enum class ReminderTime { TEN_MINUTES, ONE_HOUR, EVENING, TOMORROW }

private val EVENING: LocalTime = LocalTime.of(19, 0)
private val MORNING: LocalTime = LocalTime.of(9, 0)

/** Pory, które mają teraz sens, razem z dokładną chwilą. Wieczoru nie ma, gdy już trwa albo jest tuż. */
fun reminderTimes(now: ZonedDateTime): List<Pair<ReminderTime, ZonedDateTime>> = buildList {
    add(ReminderTime.TEN_MINUTES to now.plusMinutes(10))
    add(ReminderTime.ONE_HOUR to now.plusHours(1))
    val evening = now.toLocalDate().atTime(EVENING).atZone(now.zone)
    if (Duration.between(now, evening).toMinutes() > 60) add(ReminderTime.EVENING to evening)
    add(ReminderTime.TOMORROW to now.toLocalDate().plusDays(1).atTime(MORNING).atZone(now.zone))
}

/** Najbliższa chwila, gdy zegar pokaże [time]: dziś albo, jeśli ta pora minęła, jutro. */
fun nextOccurrence(time: LocalTime, now: ZonedDateTime): ZonedDateTime {
    val today: LocalDate = now.toLocalDate()
    val candidate = today.atTime(time).atZone(now.zone)
    return if (candidate.isAfter(now)) candidate else today.plusDays(1).atTime(time).atZone(now.zone)
}
