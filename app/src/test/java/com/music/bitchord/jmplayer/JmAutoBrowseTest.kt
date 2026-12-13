package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.playback.QueueSource
import org.junit.Assert.assertEquals
import org.junit.Test

class JmAutoBrowseTest {
    @Test
    fun savedQueueKeepsItsKeyWhenPlayedFromTheCar() {
        val source = QueueSource("Rock", PlaybackSourceType.BROWSE, "local:group:album:all:Rock: Live")
        val key = JmSavedQueues.keyFor(source)
        assertEquals(key, JmSavedQueues.keyFor(JmAutoBrowse.sourceFor(key, "Rock")))
    }

    @Test
    fun keyWithoutIdUsesTitle() {
        val key = JmSavedQueues.keyFor(QueueSource("Shuffle all", PlaybackSourceType.QUEUE))
        assertEquals(key, JmSavedQueues.keyFor(JmAutoBrowse.sourceFor(key, "Shuffle all")))
    }
}
