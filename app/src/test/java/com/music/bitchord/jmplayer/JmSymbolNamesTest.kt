package com.music.bitchord.jmplayer

import com.music.bitchord.data.canvas.normalizeForMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class JmSymbolNamesTest {
    @Test fun symbolAlbumsStayApart() {
        val names = listOf("+", "÷", "×", "=", "-", "−")
        val keys = names.map { it.normalizeForMatch() }
        keys.forEach { assertNotEquals("", it) }
        assertEquals(names.size, keys.toSet().size)
        assertNotEquals("÷ (Deluxe)".normalizeForMatch(), "+ (Deluxe)".normalizeForMatch())
        assertEquals("÷ deluxe", "÷ (Deluxe)".normalizeForMatch())
    }

    @Test fun ordinaryNamesFoldAsBefore() {
        assertEquals("beyonce crazy in love feat jay z", "Beyoncé - CRAZY IN LOVE (feat. JAY-Z)".normalizeForMatch())
        assertEquals("rock roll", "Rock + Roll".normalizeForMatch())
        assertEquals("x", "x".normalizeForMatch())
    }
}
