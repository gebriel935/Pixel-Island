package com.pixelisland.app.data

import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.ReminderInfo
import com.pixelisland.app.model.currentPanel
import com.pixelisland.app.model.panels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest : RepositoryTest() {

    private val now: Long get() = System.currentTimeMillis()
    private val texts: List<String> get() = repository.reminders.value.map { it.text }

    @Test
    fun `przypomnienia ida od najblizszego i przezywaja restart`() {
        assertTrue(repository.addReminder("  Później ", now + 7_200_000L))
        assertTrue(repository.addReminder("Wcześniej", now + 3_600_000L))
        assertEquals(listOf("Wcześniej", "Później"), texts)
        assertEquals("numery się nie powtarzają", 2, repository.reminders.value.map { it.id }.toSet().size)
        restartProcess()
        assertEquals(listOf("Wcześniej", "Później"), texts)
        repository.removeReminder(repository.reminders.value.first().id)
        restartProcess()
        assertEquals(listOf("Później"), texts)
        assertFalse(alarmRings)
    }

    @Test
    fun `bez tresci albo z miniona pora nic nie powstaje`() {
        assertFalse(repository.addReminder("   ", now + 60_000L))
        assertFalse(repository.addReminder("Kawa", now - 1L))
        assertEquals(emptyList<String>(), texts)
    }

    @Test
    fun `przypomnienie z czasu gdy telefon byl wylaczony przychodzi po starcie`() {
        IslandPreferences(context).saveReminders(
            listOf(ReminderInfo(1, "Leki", now - 86_400_000L), ReminderInfo(2, "Kawa", now + 3_600_000L)),
        )
        restartProcess()
        assertTrue(alarmRings)
        assertEquals("bez dostępu do powiadomień pokazuje je sama wyspa", "Leki", state.notification?.title)
        assertEquals(listOf("Kawa"), texts)
    }

    @Test
    fun `pisanie ma wlasny panel ktory znika po zapisaniu`() {
        repository.startReminder()
        assertTrue(state.expanded && state.replying)
        assertEquals(IslandPanel.REMINDER, state.currentPanel())
        repository.addReminder("Kawa", now + 600_000L)
        repository.confirmReminder()
        assertFalse(state.expanded || state.replying)
        assertEquals(IslandPopup.REMINDER_SET, state.popup)
        assertEquals(listOf(IslandPanel.QUICK), state.panels())
    }
}
