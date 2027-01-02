package com.pixelisland.app.data

import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.currentPanel
import com.pixelisland.app.model.shownNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationsTest : RepositoryTest() {

    private val ania = NotificationInfo(key = "1", packageName = "chat", appName = "Czat", title = "Ania", text = "Hej", timestamp = 7L)
    private val bank = NotificationInfo(key = "2", packageName = "bank", title = "Przelew")
    private val historyKeys: List<String> get() = repository.history.value.map { it.key }

    @Test
    fun `powiadomienie wyskakuje na szesc sekund a potem czeka w panelu`() {
        repository.postNotification(ania, show = true)
        assertEquals(IslandPopup.NOTIFICATION, state.popup)
        pass(5_999L)
        assertEquals(IslandPopup.NOTIFICATION, state.popup)
        pass(1L)
        assertNull(state.popup)
        assertEquals(ania, state.notification)
    }

    @Test
    fun `po trzech minutach powiadomienie zostaje tylko w historii`() {
        repository.postNotification(ania, show = true)
        pass(179_999L)
        assertEquals(ania, state.notification)
        pass(1L)
        assertNull(state.notification)
        assertEquals(listOf("1"), historyKeys)
    }

    @Test
    fun `otwarty panel zatrzymuje stare powiadomienie do zamkniecia`() {
        repository.postNotification(ania, show = true)
        repository.expand(IslandPanel.NOTIFICATION)
        pass(600_000L)
        assertEquals(ania, state.notification)
        repository.collapse()
        pass(0L)
        assertNull(state.notification)
    }

    @Test
    fun `nowe powiadomienie dostaje wlasne trzy minuty`() {
        repository.postNotification(ania, show = true)
        pass(120_000L)
        repository.postNotification(bank, show = true)
        pass(120_000L)
        assertEquals(bank, state.notification)
    }

    @Test
    fun `ciche powiadomienie trafia tylko do historii`() {
        repository.postNotification(ania, show = false)
        assertNull(state.notification)
        assertNull(state.popup)
        assertEquals(listOf("1"), historyKeys)
    }

    @Test
    fun `przy otwartej wyspie nic nie wyskakuje`() {
        repository.expand(IslandPanel.QUICK)
        repository.postNotification(ania, show = true)
        assertNull(state.popup)
        assertEquals(IslandPanel.QUICK, state.panel)
        assertEquals(ania, state.notification)
    }

    @Test
    fun `opcja od razu rozwija powiadomienie`() {
        repository.updateOptions { it.copy(expandOnNotification = true) }
        repository.postNotification(ania, show = true)
        assertTrue(state.expanded)
        assertEquals(IslandPanel.NOTIFICATION, state.panel)
    }

    // --- Historia i ustawienia ---

    @Test
    fun `historia trzyma piecdziesiat najnowszych bez powtorek`() {
        repeat(55) { repository.postNotification(ania.copy(key = "k$it"), show = false) }
        repository.postNotification(ania.copy(key = "k20", text = "nowe"), show = false)
        assertEquals(50, historyKeys.size)
        assertEquals("k20", historyKeys.first())
        assertEquals(1, historyKeys.count { it == "k20" })
    }

    @Test
    fun `historia wyciszenia i znane aplikacje przezywaja restart`() {
        repository.postNotification(ania, show = false)
        repository.setMuted("bank", muted = true)
        restartProcess()
        assertEquals(listOf(ania), repository.history.value)
        assertEquals(setOf("bank"), repository.mutedPackages.value)
        assertEquals(setOf("chat"), repository.knownPackages.value)
        repository.setMuted("bank", muted = false)
        repository.clearHistory()
        restartProcess()
        assertEquals(emptyList<String>(), historyKeys)
        assertEquals(emptySet<String>(), repository.mutedPackages.value)
    }

    @Test
    fun `wylaczenie historii kasuje ja i niczego nowego nie zapisuje`() {
        repository.postNotification(ania, show = false)
        repository.updateOptions { it.copy(keepHistory = false) }
        assertEquals(emptyList<String>(), historyKeys)
        repository.postNotification(bank, show = true)
        assertEquals(emptyList<String>(), historyKeys)
        assertEquals(bank, state.notification)
    }

    @Test
    fun `przyklad z ustawien nie trafia do historii`() {
        repository.postNotification(ania.copy(isSample = true), show = true)
        assertEquals(emptyList<String>(), historyKeys)
        assertEquals(emptySet<String>(), repository.knownPackages.value)
    }

    @Test
    fun `wylaczone powiadomienia znikaja i nie wracaja`() {
        repository.postNotification(ania, show = true)
        repository.updateOptions { it.copy(notifications = false) }
        assertNull(state.notification)
        repository.postNotification(bank, show = true)
        assertNull(state.notification)
        assertEquals(listOf("1"), historyKeys)
    }

    @Test
    fun `wyciszenie aplikacji zabiera jej powiadomienie z wyspy`() {
        repository.postNotification(ania, show = true)
        repository.setMuted("bank", muted = true)
        assertEquals(ania, state.notification)
        repository.setMuted("chat", muted = true)
        assertNull(state.notification)
        assertNull(state.popup)
    }

    @Test
    fun `kolejne wiadomosci z jednej rozmowy sa w historii osobno`() {
        repository.postNotification(ania, show = true)
        repository.postNotification(ania.copy(text = "Jesteś?"), show = true)
        repository.postNotification(ania.copy(text = "Jesteś?"), show = true)
        assertEquals(listOf("Jesteś?", "Hej"), repository.history.value.map { it.text })
    }

    @Test
    fun `powiadomienia sprzed startu wyspy trafiaja do historii bez wyskakiwania`() {
        repository.postNotification(ania.copy(timestamp = 2_000L), show = false)
        repository.rememberNotification(bank.copy(timestamp = 1_000L))
        repository.rememberNotification(bank.copy(timestamp = 1_000L))
        assertEquals(listOf("1", "2"), historyKeys)
        assertNull(state.notification)
    }

    @Test
    fun `wyczyszczona historia nie wraca po restarcie`() {
        repository.postNotification(ania, show = false)
        repository.clearHistory()
        restartProcess()
        repository.rememberNotification(ania)
        assertEquals(emptyList<String>(), historyKeys)
    }

    // --- Znikanie ---

    @Test
    fun `powiadomienie usuniete z telefonu znika z wyspy razem z komunikatem`() {
        repository.postNotification(ania, show = true)
        repository.onNotificationRemoved("inne")
        assertEquals(IslandPopup.NOTIFICATION, state.popup)
        repository.onNotificationRemoved("1")
        assertNull(state.notification)
        assertNull(state.popup)
    }

    @Test
    fun `usuniete powiadomienie konczy aktywnosc na zywo`() {
        repository.setLive(LiveInfo(key = "a", isPromoted = true, postedAt = 1L))
        repository.setLive(LiveInfo(key = "b", isPromoted = true, postedAt = 2L))
        assertEquals("b", state.live?.key)
        repository.onNotificationRemoved("b")
        assertEquals("a", state.live?.key)
        repository.onNotificationRemoved("a")
        assertNull(state.live)
    }

    // --- Kilka powiadomień naraz ---

    private val inboxKeys: List<String> get() = state.inbox.map { it.key }

    @Test
    fun `nieotwarte powiadomienia da sie przewijac od najnowszego`() {
        repository.postNotification(ania, show = true)
        repository.postNotification(bank, show = true)
        repository.expand()
        assertEquals("2", state.shownNotification()?.key)
        repository.movePanel(-1)
        assertEquals("1", state.shownNotification()?.key)
        repository.movePanel(-1)
        assertEquals("1", state.shownNotification()?.key)
        repository.movePanel(1)
        assertEquals("2", state.shownNotification()?.key)
        repository.movePanel(1)
        assertEquals(IslandPanel.QUICK, state.currentPanel())
    }

    @Test
    fun `dawniejsze powiadomienia czekaja obok szybkiego panelu`() {
        repository.postNotification(ania, show = true)
        repository.postNotification(bank, show = true)
        pass(180_000L)
        repository.expand()
        assertEquals(IslandPanel.QUICK, state.currentPanel())
        repository.movePanel(-1)
        assertEquals("2", state.shownNotification()?.key)
        repository.movePanel(-1)
        assertEquals("1", state.shownNotification()?.key)
        repository.collapse()
        pass(0L)
        repository.expand()
        assertEquals(IslandPanel.QUICK, state.currentPanel())
        assertEquals(listOf("1", "2"), inboxKeys)
    }

    @Test
    fun `otwarte usuniete i wyciszone powiadomienia znikaja z kolejki`() {
        listOf(ania, bank, ania.copy(key = "3"), bank.copy(key = "4")).forEach { repository.postNotification(it, show = true) }
        repository.clearNotification("2")
        repository.onNotificationRemoved("3")
        assertEquals(listOf("1", "4"), inboxKeys)
        repository.setMuted("bank", muted = true)
        assertEquals(listOf("1"), inboxKeys)
        repository.keepNotifications(emptySet())
        assertEquals(emptyList<String>(), inboxKeys)
    }

    @Test
    fun `kolejka trzyma dziesiec najnowszych bez powtorek`() {
        repeat(12) { repository.postNotification(ania.copy(key = "k$it"), show = true) }
        repository.postNotification(ania.copy(key = "k5", text = "nowe"), show = true)
        assertEquals(10, inboxKeys.size)
        assertEquals("k5", inboxKeys.last())
        assertEquals(1, inboxKeys.count { it == "k5" })
    }

    // --- Odkładanie ---

    @Test
    fun `odlozone powiadomienie znika a potem moze wrocic`() {
        repository.postNotification(ania, show = true)
        repository.startSnooze()
        assertTrue(state.expanded && state.snoozing)
        repository.finishSnooze("1", done = true)
        assertFalse(state.expanded || state.snoozing)
        assertEquals(IslandPopup.SNOOZED, state.popup)
        assertEquals(emptyList<String>(), inboxKeys)
        repository.onNotificationRemoved("1")
        repository.postNotification(ania, show = true)
        assertEquals(ania, state.notification)
    }

    @Test
    fun `nieudane odlozenie zostawia powiadomienie`() {
        repository.postNotification(ania, show = true)
        repository.startSnooze()
        repository.finishSnooze("1", done = false)
        assertFalse(state.snoozing)
        assertEquals(ania, state.notification)
    }

    @Test
    fun `w trakcie odkladania powiadomienie sie nie podmienia`() {
        repository.postNotification(ania, show = true)
        repository.startSnooze()
        repository.postNotification(bank, show = true)
        assertEquals("1", state.shownNotification()?.key)
        assertEquals(listOf("1", "2"), inboxKeys)
        repository.onNotificationRemoved("1")
        assertFalse(state.snoozing)
    }

    // --- Odpisywanie ---

    @Test
    fun `w trakcie pisania rozmowca sie nie zmienia`() {
        startWriting("1")
        repository.postNotification(bank, show = true)
        assertEquals("1", state.notification?.key)
        repository.onNotificationRemoved("1")
        assertEquals("1", state.notification?.key)
        assertTrue(state.replying)
        // Druga wiadomość nie przepadła: jest w historii.
        assertEquals(listOf("2"), historyKeys)
    }

    @Test
    fun `nie da sie odpisac na powiadomienie bez pola odpowiedzi`() {
        repository.postNotification(ania, show = true)
        repository.startReply()
        assertFalse(state.replying)
        assertFalse(state.expanded)
    }

    @Test
    fun `wyslana odpowiedz zamyka wyspe i pokazuje potwierdzenie`() {
        startWriting()
        repository.finishReply(sent = true)
        assertFalse(state.expanded || state.replying)
        assertNull(state.notification)
        assertEquals(IslandPopup.REPLY_SENT, state.popup)
        pass(1_800L)
        assertNull(state.popup)
    }

    @Test
    fun `nieudana odpowiedz zostawia otwarta rozmowe`() {
        startWriting()
        repository.finishReply(sent = false)
        assertFalse(state.replying)
        assertTrue(state.expanded)
        assertEquals("chat", state.notification?.key)
    }
}
