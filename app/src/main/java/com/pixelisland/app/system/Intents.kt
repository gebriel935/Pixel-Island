package com.pixelisland.app.system

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.pixelisland.app.model.ReplyTarget

private const val TAG = "PixelIsland"

/**
 * Uruchamia intencję innej aplikacji (np. otwarcie rozmowy z powiadomienia).
 * Od Androida 14 nadawca musi jawnie zgodzić się na otwarcie ekranu; bez tego [PendingIntent.send]
 * kończy się bez błędu, ale nic się nie otwiera.
 */
fun PendingIntent.sendFromIsland(context: Context): Boolean = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
        )
        send(context, 0, null, null, null, null, options.toBundle())
    } else {
        send()
    }
    true
} catch (e: PendingIntent.CanceledException) {
    Log.i(TAG, "Intencja z powiadomienia już wygasła", e)
    false
}

/** Odsyła odpowiedź do aplikacji dokładnie tak, jak robi to systemowa lista powiadomień. */
fun ReplyTarget.send(context: Context, text: String): Boolean {
    val answer = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
    val results = Bundle()
    inputs.filter { it.allowFreeFormInput }.forEach { results.putCharSequence(it.resultKey, text) }
    RemoteInput.addResultsToIntent(inputs.toTypedArray(), answer, results)
    RemoteInput.setResultsSource(answer, RemoteInput.SOURCE_FREE_FORM_INPUT)
    return try {
        intent.send(context, 0, answer)
        true
    } catch (e: PendingIntent.CanceledException) {
        Log.i(TAG, "Na to powiadomienie nie można już odpowiedzieć", e)
        false
    }
}

fun Context.openApp(packageName: String): Boolean {
    val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
    return openActivity(intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
}

fun Context.openActivity(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    Log.w(TAG, "Brak ekranu dla $intent", e)
    false
}
