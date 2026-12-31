package com.pixelisland.app.island

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.pixelisland.app.MainActivity
import com.pixelisland.app.MediaNotificationListener
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationAction
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.system.openActivity
import com.pixelisland.app.system.openApp
import com.pixelisland.app.system.sendFromIsland

/** Co się dzieje po dotknięciu wyspy. Podgląd w ustawieniach używa pustej wersji. */
interface IslandActions {
    fun toggleExpanded() {}
    fun expand() {}
    fun collapse() {}
    fun dismissPopup() {}
    fun openSettings() {}
    fun openNotification(notification: NotificationInfo) {}
    fun runAction(notification: NotificationInfo, action: NotificationAction) {}
    fun answer(call: CallInfo) {}
    fun decline(call: CallInfo) {}
    fun openCall(call: CallInfo) {}
    fun openNavigation(navigation: NavigationInfo) {}
    fun openPlayer(packageName: String) {}
    fun playPause() {}
    fun nextTrack() {}
    fun previousTrack() {}
    fun seekTo(positionMs: Long) {}
    fun startTimer(durationMs: Long) {}
    fun addMinute() {}
    fun toggleTimer() {}
    fun stopTimer() {}
    fun toggleStopwatch() {}
    fun recordLap() {}
    fun resetStopwatch() {}
}

object NoIslandActions : IslandActions

class SystemIslandActions(private val context: Context) : IslandActions {

    private val repository = IslandRepository

    override fun toggleExpanded() = repository.toggleExpanded()
    override fun expand() = repository.expand()
    override fun collapse() = repository.collapse()
    override fun dismissPopup() = repository.dismissPopup()

    override fun openSettings() {
        repository.collapse()
        context.openActivity(Intent(context, MainActivity::class.java))
    }

    override fun openNotification(notification: NotificationInfo) {
        val opened = notification.contentIntent?.sendFromIsland(context) == true
        if (!opened && !notification.isSample) context.openApp(notification.packageName)
        if (opened && notification.autoCancel) {
            // Systemowe powiadomienie znika po otwarciu, tak jak po dotknięciu go na liście.
            MediaNotificationListener.instance?.cancelNotification(notification.key)
        }
        finishNotification()
    }

    override fun runAction(notification: NotificationInfo, action: NotificationAction) {
        action.intent.sendFromIsland(context)
        finishNotification()
    }

    private fun finishNotification() {
        repository.clearNotification()
        repository.collapse()
    }

    override fun answer(call: CallInfo) {
        if (call.isSample) repository.answerSample() else call.answerIntent?.sendFromIsland(context)
    }

    override fun decline(call: CallInfo) {
        // Prawdziwa rozmowa zniknie, gdy telefon usunie jej powiadomienie. Nie udajemy, że się zakończyła.
        if (call.isSample) repository.clearCall() else call.declineIntent?.sendFromIsland(context)
    }

    override fun openCall(call: CallInfo) = openAndCollapse(call.contentIntent)

    override fun openNavigation(navigation: NavigationInfo) {
        if (navigation.contentIntent == null && navigation.packageName.isNotBlank()) {
            context.openApp(navigation.packageName)
        }
        openAndCollapse(navigation.contentIntent)
        repository.dismissPopup()
    }

    override fun openPlayer(packageName: String) {
        if (context.openApp(packageName)) repository.collapse()
    }

    private fun openAndCollapse(intent: PendingIntent?) {
        intent?.sendFromIsland(context)
        repository.collapse()
    }

    override fun playPause() {
        repository.mediaControls?.playPause()
    }

    override fun nextTrack() {
        repository.mediaControls?.next()
    }

    override fun previousTrack() {
        repository.mediaControls?.previous()
    }

    override fun seekTo(positionMs: Long) = repository.seekTo(positionMs)

    override fun startTimer(durationMs: Long) = repository.startTimer(durationMs)
    override fun addMinute() = repository.addToTimer(60_000L)
    override fun toggleTimer() = repository.toggleTimer()
    override fun stopTimer() = repository.stopTimer()
    override fun toggleStopwatch() = repository.toggleStopwatch()
    override fun recordLap() = repository.recordLap()
    override fun resetStopwatch() = repository.resetStopwatch()
}
