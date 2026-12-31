package com.pixelisland.app

import com.pixelisland.app.logic.NotificationCandidate
import com.pixelisland.app.logic.NotificationFilter
import com.pixelisland.app.logic.NotificationVerdict.IGNORE
import com.pixelisland.app.logic.NotificationVerdict.SHOW
import com.pixelisland.app.logic.NotificationVerdict.STORE
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationFilterTest {

    private val filter = NotificationFilter()
    private val message = NotificationCandidate(key = "1", packageName = "chat", title = "Ania", text = "Hej")

    private fun judge(candidate: NotificationCandidate, muted: Set<String> = emptySet()) =
        filter.judge(candidate, muted)

    @Test
    fun `zwykla wiadomosc trafia na wyspe`() = assertEquals(SHOW, judge(message))

    @Test
    fun `ta sama tresc nie wyskakuje drugi raz`() {
        judge(message)
        assertEquals(IGNORE, judge(message))
    }

    @Test
    fun `nowa wiadomosc w tej samej rozmowie wyskakuje`() {
        judge(message)
        assertEquals(SHOW, judge(message.copy(text = "Jesteś?")))
    }

    @Test
    fun `ciche aktualizacje ida tylko do historii`() {
        judge(message.copy(alertsOnlyOnce = true))
        assertEquals(STORE, judge(message.copy(text = "zmiana", alertsOnlyOnce = true)))
    }

    @Test
    fun `po usunieciu ta sama tresc moze wrocic`() {
        judge(message)
        filter.forget("1")
        assertEquals(SHOW, judge(message))
    }

    @Test
    fun `paski postepu uslugi i podsumowania grup sa pomijane`() {
        assertEquals(IGNORE, judge(message.copy(hasProgress = true)))
        assertEquals(IGNORE, judge(message.copy(isBackgroundKind = true)))
        assertEquals(IGNORE, judge(message.copy(isGroupSummary = true)))
        assertEquals(IGNORE, judge(message.copy(title = "", text = " ")))
    }

    @Test
    fun `trwajace powiadomienie przechodzi tylko gdy to wiadomosc`() {
        assertEquals(IGNORE, judge(message.copy(isOngoing = true)))
        assertEquals(SHOW, judge(message.copy(isOngoing = true, isMessage = true)))
    }

    @Test
    fun `ciche i zablokowane przez nie przeszkadzac nie wyskakuja`() {
        assertEquals(STORE, judge(message.copy(isSilent = true)))
        assertEquals(STORE, judge(message.copy(key = "2", blockedByDoNotDisturb = true)))
    }

    @Test
    fun `wylaczona aplikacja jest pomijana`() = assertEquals(IGNORE, judge(message, muted = setOf("chat")))
}
