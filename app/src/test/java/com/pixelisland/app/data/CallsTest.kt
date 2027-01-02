package com.pixelisland.app.data

import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.IslandPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallsTest : RepositoryTest() {

    private val ringing = CallInfo(key = "tel", status = CallStatus.INCOMING, callerName = "Ania")
    private val talking = ringing.copy(status = CallStatus.ONGOING)

    @Test
    fun `dzwoniacy telefon zamyka otwarty panel`() {
        repository.expand(IslandPanel.QUICK)
        repository.setCall(ringing)
        assertFalse(state.expanded)
        assertTrue(state.call.isIncoming)
        assertEquals(0L, state.call.startedAt)
    }

    @Test
    fun `odswiezenie tego samego dzwonka nie zamyka panelu drugi raz`() {
        repository.setCall(ringing)
        repository.expand(IslandPanel.CALL)
        repository.setCall(ringing.copy(callerName = "Ania Nowak"))
        assertTrue(state.expanded)
        assertEquals("Ania Nowak", state.call.callerName)
        repository.setCall(ringing.copy(key = "inny"))
        assertFalse(state.expanded)
    }

    @Test
    fun `dzwonek nie przerywa pisanej odpowiedzi`() {
        startWriting()
        repository.setCall(ringing)
        assertTrue(state.expanded && state.replying)
        assertTrue(state.call.isIncoming)
    }

    @Test
    fun `czas rozmowy liczy sie od odebrania`() {
        repository.setCall(ringing)
        val before = System.currentTimeMillis()
        repository.setCall(talking)
        assertTrue(state.call.startedAt in before..System.currentTimeMillis())
    }

    @Test
    fun `aktualizacja rozmowy nie zeruje licznika`() {
        repository.setCall(talking.copy(startedAt = 1_000L))
        repository.setCall(talking.copy(callerName = "Ania Nowak"))
        assertEquals(1_000L, state.call.startedAt)
        assertEquals("Ania Nowak", state.call.callerName)
        // Godzina podana przez telefon jest ważniejsza od zapamiętanej.
        repository.setCall(talking.copy(startedAt = 2_000L))
        assertEquals(2_000L, state.call.startedAt)
        // Inna rozmowa ma własny licznik.
        repository.setCall(talking.copy(key = "inny"))
        assertTrue(state.call.startedAt > 2_000L)
    }

    @Test
    fun `rozmowa konczy sie razem ze swoim powiadomieniem`() {
        repository.setCall(talking)
        repository.onNotificationRemoved("inne")
        assertTrue(state.call.isOngoing)
        repository.onNotificationRemoved("tel")
        assertEquals(CallInfo(), state.call)
    }

    @Test
    fun `wylaczone rozmowy znikaja i nie wracaja`() {
        repository.setCall(talking)
        repository.updateOptions { it.copy(calls = false) }
        assertEquals(CallInfo(), state.call)
        repository.setCall(ringing)
        assertEquals(CallInfo(), state.call)
    }

    @Test
    fun `odebranie przykladu tylko zmienia wyglad`() {
        repository.setCall(ringing)
        repository.answerSample()
        assertTrue(state.call.isIncoming)
        repository.setCall(ringing.copy(isSample = true))
        repository.answerSample()
        assertTrue(state.call.isOngoing)
        assertTrue(state.call.startedAt > 0L)
    }
}
