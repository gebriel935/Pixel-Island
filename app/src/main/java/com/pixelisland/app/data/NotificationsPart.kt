package com.pixelisland.app.data

import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.shownNotification
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Powiadomienia, odpisywanie, historia i wyciszone aplikacje. */
internal class NotificationsPart(private val store: IslandStore, private val live: LivePart) {

    val history = MutableStateFlow<List<NotificationInfo>>(emptyList())
    val mutedPackages = MutableStateFlow<Set<String>>(emptySet())
    val knownPackages = MutableStateFlow<Set<String>>(emptySet())

    private var expiryJob: Job? = null

    fun load() {
        expiryJob?.cancel()
        history.value = store.preferences.loadHistory()
        mutedPackages.value = store.preferences.loadSet(IslandPreferences.KEY_MUTED)
        knownPackages.value = store.preferences.loadSet(IslandPreferences.KEY_KNOWN_APPS)
    }

    fun post(info: NotificationInfo, show: Boolean) {
        val options = store.current.options
        if (!options.notifications) return
        if (!info.isSample) {
            rememberApp(info.packageName)
            if (options.keepHistory) {
                // Każda wiadomość z rozmowy to osobny wpis, a cicha zmiana treści tylko poprawia poprzedni.
                saveHistory(listOf(info) + history.value.filterNot { if (show) it.isSameAs(info) else it.key == info.key })
            }
        }
        if (!show) return
        if (!info.isSample) {
            store.update { state ->
                state.copy(inbox = (state.inbox.filterNot { it.key == info.key } + info).takeLast(INBOX_LIMIT))
            }
        }
        // W trakcie pisania i odkładania nie podmieniamy rozmowy, bo wybór dotyczyłby kogoś innego.
        if ((store.current.replying || store.current.snoozing) && store.current.notification?.key != info.key) return
        store.update { it.copy(notification = info) }
        expireLater(info)
        when {
            store.current.expanded -> Unit
            options.expandOnNotification -> store.expand(IslandPanel.NOTIFICATION)
            else -> store.showPopup(IslandPopup.NOTIFICATION, 6_000L)
        }
    }

    /** Powiadomienie, które przyszło, gdy wyspa nie działała: trafia do historii, ale nie wyskakuje. */
    fun remember(info: NotificationInfo) {
        val options = store.current.options
        if (!options.notifications) return
        rememberApp(info.packageName)
        if (!options.keepHistory || info.timestamp <= store.preferences.historyClearedAt) return
        if (history.value.any { it.isSameAs(info) }) return
        saveHistory((history.value + info).sortedByDescending { it.timestamp })
    }

    private fun saveHistory(items: List<NotificationInfo>) {
        history.value = items.take(HISTORY_LIMIT)
        store.preferences.saveHistory(history.value)
    }

    private fun NotificationInfo.isSameAs(other: NotificationInfo): Boolean =
        key == other.key && title == other.title && text == other.text

    /** Po kilku minutach wiadomość przestaje zasłaniać szybki panel. Nieotwarta czeka obok niego. */
    private fun expireLater(info: NotificationInfo) {
        expiryJob?.cancel()
        expiryJob = store.scope.launch {
            delay(LIFETIME_MS)
            store.state.first { !it.expanded }
            if (store.current.notification === info) hide()
        }
    }

    /** Powiadomienie wybrane przesunięciem jest na wierzchu tylko do zamknięcia wyspy. */
    fun onBrowsed() {
        if (store.current.panel != IslandPanel.NOTIFICATION) return
        expiryJob?.cancel()
        expiryJob = store.scope.launch {
            store.state.first { !it.expanded }
            hide()
        }
    }

    /** Zostawia tylko te, które nadal są w telefonie (część mogła zniknąć, gdy usługa nie działała). */
    fun keepOnly(keys: Set<String>) =
        store.update { state -> state.copy(inbox = state.inbox.filter { it.key in keys }) }

    /** Rozmowy, nawigacja i aktywności na żywo też pochodzą z powiadomień, więc znikają razem z nimi. */
    fun onRemoved(key: String) {
        live.remove(key)
        store.update { state -> state.copy(inbox = state.inbox.filterNot { it.key == key }) }
        // Nie zabieramy pola odpowiedzi w trakcie pisania, nawet gdy powiadomienie zniknie z listy.
        if (store.current.replying && store.current.notification?.key == key) return
        store.update {
            it.copy(
                notification = it.notification?.takeUnless { shown -> shown.key == key },
                snoozing = it.snoozing && it.notification?.key != key,
                call = if (it.call.key == key) CallInfo() else it.call,
                navigation = if (it.navigation.key == key) NavigationInfo() else it.navigation,
            )
        }
        if (store.current.popup == IslandPopup.NOTIFICATION && store.current.notification == null) store.dismissPopup()
    }

    /** Załatwione powiadomienie znika z wyspy całkiem. */
    fun clear(key: String) {
        store.update { state -> state.copy(inbox = state.inbox.filterNot { it.key == key }) }
        if (store.current.notification?.key == key) hide()
    }

    private fun hide() {
        store.update { it.copy(notification = null, snoozing = false) }
        if (store.current.popup == IslandPopup.NOTIFICATION) store.dismissPopup()
    }

    fun clearHistory() {
        history.value = emptyList()
        store.preferences.saveHistory(emptyList())
        store.preferences.historyClearedAt = System.currentTimeMillis()
    }

    fun setMuted(packageName: String, muted: Boolean) {
        mutedPackages.update { if (muted) it + packageName else it - packageName }
        store.preferences.saveSet(IslandPreferences.KEY_MUTED, mutedPackages.value)
        if (!muted) return
        store.update { state -> state.copy(inbox = state.inbox.filterNot { it.packageName == packageName }) }
        if (store.current.notification?.packageName == packageName) hide()
    }

    private fun rememberApp(packageName: String) {
        if (packageName.isBlank() || packageName in knownPackages.value) return
        knownPackages.update { it + packageName }
        store.preferences.saveSet(IslandPreferences.KEY_KNOWN_APPS, knownPackages.value)
    }

    // --- Odpisywanie ---

    fun startReply() = store.update {
        val shown = it.shownNotification()
        if (shown?.canReply != true) return@update it
        it.copy(
            notification = shown, expanded = true, panel = IslandPanel.NOTIFICATION, popup = null,
            replying = true, snoozing = false,
        )
    }

    fun cancelReply() = store.update { it.copy(replying = false) }

    fun finishReply(sent: Boolean) {
        if (!sent) return cancelReply()
        store.collapse()
        store.current.notification?.let { clear(it.key) }
        store.showPopup(IslandPopup.REPLY_SENT, 1_800L)
    }

    // --- Odkładanie na później ---

    fun startSnooze() = store.update {
        val shown = it.shownNotification() ?: return@update it
        it.copy(
            notification = shown, expanded = true, panel = IslandPanel.NOTIFICATION, popup = null,
            replying = false, snoozing = true,
        )
    }

    fun cancelSnooze() = store.update { it.copy(snoozing = false) }

    /** @param done czy telefon przyjął odłożenie; jeśli nie, powiadomienie zostaje na wyspie */
    fun finishSnooze(key: String, done: Boolean) {
        if (!done) return cancelSnooze()
        store.collapse()
        clear(key)
        store.showPopup(IslandPopup.SNOOZED, 1_800L)
    }

    private companion object {
        const val HISTORY_LIMIT = 50
        const val INBOX_LIMIT = 10
        const val LIFETIME_MS = 3 * 60_000L
    }
}
