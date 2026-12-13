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
    private val titles = JmAutoPlaylists.Titles("Recent", "Most", "Never") { "Genre: $it" }

    @Test fun buildsTheThreeAndGenres() {
        val genres = mapOf("/m/1.flac" to "Phonk", "/m/2.flac" to "phonk; Tamil", "/m/3.flac" to "Phonk", "/m/4.flac" to "Tamil")
        val built = JmAutoPlaylists.build(songs, { counts[it.videoId] ?: 0 }, genres, titles).associateBy { it.id }
        assertEquals(listOf("v5", "v4", "v3", "v2", "v1"), built.getValue(JmAutoPlaylists.RECENT).songs.map { it.videoId })
        assertEquals(listOf("v4", "v2"), built.getValue(JmAutoPlaylists.MOST).songs.map { it.videoId })
        assertEquals(listOf("v1", "v3", "v5"), built.getValue(JmAutoPlaylists.NEVER).songs.map { it.videoId })
        val phonk = built.getValue(JmAutoPlaylists.GENRE_PREFIX + "phonk")
        assertEquals("Genre: Phonk", phonk.title)
        assertEquals(listOf("v1", "v2", "v3"), phonk.songs.map { it.videoId })
        // Tamil has two songs, under the minimum.
        assertEquals(null, built[JmAutoPlaylists.GENRE_PREFIX + "tamil"])
    }
}
