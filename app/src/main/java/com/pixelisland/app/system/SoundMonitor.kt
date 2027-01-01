package com.pixelisland.app.system

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.RingerMode

/** Dzwonek, wibracje, Nie przeszkadzać i głośność multimediów. Tylko odczyt, bez dodatkowych zgód. */
class SoundMonitor(private val context: Context) {

    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private var focusChangedAt = 0L
    private var lastVolume = -1

    // Zapas na wypadek, gdyby system nie przysłał nieudokumentowanego komunikatu o głośności:
    // każda jej zmiana i tak trafia chwilę później do ustawień systemu.
    private val settingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (uri?.lastPathSegment?.startsWith("volume_music") == true) readVolume(announce = true)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    // Nie przeszkadzać samo zmienia tryb dzwonka; wystarczy jeden komunikat.
                    val causedByFocus = SystemClock.elapsedRealtime() - focusChangedAt < 700L
                    readRinger(announce = !isInitialStickyBroadcast && !causedByFocus)
                }
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    focusChangedAt = SystemClock.elapsedRealtime()
                    readFocus(announce = true)
                }
                ACTION_VOLUME -> if (intent.getIntExtra(EXTRA_STREAM, -1) == AudioManager.STREAM_MUSIC) {
                    readVolume(announce = true)
                }
            }
        }
    }

    fun start() {
        readRinger(announce = false)
        readFocus(announce = false)
        readVolume(announce = false)
        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(ACTION_VOLUME)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, settingsObserver)
    }

    fun stop() {
        context.contentResolver.unregisterContentObserver(settingsObserver)
        context.unregisterReceiver(receiver)
    }

    private fun readRinger(announce: Boolean) {
        val mode = when (audio.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> RingerMode.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> RingerMode.VIBRATE
            else -> RingerMode.SOUND
        }
        IslandRepository.setRinger(mode, announce)
    }

    private fun readFocus(announce: Boolean) {
        val filter = notifications.currentInterruptionFilter
        val on = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        IslandRepository.setDoNotDisturb(on, announce)
    }

    private fun readVolume(announce: Boolean) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val changed = volume != lastVolume
        lastVolume = volume
        if (changed) Log.i(TAG, "Głośność: $volume z $max")
        IslandRepository.setVolume(volume.toFloat() / max, announce && changed)
    }

    private companion object {
        const val TAG = "PixelIsland"

        // Nieudokumentowane, ale stabilne od lat.
        const val ACTION_VOLUME = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
