package com.pixelisland.app.system

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.pixelisland.app.data.IslandRepository

/**
 * Stan blokady telefonu. Komunikaty systemu o włączeniu ekranu i odblokowaniu potrafią przyjść w złej
 * kolejności albo wcale, więc są tu tylko sygnałem, żeby zapytać system. Dopóki telefon wygląda na
 * zablokowany, a ekran świeci, pytamy co chwilę, dzięki czemu stary stan nie może zostać na dłużej.
 */
object LockMonitor {

    private const val INTERVAL_MS = 400L
    private const val TAG = "PixelIsland"

    private val handler = Handler(Looper.getMainLooper())
    private var next: Runnable? = null

    /** Wywoływać z głównego wątku. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        next?.let(handler::removeCallbacks)
        next = null

        val keyguard = app.getSystemService(KeyguardManager::class.java)
        val shown = keyguard.isKeyguardLocked
        // Rozpoznana twarz lub palec odblokowują telefon, choć ekran blokady może być jeszcze widoczny.
        val secured = shown && keyguard.isDeviceLocked
        if (IslandRepository.setLock(shown, secured)) {
            Log.i(TAG, "Blokada: ekran blokady=$shown, treść chroniona=$secured")
        }
        if (shown && app.getSystemService(PowerManager::class.java).isInteractive) {
            next = Runnable { refresh(app) }.also { handler.postDelayed(it, INTERVAL_MS) }
        }
    }
}
