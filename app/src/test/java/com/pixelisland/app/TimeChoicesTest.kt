package com.pixelisland.app

import com.pixelisland.app.logic.ReminderTime
import com.pixelisland.app.logic.nextEvent
import com.pixelisland.app.logic.nextEventChange
import com.pixelisland.app.logic.nextOccurrence
import com.pixelisland.app.logic.reminderTimes
import com.pixelisland.app.model.CalendarInfo
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeChoicesTest {

    private val zone = ZoneId.of("Europe/Warsaw")
    private fun at(day: Int, hour: Int, minute: Int = 0) = ZonedDateTime.of(2027, 1, day, hour, minute, 0, 0, zone)

    @Test
    fun `wieczor mozna wybrac tylko gdy jest jeszcze daleko`() {
        assertEquals(at(2, 19), reminderTimes(at(2, 12)).toMap()[ReminderTime.EVENING])
        assertFalse(ReminderTime.EVENING in reminderTimes(at(2, 18, 30)).toMap())
        assertFalse(ReminderTime.EVENING in reminderTimes(at(2, 22)).toMap())
        assertEquals(at(3, 9), reminderTimes(at(2, 22)).toMap()[ReminderTime.TOMORROW])
    }

    @Test
    fun `godzina ktora minela oznacza jutro`() {
        assertEquals(at(2, 15), nextOccurrence(LocalTime.of(15, 0), at(2, 12)))
        assertEquals(at(3, 11), nextOccurrence(LocalTime.of(11, 0), at(2, 12)))
    }

    @Test
    fun `odliczanie zaczyna sie kwadrans przed i konczy chwile po rozpoczeciu`() {
        val minute = 60_000L
        val first = CalendarInfo(eventId = 1, beginAt = 100 * minute)
        val events = listOf(CalendarInfo(eventId = 2, beginAt = 200 * minute), first)

        val early = nextEvent(events, 50 * minute)
        assertEquals(1L, early.eventId)
        assertFalse(early.isActive)
        assertEquals(85 * minute, nextEventChange(early))

        val soon = nextEvent(events, 85 * minute)
        assertTrue(soon.isActive)
        assertEquals(102 * minute, nextEventChange(soon))

        assertEquals(2L, nextEvent(events, 102 * minute).eventId)
        assertFalse(nextEvent(emptyList(), 0L).exists)
    }
}
