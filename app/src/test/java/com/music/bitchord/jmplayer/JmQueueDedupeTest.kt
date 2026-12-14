package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class JmQueueDedupeTest {
    private val q = listOf("a", "b", "c", "d", "b")

    @Test fun dropsCopiesBeforeAndAfterAndShiftsTarget() {
        val (drop, at) = JmQueueDedupe.plan(q, currentIndex = 2, ids = setOf("b"), at = 3)
        assertEquals(listOf(1, 4), drop)
        assertEquals(2, at)
    }

    @Test fun keepsThePlayingRow() {
        val (drop, at) = JmQueueDedupe.plan(q, currentIndex = 1, ids = setOf("b"), at = 2)
        assertEquals(listOf(4), drop)
        assertEquals(2, at)
    }

    @Test fun newSongDropsNothing() {
        val (drop, at) = JmQueueDedupe.plan(q, currentIndex = 0, ids = setOf("z"), at = 5)
        assertEquals(emptyList<Int>(), drop)
        assertEquals(5, at)
    }
}
