package com.music.bitchord.jmplayer

import com.music.bitchord.playback.SleepTimer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmSleepHeadsetTest {

    @After fun reset() {
        SleepTimer.cancel()
        (1..JmHeadset.COUNTS).forEach { JmHeadset.set(it, listOf(
            JmHeadset.Action.PLAY_PAUSE, JmHeadset.Action.NEXT, JmHeadset.Action.PREVIOUS, JmHeadset.Action.FAST_FORWARD,
        )[it - 1]) }
    }

    @Test
    fun `stop after three songs counts down and hands the last to after this song`() {
        JmSleep.startSongs(3)
        assertEquals(3, JmSleep.songsLeft.value)
        assertFalse(SleepTimer.afterTrack.value)
        JmSleep.onSongEnded()
        assertEquals(2, JmSleep.songsLeft.value)
        assertFalse(SleepTimer.afterTrack.value)
        JmSleep.onSongEnded()
        assertTrue(SleepTimer.afterTrack.value)
        assertEquals(0, JmSleep.songsLeft.value)
    }

    @Test
    fun `one song is BitChord's after this song`() {
        JmSleep.startSongs(1)
        assertTrue(SleepTimer.afterTrack.value)
        assertEquals(0, JmSleep.songsLeft.value)
    }

    @Test
    fun `turning the timer off ends a song count`() {
        JmSleep.startSongs(5)
        SleepTimer.cancel()
        assertEquals(0, JmSleep.songsLeft.value)
        JmSleep.onSongEnded()
        assertFalse(SleepTimer.afterTrack.value)
    }

    @Test
    fun `last seconds fade out`() {
        assertEquals(1f, JmSleep.fadeVolume(20_000), 0f)
        assertEquals(0.5f, JmSleep.fadeVolume(JmSleep.FADE_MS / 2), 0.001f)
        assertEquals(0f, JmSleep.fadeVolume(0), 0f)
    }

    @Test
    fun `headset defaults follow Musicolet`() {
        assertEquals(JmHeadset.Action.PLAY_PAUSE, JmHeadset.actionFor(1))
        assertEquals(JmHeadset.Action.NEXT, JmHeadset.actionFor(2))
        assertEquals(JmHeadset.Action.PREVIOUS, JmHeadset.actionFor(3))
        assertEquals(JmHeadset.Action.FAST_FORWARD, JmHeadset.actionFor(4))
        assertEquals(JmHeadset.Action.FAST_FORWARD, JmHeadset.actionFor(7))
    }

    @Test
    fun `headset actions can be changed`() {
        JmHeadset.set(2, JmHeadset.Action.REWIND)
        assertEquals(JmHeadset.Action.REWIND, JmHeadset.actionFor(2))
        JmHeadset.set(9, JmHeadset.Action.NOTHING)
        assertEquals(4, JmHeadset.actions.value.size)
    }
}
