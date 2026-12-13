package com.music.bitchord.jmplayer

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JmLyricsTierTest {
    private val untimed = listOf(LyricLine(0, "one"), LyricLine(0, "two"))
    private val lines = listOf(LyricLine(1_000, "one"), LyricLine(2_000, "two"))
    private val words = listOf(LyricLine(1_000, "one", listOf(LyricWord(1_000, 1_400, "one"))))

    @Test
    fun tiersGoWordsThenLinesThenUntimed() {
        assertEquals(JmLyricsOrder.NONE, JmLyricsOrder.tier(emptyList()))
        assertEquals(JmLyricsOrder.UNTIMED, JmLyricsOrder.tier(untimed))
        assertEquals(JmLyricsOrder.LINES, JmLyricsOrder.tier(lines))
        assertEquals(JmLyricsOrder.WORDS, JmLyricsOrder.tier(words))
        assertTrue(JmLyricsOrder.WORDS > JmLyricsOrder.LINES && JmLyricsOrder.LINES > JmLyricsOrder.UNTIMED)
    }

    @Test
    fun keptEntryTierReadsItsOwnText() {
        fun e(lrc: String, w: String = "") = JmLyricsStore.Entry("u", "t", "a", "s", lrc, w, 0, false)
        assertEquals(JmLyricsOrder.UNTIMED, JmLyricsOrder.tier(e("one\ntwo")))
        assertEquals(JmLyricsOrder.LINES, JmLyricsOrder.tier(e("[00:01.00]one\n[00:02.00]two")))
        assertEquals(JmLyricsOrder.WORDS, JmLyricsOrder.tier(e("[00:01.00]one", "[00:01.00]<00:01.00>one")))
    }
}
