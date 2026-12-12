package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.playback.QueueSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JmSavedQueuesTest {

    private fun info(i: Int) = JmSavedQueues.Info(key = "k$i", title = "Q$i", updatedAt = i.toLong())

    @Test
    fun `at most twenty queues are kept, least recently used go first`() {
        val list = (1..25).map(::info)
        val kept = JmSavedQueues.evict(list, keep = "k25")
        assertEquals(JmSavedQueues.MAX_QUEUES, kept.size)
        assertEquals("k25", kept.first().key)
        assertTrue(kept.none { it.key == "k1" })
    }

    @Test
    fun `the playing queue is never evicted even if it is the oldest`() {
        val list = (1..25).map(::info)
        val kept = JmSavedQueues.evict(list, keep = "k1")
        assertEquals(JmSavedQueues.MAX_QUEUES, kept.size)
        assertTrue(kept.any { it.key == "k1" })
    }

    @Test
    fun `one queue per source`() {
        val a = JmSavedQueues.keyFor(QueueSource("Rock", PlaybackSourceType.QUEUE, "/storage/emulated/0/Music/Rock"))
        val again = JmSavedQueues.keyFor(QueueSource("Rock folder", PlaybackSourceType.QUEUE, "/storage/emulated/0/Music/Rock"))
        val b = JmSavedQueues.keyFor(QueueSource("Jazz", PlaybackSourceType.QUEUE, "/storage/emulated/0/Music/Jazz"))
        assertEquals(a, again)
        assertNotEquals(a, b)
        assertEquals(JmSavedQueues.keyFor(QueueSource("Mix", PlaybackSourceType.QUEUE)), JmSavedQueues.keyFor(QueueSource("Mix", PlaybackSourceType.QUEUE, "")))
    }

    @Test
    fun `file names are safe and stable`() {
        val name = JmSavedQueues.fileName("QUEUE:/storage/emulated/0/Music/Rock & Roll")
        assertEquals(name, JmSavedQueues.fileName("QUEUE:/storage/emulated/0/Music/Rock & Roll"))
        assertTrue(name.matches(Regex("[0-9a-f]{40}\\.json")))
    }
}
