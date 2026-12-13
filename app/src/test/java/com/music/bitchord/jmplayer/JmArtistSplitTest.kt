package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class JmArtistSplitTest {
    private fun song(id: String, artist: String) = Song(videoId = id, title = id, artist = artist, thumbnailUrl = null)

    @Test
    fun jointCreditCountsForEachArtist() {
        val songs = listOf(song("a", "Kygo & Imagine Dragons"), song("b", "Imagine Dragons"), song("c", "Kygo"))
        val groups = JmArtistSplit.groups(songs).toMap()
        assertEquals(setOf("Kygo", "Imagine Dragons"), groups.keys)
        assertEquals(listOf("a", "c"), groups.getValue("Kygo").map { it.videoId })
        assertEquals(listOf("a", "b"), groups.getValue("Imagine Dragons").map { it.videoId })
    }

    @Test
    fun bandNamesStayWhole() {
        val known = setOf("coldplay")
        assertEquals(listOf("Mumford & Sons"), JmArtistSplit.names("Mumford & Sons", known))
        assertEquals(listOf("Earth, Wind & Fire"), JmArtistSplit.names("Earth, Wind & Fire", known))
        assertEquals(listOf("Simon and Garfunkel"), JmArtistSplit.names("Simon and Garfunkel", known))
    }

    @Test
    fun featAlwaysSplits() {
        assertEquals(listOf("Calvin Harris", "Rihanna"), JmArtistSplit.names("Calvin Harris feat. Rihanna", emptySet()))
        assertEquals(listOf("Earth, Wind & Fire", "X"), JmArtistSplit.names("Earth, Wind & Fire ft. X", emptySet()))
    }

    @Test
    fun softSplitWhenOneNameIsKnown() {
        assertEquals(listOf("Kygo", "Selena Gomez"), JmArtistSplit.names("Kygo, Selena Gomez", setOf("kygo")))
        assertEquals(listOf("Kygo", "Imagine Dragons"), JmArtistSplit.names("Kygo and Imagine Dragons", setOf("imagine dragons")))
    }

    @Test
    fun pageFindsJointSongs() {
        val songs = listOf(song("a", "Kygo & Imagine Dragons"), song("b", "Imagine Dragons"), song("c", "Mumford & Sons"))
        assertEquals(listOf("a"), JmLocalLinks.byArtist("Kygo", songs).map { it.videoId })
        assertEquals(listOf("c"), JmLocalLinks.byArtist("Mumford & Sons", songs).map { it.videoId })
    }
}
