package com.music.bitchord.jmplayer

import com.music.bitchord.data.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmLyricsCompareTest {
    private fun l(ms: Long, text: String) = LyricLine(ms, text)

    @Test
    fun timedLinesPairByTime() {
        val current = listOf(l(1000, "Hello there"), l(5000, "Second line"), l(9000, "Only here"))
        val fetched = listOf(l(1200, "Hello, there!"), l(5400, "Second lime"), l(12000, "New ending"))
        val rows = JmLyricsCompare.align(current, fetched)
        assertEquals(4, rows.size)
        assertTrue(rows[0].same)
        assertFalse(rows[1].same)
        assertNull(rows[2].fetched)
        assertNull(rows[3].current)
    }

    @Test
    fun plainLinesPairInOrder() {
        val rows = JmLyricsCompare.align(listOf(l(0, "a"), l(0, "b")), listOf(l(0, "A"), l(0, "c"), l(0, "d")))
        assertEquals(3, rows.size)
        assertTrue(rows[0].same)
        assertFalse(rows[1].same)
        assertNull(rows[2].current)
    }

    @Test
    fun similarityAndKind() {
        val a = listOf(l(1000, "the quick brown fox"))
        assertEquals(100, JmLyricsCompare.similarity(a, listOf(l(0, "The quick, brown fox!"))))
        // 2 of 4 reference words, 2 extra counting half: 2 / (4 + 1)
        assertEquals(40, JmLyricsCompare.similarity(a, listOf(l(0, "the quick red dog"))))
        assertEquals(JmLyricsCompare.Kind.LINES, JmLyricsCompare.kind(a))
        assertEquals(JmLyricsCompare.Kind.PLAIN, JmLyricsCompare.kind(listOf(l(0, "x"))))
        assertEquals(JmLyricsCompare.Kind.NONE, JmLyricsCompare.kind(null))
    }

    private val own = listOf(l(1000, "Amazing grace how sweet the sound"), l(5000, "That saved a wretch like me"), l(9000, "I once was lost but now am found"), l(13000, "Was blind but now I see"))

    @Test
    fun timingInSyncWithinHalfASecond() {
        val got = listOf(l(1200, "Amazing grace, how sweet the sound"), l(4800, "That saved a wretch like me"), l(9300, "I once was lost but now am found"), l(13000, "Was blind but now I see"))
        val t = JmLyricsCompare.timing(own, got)!!
        assertEquals(4, t.lines)
        assertEquals(100, t.inSync)
        assertEquals(JmLyricsCompare.Timing.Verdict.IN_SYNC, t.verdict)
    }

    @Test
    fun timingWholeSongOffset() {
        val got = own.map { l(it.timeMs + 2000, it.text) }
        val t = JmLyricsCompare.timing(own, got)!!
        assertEquals(0, t.inSync)
        assertEquals(2000L, t.offsetMs)
        assertEquals(JmLyricsCompare.Timing.Verdict.OFFSET, t.verdict)
        assertEquals("+2.0", JmLyricsCompare.seconds(t.offsetMs))
    }

    @Test
    fun timingDriftIsOutOfSync() {
        val got = own.mapIndexed { i, it -> l(it.timeMs + i * 1500L, it.text) }
        assertEquals(JmLyricsCompare.Timing.Verdict.OUT_OF_SYNC, JmLyricsCompare.timing(own, got)!!.verdict)
    }

    @Test
    fun timingNeedsTimesOnBothSides() {
        assertNull(JmLyricsCompare.timing(own, own.map { l(0, it.text) }))
    }

    @Test
    fun matchFollowsYourLyricsInOrder() {
        val mine = listOf(l(1000, "one two three four"))
        // Same words, scrambled: only "one two" or similar keep the order.
        val scrambled = JmLyricsCompare.match(mine, listOf(l(0, "four three two one")))
        assertEquals(1, scrambled.matched)
        // Fetched has all of yours plus an ad-lib line.
        val more = JmLyricsCompare.match(mine, listOf(l(0, "one two three four"), l(1, "yeah yeah")))
        assertEquals(4, more.matched)
        assertEquals(0, more.missing)
        assertEquals(2, more.extra)
        assertEquals(80, more.percent)
    }
}
