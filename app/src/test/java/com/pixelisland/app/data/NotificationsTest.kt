package com.pixelisland.app.data

import com.pixelisland.app.model.IslandPanel
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.NotificationInfo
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
