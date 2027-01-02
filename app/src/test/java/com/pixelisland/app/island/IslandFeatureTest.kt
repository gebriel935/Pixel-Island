package com.pixelisland.app.island

import com.pixelisland.app.model.CalendarInfo
import com.pixelisland.app.model.IslandActivity
import com.pixelisland.app.model.IslandRank
import com.pixelisland.app.model.IslandState
import com.pixelisland.app.model.LiveInfo
import com.pixelisland.app.model.activities
import com.pixelisland.app.model.MediaInfo
import com.pixelisland.app.model.CallInfo
import com.pixelisland.app.model.CallStatus
import com.pixelisland.app.model.NavigationInfo
import com.pixelisland.app.model.StopwatchInfo
import com.pixelisland.app.model.TimerInfo
import com.pixelisland.app.model.TimerPhase
import com.pixelisland.app.model.TorchInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class IslandFeatureTest {

    /** Trwa wszystko naraz. */
    private val busy = IslandState(
        call = CallInfo(status = CallStatus.ONGOING),
        navigation = NavigationInfo(instruction = "W lewo"),
        live = LiveInfo(key = "a", isPromoted = true),
        media = MediaInfo(title = "x", isPlaying = true),
        timers = listOf(TimerInfo(TimerPhase.RUNNING, totalMs = 1_000L, deadlineElapsed = 1_000L)),
        calendar = CalendarInfo(title = "x", beginAt = 1L, isSoon = true),
        stopwatch = StopwatchInfo(isRunning = true),
        torch = TorchInfo(isOn = true),
    )

    @Test
    fun `kazda funkcja ma wlasny opis i miejsce w kolejnosci`() {
        val all = IslandActivity.entries
        assertEquals(all.size, all.map { it.feature }.toSet().size)
        assertEquals(all.size, all.map { it.feature.title }.toSet().size)
        assertEquals(all.toSet(), IslandRank.entries.map { it.activity }.toSet())
    }

    @Test
    fun `kolejnosc waznosci jest taka jak w wersji 0 3 0`() {
        assertEquals(
            listOf(
                IslandActivity.CALL, IslandActivity.NAVIGATION, IslandActivity.LIVE, IslandActivity.MEDIA,
                IslandActivity.TIMER, IslandActivity.CALENDAR, IslandActivity.STOPWATCH, IslandActivity.TORCH,
            ),
            busy.activities(),
        )
        assertEquals(
            listOf(
                IslandActivity.CALL, IslandActivity.NAVIGATION, IslandActivity.MEDIA,
                IslandActivity.TIMER, IslandActivity.CALENDAR, IslandActivity.STOPWATCH, IslandActivity.LIVE, IslandActivity.TORCH,
            ),
            busy.copy(live = LiveInfo(key = "a", progress = 0.5f)).activities(),
        )
    }

    @Test
    fun `szerokosci zwinietej wyspy sa takie jak w wersji 0 3 0`() {
        val widths = IslandActivity.entries.associateWith { compactWidth(it, busy) - busy.appearance.collapsedWidth }
        assertEquals(
            mapOf(
                IslandActivity.CALL to 62, IslandActivity.NAVIGATION to 62, IslandActivity.LIVE to 36,
                IslandActivity.MEDIA to 46, IslandActivity.TIMER to 62, IslandActivity.STOPWATCH to 62,
                IslandActivity.TORCH to 40, IslandActivity.CALENDAR to 66,
            ),
            widths,
        )
        assertEquals(66, LiveFeature.extraWidth(busy.copy(live = LiveInfo(shortText = "5 min"))))
        assertEquals(66, LiveFeature.extraWidth(busy.copy(live = LiveInfo(clockBase = 1L))))
        assertEquals(busy.appearance.collapsedWidth, compactWidth(null, busy))
    }
}
