package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.splitQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmQueueFindTest {
    private fun song(id: String, tier: QueueTier = QueueTier.CONTEXT, title: String = id, artist: String = "Artist") =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, queueTier = tier, queueEntryId = "e-$id")

    @Test
    fun `context only queue has one heading before its rows`() {
        val tracks = splitQueue(listOf(song("a"), song("b"), song("c")), 0)
        // header-context, b, c, autoplay heading
        assertEquals(1, JmQueueFind.lazyIndex(tracks, tracks.context[0].key, autoplayEnabled = false))
        assertEquals(2, JmQueueFind.lazyIndex(tracks, tracks.context[1].key, autoplayEnabled = false))
    }

    @Test
    fun `history keeps a slot for every later heading`() {
        val queue = listOf(song("h1"), song("h2"), song("now"), song("ctx"))
        val tracks = splitQueue(queue, 2, showHistory = true)
        // header-history, h1, h2, header-user (hidden, kept), header-context, ctx
        assertEquals(1, JmQueueFind.lazyIndex(tracks, tracks.history[0].key, false))
        assertEquals(2, JmQueueFind.lazyIndex(tracks, tracks.history[1].key, false))
        assertEquals(5, JmQueueFind.lazyIndex(tracks, tracks.context[0].key, false))
    }

    @Test
    fun `user and context sections each add a heading`() {
        val queue = listOf(song("now"), song("u1", QueueTier.USER_QUEUE), song("c1"), song("c2"))
        val tracks = splitQueue(queue, 0)
        // header-user, u1, header-context, c1, c2
        assertEquals(1, JmQueueFind.lazyIndex(tracks, tracks.user[0].key, false))
        assertEquals(4, JmQueueFind.lazyIndex(tracks, tracks.context[1].key, false))
        assertNull(JmQueueFind.lazyIndex(tracks, "missing", false))
    }

    @Test
    fun `search ignores case and accents and needs every word`() {
        val songs = listOf(
            song("1", title = "Café del Mar", artist = "Energy 52"),
            song("2", title = "Cafe", artist = "Someone"),
            song("3", title = "Other", artist = "Mar"),
        )
        assertEquals(listOf(0, 1), JmQueueSearch.search(songs, "CAFE"))
        assertEquals(listOf(0), JmQueueSearch.search(songs, "cafe mar"))
        assertEquals(emptyList<Int>(), JmQueueSearch.search(songs, "   "))
    }
}
