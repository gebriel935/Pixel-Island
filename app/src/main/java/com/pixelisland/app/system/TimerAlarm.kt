package com.pixelisland.app.system

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pixelisland.app.MainActivity
import com.pixelisland.app.R
import com.pixelisland.app.data.IslandRepository

/**
 * Alarm minutnika. Dźwięk odtwarza system jako powiadomienie alarmowe, a nie aplikacja:
 * Android 17 po cichu wycisza dźwięk, który aplikacja sama odtwarza w tle.
 */
class TimerAlarm(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private var listener: AlarmManager.OnAlarmListener? = null

    /** Dokładny alarm budzi telefon co do sekundy. Bez zgody systemu zostaje zwykły, który może się spóźnić. */
    fun schedule(deadlineElapsed: Long, onFire: () -> Unit) {
        cancelSchedule()
        val newListener = AlarmManager.OnAlarmListener { onFire() }
        listener = newListener
        val type = AlarmManager.ELAPSED_REALTIME_WAKEUP
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExact(type, deadlineElapsed, ALARM_TAG, newListener, handler)
        } else {
            alarmManager.set(type, deadlineElapsed, ALARM_TAG, newListener, handler)
        }
    }

    fun cancelSchedule() {
        listener?.let(alarmManager::cancel)
        listener = null
    }

    /** Nie pozwala procesorowi zasnąć przez najwyżej [limitMs], także przy zgaszonym ekranie. */
    fun stayAwake(limitMs: Long) {
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, ALARM_TAG)
            .acquire(limitMs)
    }

    @SuppressLint("MissingPermission")
    fun ring() {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            // Bez zgody na powiadomienia nie ma dźwięku, ale telefon przynajmniej zawibruje.
            vibrator?.vibrate(VibrationEffect.createWaveform(VIBRATION + VIBRATION + VIBRATION, -1))
            return
        }
        createChannel()
        val stop = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, TimerActionReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_island)
            .setContentTitle(context.getString(R.string.timer_done_title))
            .setContentText(context.getString(R.string.timer_done_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setDeleteIntent(stop)
            .addAction(0, context.getString(R.string.timer_done_stop), stop)
            .setTimeoutAfter(RING_LIMIT_MS)
            .build()
        // Powtarzaj dźwięk, dopóki ktoś go nie wyłączy (najwyżej przez RING_LIMIT_MS).
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun silence() {
        vibrator?.cancel()
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.timer_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = VIBRATION
        }
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "timer_alarm"
        const val ALARM_TAG = "pixel-island:timer"
        const val NOTIFICATION_ID = 9002
        const val RING_LIMIT_MS = 60_000L
        val VIBRATION = longArrayOf(0, 400, 250, 400, 900)
    }
}

/** Przycisk „Wyłącz” i odrzucenie powiadomienia z alarmem. */
class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        IslandRepository.stopTimer()
    }
}
