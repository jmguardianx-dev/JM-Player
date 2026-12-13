package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class JmBackdropShadeTest {
    @Test fun darkCoversGetNoExtraShade() {
        assertEquals(0f, JmBackdropShade.forBrightness(0.1f), 0f)
        assertEquals(0f, JmBackdropShade.forBrightness(0.4f), 0f)
    }

    @Test fun lightCoversAreBroughtDownToTheTarget() {
        val a = JmBackdropShade.forBrightness(0.8f)
        assertEquals(0.4f, 0.8f * (1 - a), 0.001f)
        // A pure white cover ends up mid-grey, not black.
        assertEquals(0.6f, JmBackdropShade.forBrightness(1f), 0.001f)
    }
}
