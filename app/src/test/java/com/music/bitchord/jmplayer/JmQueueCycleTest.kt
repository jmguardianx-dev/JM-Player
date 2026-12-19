package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmQueueCycleTest {
    private fun q(key: String, at: Long, songs: Int = 5) = JmSavedQueues.Info(key, key, songCount = songs, updatedAt = at)

    @Test fun nextIsThePlayedLongestAgo() {
        val queues = listOf(q("a", 300), q("b", 200), q("c", 100))
        assertEquals("c", JmQueueCycle.nextKey(queues, "a"))
    }

    @Test fun goesRoundEveryQueue() {
        // Each switch makes the new queue the newest, so the turn passes round all of them.
        var queues = listOf(q("a", 3), q("b", 2), q("c", 1))
        var active = "a"
        val order = mutableListOf<String>()
        var t = 4L
        repeat(4) {
            val next = JmQueueCycle.nextKey(queues, active)!!
            order += next
            queues = queues.map { if (it.key == active || it.key == next) it.copy(updatedAt = t++) else it }
            active = next
        }
        assertEquals(listOf("c", "b", "a", "c"), order)
    }

    @Test fun oneQueueStops() {
        assertNull(JmQueueCycle.nextKey(listOf(q("a", 1)), "a"))
        assertNull(JmQueueCycle.nextKey(listOf(q("a", 1), q("b", 2, songs = 0)), "a"))
    }
}
