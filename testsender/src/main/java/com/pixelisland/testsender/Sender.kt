package com.pixelisland.testsender

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.util.Log
import android.widget.TextView

/** Ekran, który powinien się otworzyć po dotknięciu powiadomienia na wyspie. */
class OpenedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Otwarto: ${intent.getStringExtra("kind")}"
            textSize = 28f
            setPadding(60, 400, 60, 60)
        })
    }
}

/** Wysyła wybrany rodzaj zdarzenia: adb shell am broadcast -n …/.SendReceiver --es kind message */
class SendReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra("kind") ?: return
        Log.i(TAG, "kind=$kind")
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Testy", NotificationManager.IMPORTANCE_HIGH),
        )
        when (kind) {
            "message" -> manager.notify(1, message(context))
            "later" -> manager.notify(8, message(context))
            // To samo powiadomienie jeszcze raz, a stary odnośnik przestaje działać. Tak robi wiele komunikatorów.
            "repost" -> {
                open(context, "message").cancel()
                manager.notify(1, message(context))
            }
            "call" -> manager.notify(2, incomingCall(context))
            "missed" -> manager.notify(3, missedCall(context))
            "progress" -> manager.notify(4, progress(context))
            "navigation" -> manager.notify(5, navigation(context))
            "live" -> manager.notify(6, delivery(context))
            "download" -> manager.notify(7, download(context))
            "music" -> startMusic(context)
            "reply" -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_KEY)
                Log.i(TAG, "odpowiedz=[$text]")
                manager.cancel(1)
            }
            "clear" -> {
                manager.cancelAll()
                session?.release()
                session = null
            }
            else -> Log.i(TAG, "action=$kind")
        }
    }

    private fun base(context: Context, kind: String) = Notification.Builder(context, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_dialog_email)
        .setContentIntent(open(context, kind))
        .setAutoCancel(true)

    private fun open(context: Context, kind: String): PendingIntent = PendingIntent.getActivity(
        context,
        kind.hashCode(),
        Intent(context, OpenedActivity::class.java).putExtra("kind", kind),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, kind: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        kind.hashCode(),
        Intent(context, SendReceiver::class.java).putExtra("kind", kind),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Android dopisuje do tej intencji treść odpowiedzi, więc musi być modyfikowalna. */
    private fun replyAction(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        77,
        Intent(context, SendReceiver::class.java).putExtra("kind", "reply"),
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Aktywność na żywo taka, jaką wysyłają aplikacje dowozowe na Androidzie 16. */
    private fun delivery(context: Context): Notification = base(context, "live")
        .setOngoing(true)
        .setContentTitle("Kurier jest w drodze")
        .setContentText("Pizza z ulicy Długiej")
        .setProgress(100, 65, false)
        .addExtras(
            Bundle().apply {
                putBoolean("android.requestPromotedOngoing", true)
                putString("android.shortCriticalText", "8 min")
            },
        )
        .build()

    private fun download(context: Context): Notification = base(context, "download")
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentTitle("film.mp4")
        .setContentText("40 z 100 MB")
        .setProgress(100, 40, false)
        .build()

    private fun message(context: Context): Notification {
        val sender = Person.Builder().setName("Ania").setIcon(Icon.createWithBitmap(art(200, "A"))).build()
        return base(context, "message")
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setStyle(
                Notification.MessagingStyle(Person.Builder().setName("Ja").build())
                    .addMessage("Hej, będę za 10 minut. Zamówisz mi kawę i coś słodkiego?", System.currentTimeMillis(), sender),
            )
            .addAction(
                Notification.Action.Builder(null, "Odpowiedz", replyAction(context))
                    .addRemoteInput(RemoteInput.Builder(REPLY_KEY).setLabel("Odpowiedz").build())
                    .build(),
            )
            .addAction(Notification.Action.Builder(null, "Przeczytane", action(context, "read")).build())
            .build()
    }

    private fun incomingCall(context: Context): Notification {
        val caller = Person.Builder().setName("Marek Nowak").setImportant(true).build()
        return base(context, "call")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setFullScreenIntent(open(context, "call"), true)
            .setStyle(Notification.CallStyle.forIncomingCall(caller, action(context, "declined"), action(context, "answered")))
            .build()
    }

    /** Jak w Telefonie Google: przycisk „Oddzwoń” nie może zostać uznany za rozłączenie. */
    private fun missedCall(context: Context): Notification = base(context, "missed")
        .setCategory(Notification.CATEGORY_MISSED_CALL)
        .setContentTitle("Nieodebrane połączenie")
        .setContentText("Marek Nowak")
        .addAction(Notification.Action.Builder(null, "Oddzwoń", action(context, "called_back")).build())
        .build()

    private fun progress(context: Context): Notification = base(context, "progress")
        .setContentTitle("Pobieranie pliku")
        .setProgress(100, 40, false)
        .build()

    private fun navigation(context: Context): Notification = base(context, "navigation")
        .setCategory(Notification.CATEGORY_NAVIGATION)
        .setOngoing(true)
        .setContentTitle("250 m")
        .setContentText("Skręć w prawo w ulicę Marszałkowską")
        .setSubText("12 min")
        .build()

    private fun startMusic(context: Context) {
        session?.release()
        session = MediaSession(context.applicationContext, "test").apply {
            setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Nocny pociąg do Gdyni")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Zespół Testowy")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 214_000L)
                    .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art(600, ""))
                    .build(),
            )
            setCallback(object : MediaSession.Callback() {
                override fun onPause() = setState(PlaybackState.STATE_PAUSED, 80_000L)
                override fun onPlay() = setState(PlaybackState.STATE_PLAYING, 80_000L)
                override fun onSeekTo(pos: Long) {
                    Log.i(TAG, "action=seek:$pos")
                    setState(PlaybackState.STATE_PLAYING, pos)
                }
                override fun onSkipToNext() {
                    Log.i(TAG, "action=next")
                }
                override fun onCustomAction(action: String, extras: Bundle?) {
                    Log.i(TAG, "action=custom:$action")
                }
            })
            isActive = true
        }
        setState(PlaybackState.STATE_PLAYING, 71_000L)
    }

    private fun setState(state: Int, position: Long) {
        Log.i(TAG, "action=state:$state")
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_SKIP_TO_NEXT,
                )
                .addCustomAction("like", "Polub", android.R.drawable.btn_star)
                .setState(state, position, 1f)
                .build(),
        )
    }

    private fun art(size: Int, letter: String): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, size.toFloat(), size.toFloat(), Color.rgb(226, 74, 120), Color.rgb(74, 38, 120), Shader.TileMode.CLAMP,
        )
        canvas.drawPaint(paint)
        paint.shader = null
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * 0.5f
        canvas.drawText(letter, size / 2f, size * 0.68f, paint)
        return bitmap
    }

    private companion object {
        const val TAG = "TestSender"
        const val CHANNEL = "tests"
        const val REPLY_KEY = "odpowiedz"
        var session: MediaSession? = null
    }
}
