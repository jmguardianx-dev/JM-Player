package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class JmBtCodecWatchTest {
    @Test fun describesTheCodec() {
        assertEquals("AAC · 44.1 kHz · 16-bit", JmBtCodecWatch.describe("AAC", 44100, 16, null))
        assertEquals("LDAC · 96 kHz · 24-bit · 990 kbps", JmBtCodecWatch.describe("LDAC", 96000, 24, "990 kbps"))
        assertEquals("SBC", JmBtCodecWatch.describe("SBC", null, null, ""))
    }
}
