package com.music.bitchord.jmplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmInstrumentalTextTest {
    @Test fun plainPlaceholders() {
        assertTrue(JmLrc.instrumentalOnly("(Instrumental)"))
        assertTrue(JmLrc.instrumentalOnly("[Instrumental]"))
        assertTrue(JmLrc.instrumentalOnly("♪ Instrumental ♪"))
        assertTrue(JmLrc.instrumentalOnly("  instrumental \n"))
    }

    @Test fun timedPlaceholder() {
        assertTrue(JmLrc.instrumentalOnly("[ar:Someone]\n[ti:Song]\n[00:00.00](Instrumental)\n[03:10.50]"))
    }

    @Test fun realLyricsAreNot() {
        assertFalse(JmLrc.instrumentalOnly("[00:12.00]This instrumental break\n[00:15.00]and then we sing"))
        assertFalse(JmLrc.instrumentalOnly("Instrumental version of the song"))
        assertFalse(JmLrc.instrumentalOnly(""))
    }
}
