package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class JmAutoPlaylistsTest {
    private fun song(n: Int, added: Long) = Song(
        videoId = "v$n", title = "Song $n", artist = "A", thumbnailUrl = null,
        localUri = "content://$n", localPath = "/m/$n.flac", localDateAddedSeconds = added,
    )

    private val songs = (1..5).map { song(it, it * 10L) }
    private val counts = mapOf("v2" to 3, "v4" to 7)
    private val titles = JmAutoPlaylists.Titles("Recent", "Most", "Never")

    @Test fun buildsTheThree() {
        val built = JmAutoPlaylists.build(songs, { counts[it.videoId] ?: 0 }, titles).associateBy { it.id }
        assertEquals(setOf(JmAutoPlaylists.RECENT, JmAutoPlaylists.MOST, JmAutoPlaylists.NEVER), built.keys)
        assertEquals(listOf("v5", "v4", "v3", "v2", "v1"), built.getValue(JmAutoPlaylists.RECENT).songs.map { it.videoId })
        assertEquals(listOf("v4", "v2"), built.getValue(JmAutoPlaylists.MOST).songs.map { it.videoId })
        assertEquals(listOf("v1", "v3", "v5"), built.getValue(JmAutoPlaylists.NEVER).songs.map { it.videoId })
    }
}
