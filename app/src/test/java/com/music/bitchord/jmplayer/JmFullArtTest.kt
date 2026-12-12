package com.music.bitchord.jmplayer

import coil3.size.Dimension
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmFullArtTest {
    @Test
    fun `only a file's MediaStore cover is taken over`() {
        assertTrue(JmFullArt.isMediaArt("content://media/external/audio/media/42/albumart"))
        assertFalse(JmFullArt.isMediaArt("content://media/external/audio/albumart/7"))
        assertFalse(JmFullArt.isMediaArt("https://example.com/albumart"))
        assertFalse(JmFullArt.isMediaArt("file:///sdcard/Music/cover.jpg"))
    }

    @Test
    fun `rows keep the thumbnail, the player gets the full cover`() {
        assertFalse(JmFullArt.isLarge(Dimension(160)))
        assertFalse(JmFullArt.isLarge(Dimension(480)))
        assertTrue(JmFullArt.isLarge(Dimension(720)))
        assertTrue(JmFullArt.isLarge(Dimension(1600)))
        assertTrue(JmFullArt.isLarge(Dimension.Undefined))
    }
}
