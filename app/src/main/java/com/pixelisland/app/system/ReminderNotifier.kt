package com.pixelisland.app.system

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pixelisland.app.MainActivity
import com.pixelisland.app.MediaNotificationListener
import com.pixelisland.app.R
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.ReminderInfo

/**
 * Przypomnienie jako powiadomienie telefonu: ma dźwięk, czeka na liście i da się je odłożyć jak każde inne.
 * Na wyspę trafia tą samą drogą co powiadomienia z innych aplikacji.
 */
class ReminderNotifier(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun show(reminder: ReminderInfo) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            // Bez zgody na powiadomienia zostaje sama wyspa i wibracja.
            context.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createOneShot(400L, VibrationEffect.DEFAULT_AMPLITUDE))
            showOnIsland(reminder)
            return
        }
        // Ważność „domyślna” oznacza dźwięk bez systemowego dymka: wyskakuje tylko wyspa.
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminders),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { enableVibration(true) },
        )
        val open = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_CLOCK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            context,
            reminder.id,
            Intent(context, ReminderDoneReceiver::class.java).putExtra(EXTRA_ID, reminder.id),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            TAG,
            reminder.id,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_island)
                .setContentTitle(reminder.text)
                .setContentText(context.getString(R.string.reminder))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.reminder_done), done)
                .build(),
        )
        // Bez dostępu do powiadomień wyspa sama by go nie zobaczyła.
        if (MediaNotificationListener.instance == null) showOnIsland(reminder)
    }

    private fun showOnIsland(reminder: ReminderInfo) = IslandRepository.postNotification(
        NotificationInfo(
            key = ISLAND_KEY + reminder.id,
            packageName = context.packageName,
            appName = context.getString(R.string.reminder),
            title = reminder.text,
            timestamp = System.currentTimeMillis(),
            hiddenOnLock = true,
        ),
        show = true,
    )

    companion object {
        const val CHANNEL_ID = "reminders"
        const val TAG = "reminder"
        const val EXTRA_ID = "id"

        /** Początek klucza przypomnienia, które jest tylko na wyspie, a nie na liście powiadomień. */
        const val ISLAND_KEY = "reminder:"
    }
}

/** Przycisk „Gotowe”. */
class ReminderDoneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationManagerCompat.from(context)
            .cancel(ReminderNotifier.TAG, intent.getIntExtra(ReminderNotifier.EXTRA_ID, 0))
    }
}
