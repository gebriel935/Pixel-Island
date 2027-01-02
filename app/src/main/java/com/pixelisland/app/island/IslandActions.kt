package com.pixelisland.app.island

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import com.pixelisland.app.IslandAccessibilityService
import com.pixelisland.app.MainActivity
import com.pixelisland.app.MediaNotificationListener
import com.pixelisland.app.data.IslandRepository
import com.pixelisland.app.model.CalendarInfo
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.IslandActivity
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationAction
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.system.ReminderNotifier
import com.pixelisland.app.system.openActivity
import com.pixelisland.app.system.openApp
import com.pixelisland.app.system.send
import com.pixelisland.app.system.sendFromIsland

/** Co się dzieje po dotknięciu wyspy. Podgląd w ustawieniach używa pustej wersji. */
interface IslandActions {
    /** Zrzut ekranu i blokada wymagają usługi ułatwień dostępu, więc w trybie zapasowym ich nie ma. */
    val hasSystemButtons: Boolean get() = true

    fun expand(panel: IslandPanel? = null) {}
    fun collapse() {}
    fun movePanel(step: Int) {}
    fun dismissPopup() {}
    fun openSettings() {}
    fun openActivity(activity: IslandActivity, state: IslandState) {}
    fun openNotification(notification: NotificationInfo) {}
    fun runAction(notification: NotificationInfo, action: NotificationAction) {}
    fun startReply() {}
    fun cancelReply() {}
    fun startSnooze() {}
    fun cancelSnooze() {}
    fun snooze(notification: NotificationInfo, durationMs: Long) {}
    fun sendReply(notification: NotificationInfo, text: String) {}
    fun answer(call: CallInfo) {}
    fun decline(call: CallInfo) {}
    fun openCall(call: CallInfo) {}
    fun openNavigation(navigation: NavigationInfo) {}
    fun openLive(live: LiveInfo) {}
    fun runLiveAction(action: NotificationAction) {}
    fun openApp(packageName: String) {}
    fun playPause() {}
    fun nextTrack() {}
    fun previousTrack() {}
    fun seekTo(positionMs: Long) {}
    fun customMedia(actionId: String) {}
    fun startMusicSleep(durationMs: Long) {}
    fun stopMusicSleep() {}
    fun setTorch(on: Boolean) {}
    fun setTorchLevel(level: Int) {}
    fun takeScreenshot() {}
    fun lockScreen() {}
    fun startTimer(durationMs: Long) {}
    fun addMinute(timerId: Int) {}
    fun toggleTimer(timerId: Int) {}
    fun stopTimer(timerId: Int) {}
    fun startReminder() {}
    fun cancelReminder() {}
    fun addReminder(text: String, at: Long) {}
    fun openEvent(event: CalendarInfo) {}
    fun toggleStopwatch() {}
    fun recordLap() {}
    fun resetStopwatch() {}
}

object NoIslandActions : IslandActions

class SystemIslandActions(
    private val context: Context,
    override val hasSystemButtons: Boolean,
) : IslandActions {

    private val repository = IslandRepository
    private val handler = Handler(Looper.getMainLooper())

    override fun expand(panel: IslandPanel?) = repository.expand(panel)
    override fun collapse() = repository.collapse()
    override fun movePanel(step: Int) = repository.movePanel(step)
    override fun dismissPopup() = repository.dismissPopup()

    override fun openSettings() = openScreen(null)

    private fun openScreen(tab: String?) {
        repository.collapse()
        context.openActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, tab))
    }

    override fun openActivity(activity: IslandActivity, state: IslandState) {
        when (activity) {
            IslandActivity.CALL -> openCall(state.call)
            IslandActivity.NAVIGATION -> openNavigation(state.navigation)
            IslandActivity.LIVE -> state.live?.let(::openLive)
            IslandActivity.MEDIA -> openApp(state.media.packageName)
            IslandActivity.CALENDAR -> openEvent(state.calendar)
            IslandActivity.TIMER, IslandActivity.STOPWATCH -> openScreen(MainActivity.TAB_CLOCK)
            // Latarka nie ma własnej aplikacji, więc pokazujemy jej panel.
            IslandActivity.TORCH -> expand(IslandPanel.TORCH)
        }
    }

    override fun openNotification(notification: NotificationInfo) {
        val current = refreshed(notification)
        val opened = current.contentIntent?.sendFromIsland(context) == true
        if (!opened && !notification.isSample) context.openApp(notification.packageName)
        if (opened && current.autoCancel) {
            // Systemowe powiadomienie znika po otwarciu, tak jak po dotknięciu go na liście.
            MediaNotificationListener.instance?.cancelNotification(notification.key)
        }
        finishNotification(notification)
    }

    private fun refreshed(notification: NotificationInfo): NotificationInfo =
        MediaNotificationListener.instance?.refreshed(notification) ?: notification

    override fun runAction(notification: NotificationInfo, action: NotificationAction) {
        val current = refreshed(notification).actions.firstOrNull { it.label == action.label } ?: action
        current.intent.sendFromIsland(context)
        finishNotification(notification)
    }

    private fun finishNotification(notification: NotificationInfo) {
        repository.clearNotification(notification.key)
        repository.collapse()
    }

    override fun startReply() = repository.startReply()
    override fun cancelReply() = repository.cancelReply()
    override fun startSnooze() = repository.startSnooze()
    override fun cancelSnooze() = repository.cancelSnooze()

    override fun snooze(notification: NotificationInfo, durationMs: Long) {
        val done = notification.isSample ||
            // Tego przypomnienia telefon nie zna, więc odkładamy je sami.
            notification.key.startsWith(ReminderNotifier.ISLAND_KEY) &&
            repository.addReminder(notification.title, System.currentTimeMillis() + durationMs) ||
            MediaNotificationListener.instance?.snooze(notification.key, durationMs) == true
        repository.finishSnooze(notification.key, done)
    }

    override fun sendReply(notification: NotificationInfo, text: String) {
        val message = text.trim()
        if (message.isEmpty()) return
        repository.finishReply(sent = notification.isSample || refreshed(notification).reply?.send(context, message) == true)
    }

    override fun answer(call: CallInfo) {
        if (call.isSample) repository.answerSample() else call.answerIntent?.sendFromIsland(context)
    }

    override fun decline(call: CallInfo) {
        // Prawdziwa rozmowa zniknie, gdy telefon usunie jej powiadomienie. Nie udajemy, że się zakończyła.
        if (call.isSample) repository.clearCall() else call.declineIntent?.sendFromIsland(context)
    }

    override fun openCall(call: CallInfo) = openAndCollapse(call.contentIntent, null)

    override fun openNavigation(navigation: NavigationInfo) {
        openAndCollapse(navigation.contentIntent, navigation.packageName)
        repository.dismissPopup()
    }

    override fun openLive(live: LiveInfo) = openAndCollapse(live.contentIntent, live.packageName)

    override fun runLiveAction(action: NotificationAction) {
        action.intent.sendFromIsland(context)
    }

    override fun openApp(packageName: String) {
        if (context.openApp(packageName)) repository.collapse()
    }

    private fun openAndCollapse(intent: PendingIntent?, fallbackPackage: String?) {
        val opened = intent?.sendFromIsland(context) == true
        if (!opened && !fallbackPackage.isNullOrBlank()) context.openApp(fallbackPackage)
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

    override fun customMedia(actionId: String) {
        repository.mediaControls?.custom(actionId)
    }

    override fun startMusicSleep(durationMs: Long) = repository.startMusicSleep(durationMs)
    override fun stopMusicSleep() = repository.stopMusicSleep()

    override fun setTorch(on: Boolean) {
        repository.torchControls?.setOn(on)
    }

    override fun setTorchLevel(level: Int) {
        repository.torchControls?.setLevel(level)
    }

    override fun takeScreenshot() {
        // Najpierw wyspa się zwija, żeby panel nie zasłonił tego, co ma być na zrzucie.
        repository.collapse()
        handler.postDelayed(IslandAccessibilityService::takeScreenshot, COLLAPSE_TIME_MS)
    }

    override fun lockScreen() {
        repository.collapse()
        IslandAccessibilityService.lockScreen()
    }

    override fun startTimer(durationMs: Long) {
        repository.startTimer(durationMs)
        repository.expand(IslandPanel.TIMER)
    }

    override fun addMinute(timerId: Int) = repository.addToTimer(60_000L, timerId)
    override fun toggleTimer(timerId: Int) = repository.toggleTimer(timerId)
    override fun stopTimer(timerId: Int) = repository.stopTimer(timerId)

    override fun startReminder() = repository.startReminder()
    override fun cancelReminder() = repository.expand(IslandPanel.QUICK)

    override fun addReminder(text: String, at: Long) {
        if (repository.addReminder(text, at)) repository.confirmReminder()
    }

    override fun openEvent(event: CalendarInfo) {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId)
        repository.collapse()
        context.openActivity(
            Intent(Intent.ACTION_VIEW, uri)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.beginAt)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endAt),
        )
    }

    override fun toggleStopwatch() {
        val starting = !repository.state.value.stopwatch.isActive
        repository.toggleStopwatch()
        if (starting) repository.expand(IslandPanel.STOPWATCH)
    }

    override fun recordLap() = repository.recordLap()
    override fun resetStopwatch() = repository.resetStopwatch()

    private companion object {
        const val COLLAPSE_TIME_MS = 650L
    }
}
