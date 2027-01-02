package com.pixelisland.app.data

import android.os.SystemClock
import com.pixelisland.app.system.TimerAlarm
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Muzyka do snu: o wybranej porze ścisza to, co gra, zatrzymuje i przywraca dawną głośność. */
internal class MusicSleepPart(private val store: IslandStore, private val media: MediaPart) {

    private lateinit var alarm: TimerAlarm
    private var job: Job? = null
    private var restoreVolume: (() -> Unit)? = null

    val isFading: Boolean get() = restoreVolume != null

    fun load(newAlarm: TimerAlarm) {
        job?.cancel()
        restoreVolume = null
        alarm = newAlarm
        val endsAt = store.preferences.musicSleepEnd
        if (endsAt == 0L) return
        val remaining = endsAt - System.currentTimeMillis()
        when {
            remaining > 0L -> start(remaining.coerceAtMost(LONGEST_MS))
            // Pora minęła, gdy proces nie działał. Chwila zwłoki, aż odezwą się odtwarzacze.
            remaining > -MISSED_WINDOW_MS -> start(RECONNECT_MS)
            else -> store.preferences.musicSleepEnd = 0L
        }
    }

    fun start(durationMs: Long) {
        stop()
        if (durationMs <= 0L) return
        val deadline = SystemClock.elapsedRealtime() + durationMs
        store.update { it.copy(musicSleepAt = deadline) }
        store.preferences.musicSleepEnd = System.currentTimeMillis() + durationMs
        // Tak jak w minutniku: alarm budzi telefon, a korutyna jest dokładniejsza, gdy ekran świeci.
        alarm.schedule(deadline)
        job = store.scope.launch {
            delay(durationMs)
            fallAsleep()
        }
    }

    /** Odwołuje uciszenie, a jeśli już trwa, oddaje dawną głośność. */
    fun stop() {
        job?.cancel()
        restoreVolume?.invoke()
        restoreVolume = null
        forget()
    }

    private fun forget() {
        alarm.cancelSchedule()
        store.update { it.copy(musicSleepAt = 0L) }
        store.preferences.musicSleepEnd = 0L
    }

    fun onAlarm() {
        // Alarm systemu potrafi przyjść chwilę po odwołaniu, więc pora musi się zgadzać.
        if (SystemClock.elapsedRealtime() >= store.current.musicSleepAt) fallAsleep()
    }

    private fun fallAsleep() {
        if (store.current.musicSleepAt == 0L) return
        val waiting = job
        forget()
        val playing = media.controls?.playing()
        if (playing != null) {
            alarm.stayAwake(STEPS * STEP_MS + 3 * SETTLE_MS)
            val start = playing.volume
            restoreVolume = { if (playing.volume < start) playing.volume = start }
            job = store.scope.launch { fade(playing, start) }
        }
        waiting?.cancel()
    }

    private suspend fun fade(playing: PlayingMedia, start: Int) {
        var changed = false
        for (step in 1..STEPS) {
            // Zaokrąglamy w górę, więc zupełna cisza jest dopiero na końcu.
            val target = (start * (STEPS - step) + STEPS - 1) / STEPS
            if (target != playing.volume) playing.volume = target
            delay(STEP_MS)
            val now = playing.volume
            if (now > target) {
                // Telefon nie pozwala ściszać (np. stała głośność): zatrzymujemy bez ściszania.
                if (!changed && now == start) break
                // Ktoś podgłośnił, więc nie śpi. Muzyka gra dalej z jego głośnością.
                restoreVolume = null
                return
            }
            if (now < start) changed = true
        }
        playing.pause()
        // Najpierw musi zapaść cisza, inaczej ostatnia sekunda zabrzmi głośno.
        delay(SETTLE_MS)
        restoreVolume?.invoke()
        delay(SETTLE_MS)
        restoreVolume = null
    }

    private companion object {
        const val STEPS = 8
        const val STEP_MS = 1_500L
        const val SETTLE_MS = 1_500L
        const val RECONNECT_MS = 10_000L
        const val LONGEST_MS = 60 * 60_000L
        const val MISSED_WINDOW_MS = 10 * 60_000L
    }
}
