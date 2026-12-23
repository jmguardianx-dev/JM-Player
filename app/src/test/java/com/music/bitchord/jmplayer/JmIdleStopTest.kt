package com.music.bitchord.jmplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmIdleStopTest {
    private val min = 60_000L

    @Test fun closesOnlyAfterTheLimit() {
        assertFalse(JmIdleStop.shouldClose(1_000L, 1_000L + 29 * min, 30))
        assertTrue(JmIdleStop.shouldClose(1_000L, 1_000L + 30 * min, 30))
    }

    @Test fun offOrNotIdleNeverCloses() {
        assertFalse(JmIdleStop.shouldClose(1_000L, 1_000L + 600 * min, 0))
        assertFalse(JmIdleStop.shouldClose(0L, 600 * min, 30))
    }
}
