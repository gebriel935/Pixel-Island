package com.pixelisland.app.system

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import android.util.Log
import androidx.core.content.ContextCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.logic.nextEvent
import com.pixelisland.app.logic.nextEventChange
import com.pixelisland.app.model.CalendarInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Najbliższe wydarzenie z kalendarza telefonu. Czyta tylko wtedy, gdy użytkownik to włączył i dał zgodę. */
class CalendarMonitor(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var readJob: Job? = null
    private var observing = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh(SETTLE_MS)
    }

    fun start() {
        scope.launch {
            IslandRepository.state.map { it.options.calendar }.distinctUntilChanged().collect { refresh() }
        }
    }

    fun stop() {
        scope.coroutineContext.cancelChildren()
        unobserve()
        IslandRepository.setCalendar(CalendarInfo())
    }

    /**
     * Po zmianie w kalendarzu, włączeniu ekranu i o porze, gdy coś się zmienia na wyspie.
     * Synchronizacja zgłasza wiele zmian naraz, więc [waitMs] zbiera je w jedno czytanie.
     */
    fun refresh(waitMs: Long = 0L) {
        readJob?.cancel()
        if (!IslandRepository.state.value.options.calendar || !canRead(context)) {
            unobserve()
            IslandRepository.setCalendar(CalendarInfo())
            return
        }
        observe()
        readJob = scope.launch {
            delay(waitMs)
            while (true) {
                val events = withContext(Dispatchers.IO) { readEvents() }
                val now = System.currentTimeMillis()
                val next = nextEvent(events, now)
                IslandRepository.setCalendar(next)
                val wait = if (next.exists) nextEventChange(next) - now else RECHECK_MS
                delay(wait.coerceIn(1_000L, RECHECK_MS))
            }
        }
    }

    private fun observe() {
        if (observing) return
        context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        observing = true
    }

    private fun unobserve() {
        if (observing) context.contentResolver.unregisterContentObserver(observer)
        observing = false
    }

    private fun readEvents(): List<CalendarInfo> {
        val now = System.currentTimeMillis()
        val uri = Instances.CONTENT_URI.buildUpon().let {
            ContentUris.appendId(it, now - LOOK_BACK_MS)
            ContentUris.appendId(it, now + LOOK_AHEAD_MS)
            it.build()
        }
        // Bez wydarzeń całodniowych, odwołanych, odrzuconych i z ukrytych kalendarzy.
        val selection = "${Instances.ALL_DAY}=0 AND ${Instances.VISIBLE}=1" +
            " AND (${Instances.STATUS} IS NULL OR ${Instances.STATUS}!=${Instances.STATUS_CANCELED})" +
            " AND ${Instances.SELF_ATTENDEE_STATUS}!=${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}"
        return try {
            context.contentResolver.query(uri, COLUMNS, selection, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            CalendarInfo(
                                eventId = cursor.getLong(0),
                                title = cursor.getString(1).orEmpty().trim(),
                                location = cursor.getString(2).orEmpty().trim(),
                                beginAt = cursor.getLong(3),
                                endAt = cursor.getLong(4),
                            ),
                        )
                    }
                }
            }.orEmpty()
        } catch (e: SecurityException) {
            Log.w(TAG, "Brak zgody na kalendarz", e)
            emptyList()
        } catch (e: RuntimeException) {
            // Kalendarz to osobna aplikacja: może być wyłączona albo odrzucić zapytanie.
            Log.w(TAG, "Kalendarz nie odpowiada", e)
            emptyList()
        }
    }

    companion object {
        private const val TAG = "PixelIsland"
        private const val SETTLE_MS = 1_000L
        private const val RECHECK_MS = 60 * 60_000L
        private const val LOOK_BACK_MS = 5 * 60_000L
        private const val LOOK_AHEAD_MS = 12 * 60 * 60_000L
        private val COLUMNS = arrayOf(
            Instances.EVENT_ID, Instances.TITLE, Instances.EVENT_LOCATION, Instances.BEGIN, Instances.END,
        )

        fun canRead(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
}
