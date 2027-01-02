package com.pixelisland.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MusicSleepTest : RepositoryTest() {

    /** Odtwarzacz, który zapamiętuje głośność i to, czy gra. */
    private class FakePlayer(var level: Int = 10, val fixedVolume: Boolean = false) : MediaControls, PlayingMedia {
        var isPlaying = true
        var volumeWhenPaused = -1

        override var volume: Int
            get() = level
            set(value) {
                if (!fixedVolume) level = value
            }

        override fun pause() {
            isPlaying = false
            volumeWhenPaused = level
        }

        override fun playing(): PlayingMedia? = takeIf { isPlaying }
        override fun playPause() = Unit
        override fun next() = Unit
        override fun previous() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun custom(actionId: String) = Unit
    }

    private val player = FakePlayer()

    @Before
    fun plugIn() {
        repository.mediaControls = player
    }

    @After
    fun unplug() {
        repository.stopMusicSleep()
        repository.mediaControls = null
    }

    @Test
    fun `muzyka cichnie zatrzymuje sie i oddaje glosnosc`() {
        repository.startMusicSleep(15 * 60_000L)
        pass(15 * 60_000L - 1L)
        assertEquals(10, player.level)
        pass(5_000L)
        assertTrue(player.isPlaying && player.level in 1..9)
        pass(30_000L)
        assertFalse(player.isPlaying)
        assertEquals(0, player.volumeWhenPaused)
        assertEquals(10, player.level)
        assertEquals(0L, state.musicSleepAt)
    }

    @Test
    fun `odwolanie zostawia muzyke w spokoju`() {
        repository.startMusicSleep(60_000L)
        repository.stopMusicSleep()
        pass(120_000L)
        assertTrue(player.isPlaying)
        assertEquals(10, player.level)
    }

    @Test
    fun `odwolanie w trakcie sciszania oddaje glosnosc`() {
        repository.startMusicSleep(60_000L)
        pass(65_000L)
        assertTrue(player.level < 10)
        repository.stopMusicSleep()
        pass(30_000L)
        assertTrue(player.isPlaying)
        assertEquals(10, player.level)
    }

    @Test
    fun `podglosnienie w trakcie sciszania przerywa usypianie`() {
        repository.startMusicSleep(60_000L)
        pass(65_000L)
        player.level = 12
        pass(30_000L)
        assertTrue(player.isPlaying)
        assertEquals(12, player.level)
    }

    @Test
    fun `gdy glosnosci nie da sie zmienic muzyka i tak sie zatrzymuje`() {
        val fixed = FakePlayer(fixedVolume = true)
        repository.mediaControls = fixed
        repository.startMusicSleep(60_000L)
        pass(90_000L)
        assertFalse(fixed.isPlaying)
        assertEquals(10, fixed.level)
    }

    @Test
    fun `sciszanie nie wyskakuje na wyspie`() {
        repository.startMusicSleep(60_000L)
        pass(62_000L)
        repository.setVolume(0.4f, announce = true)
        assertEquals(null, state.popup)
        pass(30_000L)
        repository.setVolume(0.5f, announce = true)
        assertTrue(state.popup != null)
    }

    @Test
    fun `ustawiona pora przezywa restart procesu`() {
        repository.startMusicSleep(30 * 60_000L)
        restartProcess()
        assertTrue(state.musicSleepAt > 0L)
        pass(31 * 60_000L)
        assertFalse(player.isPlaying)
    }
}
