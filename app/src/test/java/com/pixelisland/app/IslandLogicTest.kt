package com.pixelisland.app

import com.pixelisland.app.logic.CallLabels
import com.pixelisland.app.logic.CameraHole
import com.pixelisland.app.logic.formatClock
import com.pixelisland.app.logic.formatCountdown
import com.pixelisland.app.logic.formatStopwatch
import com.pixelisland.app.logic.pickAccent
import com.pixelisland.app.logic.placeOnCamera
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.CompactContent
import com.pixelisland.app.model.IslandMode
import com.pixelisland.app.model.IslandPopup
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.NotificationInfo
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.model.compactContent
import com.pixelisland.app.model.mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandLogicTest {

    // --- Czas ---

    @Test
    fun `minutnik liczy od godziny zakonczenia a nie od tykniec`() {
        val timer = TimerInfo(TimerPhase.RUNNING, totalMs = 60_000L, deadlineElapsed = 100_000L)
        assertEquals(60_000L, timer.remainingAt(40_000L))
        assertEquals(500L, timer.remainingAt(99_500L))
        assertEquals(0L, timer.remainingAt(500_000L))
        assertEquals(0.5f, timer.progressAt(70_000L), 0.001f)
    }

    @Test
    fun `odliczanie pokazuje zero dopiero na koncu`() {
        assertEquals("1:00", formatCountdown(60_000L))
        assertEquals("0:01", formatCountdown(1L))
        assertEquals("0:00", formatCountdown(0L))
    }

    @Test
    fun `zapis czasu`() {
        assertEquals("4:05", formatClock(245_000L))
        assertEquals("1:02:09", formatClock(3_729_000L))
        assertEquals("0:07,42", formatStopwatch(7_420L))
    }

    @Test
    fun `stoper sumuje czas sprzed pauzy`() {
        val watch = StopwatchInfo(isRunning = true, startedElapsed = 1_000L, accumulatedMs = 5_000L)
        assertEquals(7_000L, watch.elapsedAt(3_000L))
        assertEquals(5_000L, watch.copy(isRunning = false).elapsedAt(3_000L))
    }

    @Test
    fun `pozycja utworu uwzglednia czas od ostatniego odczytu i tempo`() {
        val media = MediaInfo(
            title = "x", isPlaying = true, durationMs = 100_000L, positionMs = 10_000L, positionTakenAt = 1_000L, speed = 2f,
        )
        assertEquals(14_000L, media.positionAt(3_000L))
        assertEquals(100_000L, media.positionAt(10_000_000L))
        assertEquals(10_000L, media.copy(isPlaying = false).positionAt(3_000L))
    }

    // --- Rozmowy ---

    @Test
    fun `przyciski rozmowy rozpoznajemy po calych slowach`() {
        assertTrue(CallLabels.isAnswer("Odbierz"))
        assertTrue(CallLabels.isDecline("Hang up"))
        assertTrue(CallLabels.isDecline("ZAKOŃCZ"))
        assertFalse(CallLabels.isDecline("Send message"))
        assertFalse(CallLabels.isDecline("Calendar"))
        assertFalse(CallLabels.isAnswer("Połączenia"))
        assertFalse(CallLabels.isDecline("Oddzwoń"))
    }

    // --- Co pokazuje wyspa ---

    private val shown = NotificationInfo(key = "n")

    @Test
    fun `dzwoniacy telefon wygrywa z powiadomieniem a otwarty panel ze wszystkim`() {
        val state = IslandState(
            popup = IslandPopup.NOTIFICATION, notification = shown, call = CallInfo(status = CallStatus.INCOMING),
        )
        assertEquals(IslandMode.IncomingCall, state.mode())
        assertEquals(IslandMode.Expanded, state.copy(expanded = true).mode())
        assertEquals(IslandMode.Notification("n"), state.copy(call = CallInfo()).mode())
        assertEquals(IslandMode.Compact, IslandState(popup = IslandPopup.NOTIFICATION).mode())
    }

    @Test
    fun `w spoczynku wyspa jest pusta a wstrzymana muzyka jej nie zajmuje`() {
        assertEquals(CompactContent.NONE, IslandState().compactContent())
        val media = MediaInfo(title = "x", isPlaying = true)
        assertEquals(CompactContent.MEDIA, IslandState(media = media).compactContent())
        assertEquals(CompactContent.NONE, IslandState(media = media.copy(isPlaying = false)).compactContent())
    }

    @Test
    fun `tresc jest ukryta tylko na ekranie blokady`() {
        assertTrue(IslandState(locked = true).hidesPrivateContent)
        assertFalse(IslandState(locked = false).hidesPrivateContent)
    }

    // --- Położenie ---

    @Test
    fun `wyspa jest wysrodkowana na aparacie`() {
        val place = placeOnCamera(CameraHole(540, 66), screenWidthPx = 1080, statusBarHeightPx = 132, pillHeightPx = 90)
        assertEquals(21, place.topPx)
        assertEquals(0, place.centerShiftPx)
    }

    @Test
    fun `bez aparatu wyspa stoi na srodku paska stanu`() {
        assertEquals(20, placeOnCamera(null, 1080, statusBarHeightPx = 100, pillHeightPx = 60).topPx)
    }

    @Test
    fun `przy aparacie w rogu panel nie wychodzi poza ekran`() {
        val place = placeOnCamera(CameraHole(100, 60), 1080, 120, 90)
        assertEquals(-440, place.shiftFor(200))
        assertEquals(-40, place.shiftFor(1000))
        assertEquals(0, place.shiftFor(1200))
    }

    // --- Kolor z okładki ---

    @Test
    fun `kolor akcentu bierze sie z wyraznej barwy i jest jasny`() {
        val pixels = IntArray(100) { if (it < 40) 0xFF101010.toInt() else 0xFF1A2A9A.toInt() }
        val accent = assertNotNullAndGet(pickAccent(pixels))
        val blue = accent and 0xFF
        val red = accent shr 16 and 0xFF
        assertTrue(blue > red)
        assertTrue("za ciemny: ${Integer.toHexString(accent)}", 0.2126 * red + 0.7152 * (accent shr 8 and 0xFF) + 0.0722 * blue > 110)
    }

    @Test
    fun `czarno-biala okladka nie narzuca koloru`() {
        assertNull(pickAccent(IntArray(100) { if (it % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }))
    }

    private fun assertNotNullAndGet(value: Int?): Int {
        assertNotNull(value)
        return value!!
    }
}
