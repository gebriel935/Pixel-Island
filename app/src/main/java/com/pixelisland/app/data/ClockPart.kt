package com.pixelisland.app.data

import android.os.SystemClock
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.system.TimerAlarm
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Minutnik i stoper. */
internal class ClockPart(private val store: IslandStore) {

    private lateinit var alarm: TimerAlarm
    private var timerJob: Job? = null

    fun load(newAlarm: TimerAlarm) {
        timerJob?.cancel()
        alarm = newAlarm
        restoreTimer()
    }

    // --- Minutnik ---

    fun startTimer(durationMs: Long) {
        if (durationMs <= 0L) return
        alarm.silence()
        runTimer(totalMs = durationMs, remainingMs = durationMs)
    }

    fun addToTimer(extraMs: Long) {
        val timer = store.current.timer
        val now = SystemClock.elapsedRealtime()
        when (timer.phase) {
            TimerPhase.IDLE, TimerPhase.FINISHED -> startTimer(extraMs)
            TimerPhase.RUNNING -> runTimer(timer.totalMs + extraMs, timer.remainingAt(now) + extraMs)
            TimerPhase.PAUSED -> store.update {
                it.copy(
                    timer = timer.copy(
                        totalMs = timer.totalMs + extraMs,
                        pausedRemainingMs = timer.pausedRemainingMs + extraMs,
                    ),
                )
            }
        }
    }

    fun toggleTimer() {
        val timer = store.current.timer
        when (timer.phase) {
            TimerPhase.RUNNING -> {
                val remaining = timer.remainingAt(SystemClock.elapsedRealtime())
                stopTicking()
                store.update {
                    it.copy(timer = timer.copy(phase = TimerPhase.PAUSED, pausedRemainingMs = remaining))
                }
            }
            TimerPhase.PAUSED -> runTimer(timer.totalMs, timer.pausedRemainingMs)
            TimerPhase.IDLE, TimerPhase.FINISHED -> Unit
        }
    }

    /** Zeruje minutnik, a jeśli dzwoni, wycisza alarm. */
    fun stopTimer() {
        stopTicking()
        alarm.silence()
        store.update { it.copy(timer = TimerInfo()) }
    }

    private fun runTimer(totalMs: Long, remainingMs: Long) {
        stopTicking()
        val deadline = SystemClock.elapsedRealtime() + remainingMs
        store.update {
            it.copy(timer = TimerInfo(TimerPhase.RUNNING, totalMs = totalMs, deadlineElapsed = deadline))
        }
        store.preferences.saveTimer(System.currentTimeMillis() + remainingMs, totalMs)
        // Alarm systemowy budzi telefon przy zgaszonym ekranie; korutyna jest dokładniejsza, gdy ekran świeci.
        alarm.schedule(deadline, ::finishTimer)
        timerJob = store.scope.launch {
            delay(remainingMs)
            finishTimer()
        }
    }

    private fun finishTimer() {
        if (store.current.timer.phase != TimerPhase.RUNNING) return
        stopTicking()
        store.update { it.copy(timer = it.timer.copy(phase = TimerPhase.FINISHED)) }
        if (!store.current.replying) store.collapse()
        alarm.ring()
    }

    private fun stopTicking() {
        timerJob?.cancel()
        alarm.cancelSchedule()
        store.preferences.clearTimer()
    }

    private fun restoreTimer() {
        val (endsAt, totalMs) = store.preferences.loadTimer() ?: return
        val remaining = endsAt - System.currentTimeMillis()
        when {
            remaining > 0L -> runTimer(totalMs, remaining.coerceAtMost(totalMs))
            remaining > -MISSED_WINDOW_MS -> {
                store.update { it.copy(timer = TimerInfo(TimerPhase.RUNNING, totalMs)) }
                finishTimer()
            }
            else -> store.preferences.clearTimer()
        }
    }

    // --- Stoper ---

    fun toggleStopwatch() {
        val now = SystemClock.elapsedRealtime()
        store.update {
            val watch = it.stopwatch
            it.copy(
                stopwatch = if (watch.isRunning) {
                    watch.copy(isRunning = false, accumulatedMs = watch.elapsedAt(now))
                } else {
                    watch.copy(isRunning = true, startedElapsed = now)
                },
            )
        }
    }

    fun recordLap() {
        val now = SystemClock.elapsedRealtime()
        store.update {
            if (!it.stopwatch.isRunning) return@update it
            it.copy(stopwatch = it.stopwatch.copy(laps = listOf(it.stopwatch.elapsedAt(now)) + it.stopwatch.laps))
        }
    }

    fun resetStopwatch() = store.update { it.copy(stopwatch = StopwatchInfo()) }

    private companion object {
        const val MISSED_WINDOW_MS = 10 * 60_000L
    }
}
