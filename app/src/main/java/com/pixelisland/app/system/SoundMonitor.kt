package com.pixelisland.app.system

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.RingerMode

/** Dzwonek, wibracje, Nie przeszkadzać i głośność multimediów. Tylko odczyt, bez dodatkowych zgód. */
class SoundMonitor(private val context: Context) {

    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private var focusChangedAt = 0L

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
                    val before = intent.getIntExtra(EXTRA_PREVIOUS, -1)
                    readVolume(announce = intent.getIntExtra(EXTRA_VALUE, -1) != before)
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
    }

    fun stop() = context.unregisterReceiver(receiver)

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
        IslandRepository.setVolume(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max, announce)
    }

    private companion object {
        // Nieudokumentowane, ale stabilne od lat. Gdyby zniknęły, po prostu nie będzie paska głośności.
        const val ACTION_VOLUME = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val EXTRA_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        const val EXTRA_PREVIOUS = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
    }
}
