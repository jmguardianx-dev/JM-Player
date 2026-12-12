package com.music.bitchord.jmplayer

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmLoopTest {

    @After fun reset() = JmLoop.clear()

    @Test
    fun `A-B repeat takes three presses for A then B then stop`() {
        JmLoop.abPress(10_000, "song")
        assertEquals(10_000L, JmLoop.pendingA.value)
        assertNull(JmLoop.loop.value)
        JmLoop.abPress(20_000, "song")
        assertEquals(JmLoop.Loop(10_000, 20_000, JmLoop.Kind.AB, "song"), JmLoop.loop.value)
        assertNull(JmLoop.pendingA.value)
        JmLoop.abPress(15_000, "song")
        assertNull(JmLoop.loop.value)
    }

    @Test
    fun `a B before A starts over from there`() {
        JmLoop.abPress(30_000, "song")
        JmLoop.abPress(12_000, "song")
        assertEquals(12_000L, JmLoop.pendingA.value)
        assertNull(JmLoop.loop.value)
    }

    @Test
    fun `reaching B goes back to A`() {
        JmLoop.abPress(10_000, "song")
        JmLoop.abPress(20_000, "song")
        assertNull(JmLoop.seekTarget(19_990))
        assertEquals(10_000L, JmLoop.seekTarget(20_000))
    }

    @Test
    fun `tapping the sung line loops it and tapping again stops`() {
        // Line from 5 s to 9 s, lyrics offset +200 ms, playhead in the line.
        assertTrue(JmLoop.onLineTap(5_000, 9_000, playheadMs = 6_000, offsetMs = 200))
        assertEquals(JmLoop.Loop(5_200, 9_200, JmLoop.Kind.LINE), JmLoop.loop.value)
        assertTrue(JmLoop.onLineTap(5_000, 9_000, playheadMs = 7_000, offsetMs = 200))
        assertNull(JmLoop.loop.value)
    }

    @Test
    fun `tapping another line seeks and ends a line loop`() {
        JmLoop.onLineTap(5_000, 9_000, playheadMs = 6_000, offsetMs = 0)
        assertFalse(JmLoop.onLineTap(20_000, 24_000, playheadMs = 6_000, offsetMs = 0))
        assertNull(JmLoop.loop.value)
    }

    @Test
    fun `the last line has no end, so it only seeks`() {
        assertFalse(JmLoop.onLineTap(200_000, null, playheadMs = 201_000, offsetMs = 0))
        assertNull(JmLoop.loop.value)
    }

    @Test
    fun `tapping a line does not end an A-B repeat`() {
        JmLoop.abPress(10_000, "song")
        JmLoop.abPress(20_000, "song")
        assertFalse(JmLoop.onLineTap(40_000, 44_000, playheadMs = 15_000, offsetMs = 0))
        assertEquals(JmLoop.Kind.AB, JmLoop.loop.value?.kind)
    }

    @Test
    fun `menu clock reads minutes and seconds`() {
        assertEquals("1:02", clock(62_400))
        assertEquals("0:00", clock(-5))
    }
}
