package com.pixelisland.app.data

import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.ReminderInfo
import com.pixelisland.app.system.ReminderNotifier
import com.pixelisland.app.system.TimerAlarm
import kotlinx.coroutines.flow.MutableStateFlow

/** Przypomnienia wpisane na wyspie albo w aplikacji. O wybranej porze stają się zwykłym powiadomieniem. */
internal class RemindersPart(private val store: IslandStore) {

    /** Zaplanowane, od najbliższego. */
    val planned = MutableStateFlow<List<ReminderInfo>>(emptyList())

    private lateinit var alarm: TimerAlarm
    private lateinit var notifier: ReminderNotifier
    private var lastId = 0

    fun load(newAlarm: TimerAlarm, newNotifier: ReminderNotifier) {
        alarm = newAlarm
        notifier = newNotifier
        planned.value = store.preferences.loadReminders().sortedBy { it.at }
        // Te, których pora minęła przy wyłączonym telefonie, przychodzą od razu po starcie.
        onAlarm()
    }

    fun startWriting() =
        store.update { it.copy(expanded = true, panel = IslandPanel.REMINDER, popup = null, replying = true, snoozing = false) }

    /** @return `false`, gdy nie ma treści albo pora już minęła */
    fun add(text: String, at: Long): Boolean {
        val content = text.trim().take(TEXT_LIMIT)
        if (content.isEmpty() || at <= System.currentTimeMillis()) return false
        // Numer jest też numerem powiadomienia, więc nie może się powtórzyć z tym, które jeszcze wisi na liście.
        lastId = maxOf(lastId + 1, (System.currentTimeMillis() / 1000L % Int.MAX_VALUE).toInt())
        change(planned.value + ReminderInfo(lastId, content, at))
        return true
    }

    fun confirmOnIsland() {
        store.collapse()
        store.showPopup(IslandPopup.REMINDER_SET, 1_800L)
    }

    fun remove(id: Int) = change(planned.value.filterNot { it.id == id })

    fun onAlarm() {
        val (due, later) = planned.value.partition { it.at <= System.currentTimeMillis() }
        change(later)
        due.forEach(notifier::show)
    }

    private fun change(reminders: List<ReminderInfo>) {
        planned.value = reminders.sortedBy { it.at }
        store.preferences.saveReminders(planned.value)
        val next = planned.value.firstOrNull()
        if (next == null) alarm.cancelSchedule() else alarm.scheduleAt(next.at)
    }

    private companion object {
        const val TEXT_LIMIT = 200
    }
}
