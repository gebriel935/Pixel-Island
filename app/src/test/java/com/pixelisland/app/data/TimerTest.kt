package com.pixelisland.app.data

import android.os.SystemClock
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerTest : RepositoryTest() {

    private val remaining: Long get() = state.timer.remainingAt(SystemClock.elapsedRealtime())
    private val saved: Pair<Long, Long>? get() = IslandPreferences(context).loadTimer()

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
        assertNull(saved)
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
        assertNull(saved)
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
        IslandPreferences(context).saveTimer(System.currentTimeMillis() - 60_000L, 300_000L)
        restartProcess()
        assertEquals(TimerPhase.FINISHED, state.timer.phase)
        assertTrue(alarmRings)
    }

    @Test
    fun `dawno zakonczony minutnik nie dzwoni po restarcie`() {
        IslandPreferences(context).saveTimer(System.currentTimeMillis() - 11 * 60_000L, 300_000L)
        restartProcess()
        assertEquals(TimerInfo(), state.timer)
        assertFalse(alarmRings)
        assertNull(saved)
    }

    // --- Stoper ---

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
