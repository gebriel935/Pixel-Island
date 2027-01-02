package com.pixelisland.app.data

import android.os.SystemClock
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.system.TimerAlarm
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Minutniki i stoper. */
internal class ClockPart(private val store: IslandStore) {

    private lateinit var alarm: TimerAlarm
    private var timerJob: Job? = null

    fun load(newAlarm: TimerAlarm) {
        timerJob?.cancel()
        alarm = newAlarm
        restoreTimers()
        restoreStopwatch()
    }

    // --- Minutniki ---

    /** Dodaje minutnik obok już działających. @return `false`, gdy jest ich za dużo albo czas jest zerowy */
    fun startTimer(durationMs: Long, label: String = ""): Boolean {
        if (durationMs <= 0L) return false
        dismissFinished()
        val timers = store.current.timers
        if (timers.size >= MAX_TIMERS) return false
        val id = (timers.maxOfOrNull { it.id } ?: 0) + 1
        change(timers + running(id, label.trim().take(LABEL_LIMIT), durationMs, durationMs))
        return true
    }

    fun addToTimer(extraMs: Long, id: Int) {
        val timer = find(id)
        val now = SystemClock.elapsedRealtime()
        when (timer?.phase) {
            null, TimerPhase.IDLE -> startTimer(extraMs)
            TimerPhase.FINISHED -> startTimer(extraMs, timer.label)
            TimerPhase.RUNNING ->
                replace(running(id, timer.label, timer.totalMs + extraMs, timer.remainingAt(now) + extraMs))
            TimerPhase.PAUSED -> replace(
                timer.copy(totalMs = timer.totalMs + extraMs, pausedRemainingMs = timer.pausedRemainingMs + extraMs),
            )
        }
    }

    fun toggleTimer(id: Int) {
        val timer = find(id) ?: return
        when (timer.phase) {
            TimerPhase.RUNNING -> replace(
                timer.copy(
                    phase = TimerPhase.PAUSED,
                    pausedRemainingMs = timer.remainingAt(SystemClock.elapsedRealtime()),
                ),
            )
            TimerPhase.PAUSED -> replace(running(id, timer.label, timer.totalMs, timer.pausedRemainingMs))
            TimerPhase.IDLE, TimerPhase.FINISHED -> Unit
        }
    }

    /** Usuwa minutnik, a jeśli dzwoni, wycisza alarm. */
    fun stopTimer(id: Int) {
        if (find(id)?.phase == TimerPhase.FINISHED) dismissFinished() else change(store.current.timers.filterNot { it.id == id })
    }

    /** Wycisza alarm i usuwa wszystkie zakończone minutniki. */
    fun dismissFinished() {
        alarm.silence()
        if (store.current.timers.any { it.phase == TimerPhase.FINISHED }) {
            change(store.current.timers.filterNot { it.phase == TimerPhase.FINISHED })
        }
    }

    /** Wywołuje je zarówno alarm systemu, jak i korutyna, więc drugie wywołanie nic już nie robi. */
    fun onAlarm() {
        val now = SystemClock.elapsedRealtime()
        val done = store.current.timers.filter { it.phase == TimerPhase.RUNNING && it.deadlineElapsed <= now }
        if (done.isEmpty()) return schedule()
        val ids = done.map { it.id }.toSet()
        change(store.current.timers.map { if (it.id in ids) it.copy(phase = TimerPhase.FINISHED) else it })
        if (!store.current.replying) store.collapse()
        alarm.ring(done.firstOrNull { it.label.isNotEmpty() }?.label.orEmpty())
    }

    private fun find(id: Int): TimerInfo? = store.current.timers.firstOrNull { it.id == id }

    private fun running(id: Int, label: String, totalMs: Long, remainingMs: Long) = TimerInfo(
        phase = TimerPhase.RUNNING,
        totalMs = totalMs,
        deadlineElapsed = SystemClock.elapsedRealtime() + remainingMs,
        id = id,
        label = label,
    )

    private fun replace(timer: TimerInfo) = change(store.current.timers.map { if (it.id == timer.id) timer else it })

    private fun change(timers: List<TimerInfo>) {
        store.update { it.copy(timers = timers) }
        val now = SystemClock.elapsedRealtime()
        store.preferences.saveTimers(
            timers.mapNotNull {
                when (it.phase) {
                    TimerPhase.RUNNING ->
                        SavedTimer(it.totalMs, endsAt = System.currentTimeMillis() + it.deadlineElapsed - now, label = it.label)
                    TimerPhase.PAUSED -> SavedTimer(it.totalMs, pausedRemainingMs = it.pausedRemainingMs, label = it.label)
                    TimerPhase.IDLE, TimerPhase.FINISHED -> null
                }
            },
        )
        schedule()
    }

    /** Czekamy tylko na najbliższy koniec. Alarm budzi telefon, a korutyna jest dokładniejsza, gdy ekran świeci. */
    private fun schedule() {
        timerJob?.cancel()
        val deadline = store.current.timers.filter { it.phase == TimerPhase.RUNNING }.minOfOrNull { it.deadlineElapsed }
        if (deadline == null) return alarm.cancelSchedule()
        alarm.schedule(deadline)
        timerJob = store.scope.launch {
            delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1L))
            onAlarm()
        }
    }

    private fun restoreTimers() {
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val timers = store.preferences.loadTimers().mapIndexedNotNull { index, saved ->
            val remaining = (saved.endsAt - now).coerceAtMost(saved.totalMs)
            when {
                saved.endsAt == 0L ->
                    TimerInfo(TimerPhase.PAUSED, saved.totalMs, 0L, saved.pausedRemainingMs, index + 1, saved.label)
                // Ten, który skończył się przed chwilą, zadzwoni zaraz po starcie, a dawno zakończony przepada.
                remaining > -MISSED_WINDOW_MS ->
                    TimerInfo(TimerPhase.RUNNING, saved.totalMs, elapsed + remaining, 0L, index + 1, saved.label)
                else -> null
            }
        }
        change(timers)
        onAlarm()
    }

    // --- Stoper ---

    fun toggleStopwatch() {
        val now = SystemClock.elapsedRealtime()
        changeStopwatch { watch ->
            if (watch.isRunning) {
                watch.copy(isRunning = false, accumulatedMs = watch.elapsedAt(now))
            } else {
                watch.copy(isRunning = true, startedElapsed = now)
            }
        }
    }

    fun recordLap() {
        val now = SystemClock.elapsedRealtime()
        changeStopwatch { if (it.isRunning) it.copy(laps = listOf(it.elapsedAt(now)) + it.laps) else it }
    }

    fun resetStopwatch() = changeStopwatch { StopwatchInfo() }

    private fun changeStopwatch(change: (StopwatchInfo) -> StopwatchInfo) {
        store.update { it.copy(stopwatch = change(it.stopwatch)) }
        val watch = store.current.stopwatch
        val startedAt = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - watch.startedElapsed)
        store.preferences.saveStopwatch(if (watch.isRunning) startedAt else 0L, watch.accumulatedMs, watch.laps)
    }

    private fun restoreStopwatch() {
        val (startedAt, accumulatedMs, laps) = store.preferences.loadStopwatch() ?: return
        val started = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - startedAt)
        store.update {
            it.copy(
                stopwatch = StopwatchInfo(
                    isRunning = startedAt > 0L,
                    startedElapsed = if (startedAt > 0L) started else 0L,
                    accumulatedMs = accumulatedMs,
                    laps = laps,
                ),
            )
        }
    }

    companion object {
        /** Tyle mieści się w panelu wyspy bez przewijania. */
        const val MAX_TIMERS = 5
        const val LABEL_LIMIT = 30
        private const val MISSED_WINDOW_MS = 10 * 60_000L
    }
}
