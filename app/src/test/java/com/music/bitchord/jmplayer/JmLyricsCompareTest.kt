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
