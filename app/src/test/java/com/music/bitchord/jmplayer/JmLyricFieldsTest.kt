package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class JmLyricFieldsTest {
    private val words = "[00:01.00]<00:01.00>Hello <00:01.50>world <00:02.00>\n[00:03.00]<00:03.00>Again <00:03.50>"
    private val lines = "[00:01.00]Hello world\n[00:03.00]Again"

    @Test
    fun wordsBeatLines() {
        assertEquals(words, JmLyricFields.better(lines, words))
        assertEquals(words, JmLyricFields.better(words, lines))
    }

    @Test
    fun anythingBeatsNothing() {
        assertEquals(lines, JmLyricFields.better(null, lines))
    }

    @Test
    fun tieKeepsLyricsField() {
        assertEquals("Hello", JmLyricFields.better("Hello", "Other"))
    }
}
