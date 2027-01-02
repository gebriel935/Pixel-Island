package com.pixelisland.app.data

import android.content.Context
import android.os.SystemClock
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerTest : RepositoryTest() {

    private val remaining: Long get() = state.timer.remainingAt(SystemClock.elapsedRealtime())
    private val saved: List<SavedTimer> get() = IslandPreferences(context).loadTimers()

    @Test
    fun `minutnik dzwoni dokladnie na koncu`() {
        repository.startTimer(60_000L)
        assertEquals(TimerPhase.RUNNING, state.timer.phase)
        assertEquals(60_000L, remaining)

        pass(59_999L)
        assertEquals(TimerPhase.RUNNING, state.timer.phase)
        assertFalse(alarmRings)

        pass(1L)
        assertEquals(TimerPhase.FINISHED, state.timer.phase)
        assertTrue(alarmRings)
        assertEquals(emptyList<SavedTimer>(), saved)
    }

    @Test
    fun `zerowy czas niczego nie uruchamia`() {
        repository.startTimer(0L)
        assertEquals(TimerInfo(), state.timer)
    }

    @Test
    fun `pauza zatrzymuje odliczanie a wznowienie rusza od tego samego miejsca`() {
        repository.startTimer(60_000L)
        pass(20_000L)
        repository.toggleTimer()
        assertEquals(TimerPhase.PAUSED, state.timer.phase)
        assertEquals(40_000L, remaining)

        pass(300_000L)
        assertEquals(TimerPhase.PAUSED, state.timer.phase)
        assertEquals(40_000L, remaining)

        repository.toggleTimer()
        pass(39_999L)
        assertEquals(TimerPhase.RUNNING, state.timer.phase)
        pass(1L)
        assertEquals(TimerPhase.FINISHED, state.timer.phase)
    }

    @Test
    fun `dodana minuta wydluza odliczanie i calosc`() {
        repository.startTimer(60_000L)
        pass(20_000L)
        repository.addToTimer(60_000L)
        assertEquals(120_000L, state.timer.totalMs)
        assertEquals(100_000L, remaining)
        pass(99_999L)
        assertEquals(TimerPhase.RUNNING, state.timer.phase)
    }

    @Test
    fun `minute mozna dodac takze w pauzie`() {
        repository.startTimer(60_000L)
        pass(20_000L)
        repository.toggleTimer()
        repository.addToTimer(60_000L)
        assertEquals(TimerPhase.PAUSED, state.timer.phase)
        assertEquals(120_000L, state.timer.totalMs)
        assertEquals(100_000L, remaining)
    }

    @Test
    fun `minuta dodana po koncu wycisza alarm i liczy od nowa`() {
        repository.startTimer(1_000L)
        pass(1_000L)
        repository.addToTimer(60_000L)
        assertFalse(alarmRings)
        assertEquals(TimerPhase.RUNNING, state.timer.phase)
        assertEquals(60_000L, remaining)
    }

    @Test
    fun `zatrzymanie wycisza alarm i zeruje minutnik`() {
        repository.startTimer(1_000L)
        pass(1_000L)
        repository.stopTimer()
        assertFalse(alarmRings)
        assertEquals(TimerInfo(), state.timer)
    }

    @Test
    fun `zatrzymany minutnik juz nie zadzwoni`() {
        repository.startTimer(60_000L)
        repository.stopTimer()
        assertEquals(emptyList<SavedTimer>(), saved)
        pass(120_000L)
        assertEquals(TimerInfo(), state.timer)
        assertFalse(alarmRings)
    }

    @Test
    fun `koniec minutnika zamyka panel ale nie przerywa pisania`() {
        repository.startTimer(1_000L)
        repository.expand(IslandPanel.TIMER)
        pass(1_000L)
        assertFalse(state.expanded)

        repository.startTimer(1_000L)
        startWriting()
        pass(1_000L)
        assertEquals(TimerPhase.FINISHED, state.timer.phase)
        assertTrue(state.expanded && state.replying)
    }

    @Test
    fun `dzialajacy minutnik przezywa restart procesu`() {
        repository.startTimer(600_000L)
        restartProcess()
        assertEquals(TimerPhase.RUNNING, state.timer.phase)
        assertEquals(600_000L, state.timer.totalMs)
        // Zapisana jest godzina zakończenia, więc ubyło tyle, ile naprawdę trwał restart.
        assertTrue("zostało $remaining", remaining in 540_000L..600_000L)
    }

    @Test
    fun `minutnik ktory skonczyl sie przed chwila dzwoni po restarcie`() {
        IslandPreferences(context).saveTimers(listOf(SavedTimer(300_000L, endsAt = System.currentTimeMillis() - 60_000L)))
        restartProcess()
        assertEquals(TimerPhase.FINISHED, state.timer.phase)
        assertTrue(alarmRings)
    }

    @Test
    fun `dawno zakonczony minutnik nie dzwoni po restarcie`() {
        IslandPreferences(context).saveTimers(listOf(SavedTimer(300_000L, endsAt = System.currentTimeMillis() - 11 * 60_000L)))
        restartProcess()
        assertEquals(TimerInfo(), state.timer)
        assertFalse(alarmRings)
        assertEquals(emptyList<SavedTimer>(), saved)
    }

    // --- Kilka naraz ---

    @Test
    fun `minutniki dzialaja obok siebie i kazdy dzwoni o swojej porze`() {
        repository.startTimer(60_000L, "Herbata")
        repository.startTimer(20_000L, " Jajka ")
        assertEquals(listOf("Herbata", "Jajka"), state.timers.map { it.label })
        assertEquals("najbliższy końca jest na wyspie", "Jajka", state.timer.label)

        pass(20_000L)
        assertEquals(TimerPhase.FINISHED, state.timer.phase)
        assertTrue(alarmRings)
        repository.stopTimer()
        assertFalse(alarmRings)
        assertEquals(listOf("Herbata"), state.timers.map { it.label })

        pass(40_000L)
        assertEquals(TimerPhase.FINISHED, state.timer.phase)
        assertTrue(alarmRings)
    }

    @Test
    fun `polecenia dotycza wybranego minutnika`() {
        repository.startTimer(60_000L, "a")
        repository.startTimer(90_000L, "b")
        val (a, b) = state.timers.map { it.id }
        repository.toggleTimer(b)
        assertEquals(listOf(TimerPhase.RUNNING, TimerPhase.PAUSED), state.timers.map { it.phase })
        repository.addToTimer(60_000L, a)
        assertEquals(listOf(120_000L, 90_000L), state.timers.map { it.totalMs })
        repository.stopTimer(a)
        assertEquals(listOf("b"), state.timers.map { it.label })
        pass(300_000L)
        assertFalse(alarmRings)
    }

    @Test
    fun `ponad limit nowy minutnik nie powstaje`() {
        repeat(IslandRepository.MAX_TIMERS) { assertTrue(repository.startTimer(60_000L)) }
        assertFalse(repository.startTimer(60_000L))
        assertEquals(IslandRepository.MAX_TIMERS, state.timers.size)
    }

    @Test
    fun `restart zachowuje nazwy i wstrzymane minutniki`() {
        repository.startTimer(600_000L, "Ciasto")
        repository.startTimer(60_000L, "Pranie")
        repository.toggleTimer(state.timers[1].id)
        restartProcess()
        assertEquals(listOf("Ciasto", "Pranie"), state.timers.map { it.label })
        assertEquals(listOf(TimerPhase.RUNNING, TimerPhase.PAUSED), state.timers.map { it.phase })
        assertEquals(60_000L, state.timers[1].pausedRemainingMs)
    }

    @Test
    fun `minutnik zapisany przez starsza wersje dziala dalej`() {
        context.getSharedPreferences("pixel_island_prefs", Context.MODE_PRIVATE).edit()
            .putLong("timerEndsAt", System.currentTimeMillis() + 120_000L).putLong("timerTotalMs", 300_000L).commit()
        restartProcess()
        assertEquals(1, state.timers.size)
        assertEquals(300_000L, state.timer.totalMs)
        assertTrue("zostało $remaining", remaining in 60_000L..120_000L)
        repository.stopTimer()
        restartProcess()
        assertEquals(TimerInfo(), state.timer)
    }

    // --- Stoper ---

    @Test
    fun `stoper przezywa restart procesu`() {
        repository.toggleStopwatch()
        pass(5_000L)
        repository.recordLap()
        repository.toggleStopwatch()
        restartProcess()
        assertEquals(StopwatchInfo(accumulatedMs = 5_000L, laps = listOf(5_000L)), state.stopwatch.copy(startedElapsed = 0L))

        repository.toggleStopwatch()
        restartProcess()
        assertTrue(state.stopwatch.isRunning)
        assertTrue(state.stopwatch.elapsedAt(SystemClock.elapsedRealtime()) in 5_000L..65_000L)
        repository.resetStopwatch()
        restartProcess()
        assertEquals(StopwatchInfo(), state.stopwatch)
    }

    @Test
    fun `stoper nie liczy czasu w pauzie`() {
        repository.toggleStopwatch()
        pass(5_000L)
        repository.toggleStopwatch()
        pass(60_000L)
        assertEquals(5_000L, state.stopwatch.elapsedAt(SystemClock.elapsedRealtime()))
        repository.toggleStopwatch()
        pass(2_000L)
        assertEquals(7_000L, state.stopwatch.elapsedAt(SystemClock.elapsedRealtime()))
    }

    @Test
    fun `miedzyczasy ida od najnowszego i tylko gdy stoper dziala`() {
        repository.recordLap()
        assertEquals(emptyList<Long>(), state.stopwatch.laps)
        repository.toggleStopwatch()
        pass(1_000L)
        repository.recordLap()
        pass(2_000L)
        repository.recordLap()
        assertEquals(listOf(3_000L, 1_000L), state.stopwatch.laps)
        repository.resetStopwatch()
        assertEquals(StopwatchInfo(), state.stopwatch)
    }
}
