package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmGenreFetchTest {
    private fun song(name: String, artist: String, album: String, vararg genres: String) =
        """{"id":"1","type":"songs","attributes":{"name":"$name","artistName":"$artist","albumName":"$album","genreNames":[${genres.joinToString(",") { "\"$it\"" }}]}}"""

    @Test fun isrcAnswerTakesFirstRealGenre() {
        val body = """{"data":[${song("Blinding Lights", "The Weeknd", "After Hours", "Music", "R&B/Soul")}]}"""
        val f = JmGenreFetch.pickCatalog(body, null, null, "After Hours")!!
        assertEquals("R&B/Soul", f.genre)
    }

    @Test fun searchGatesOnArtistAndTitle() {
        val body = """{"results":{"songs":{"data":[
            ${song("Blinding Lights", "Someone Else", "Covers", "Pop")},
            ${song("Other Song", "The Weeknd", "After Hours", "Pop")}
        ]}}}"""
        assertNull(JmGenreFetch.pickCatalog(body, "Blinding Lights", "The Weeknd", null))
    }

    @Test fun taggedAlbumWins() {
        val body = """{"results":{"songs":{"data":[
            ${song("Tum Hi Ho", "Arijit Singh", "Best of Arijit (Live)", "Indian Pop")},
            ${song("Tum Hi Ho", "Arijit Singh", "Aashiqui 2", "Bollywood", "Music")}
        ]}}}"""
        val f = JmGenreFetch.pickCatalog(body, "Tum Hi Ho", "Arijit Singh", "Aashiqui 2")!!
        assertEquals("Bollywood", f.genre)
        assertEquals(listOf("Bollywood", "Indian Pop"), f.options)
    }

    @Test fun itunesAnswer() {
        val body = """{"results":[{"trackName":"Yellow","artistName":"Coldplay","collectionName":"Parachutes","primaryGenreName":"Alternative"}]}"""
        assertEquals("Alternative", JmGenreFetch.pickItunes(body, "Yellow", "Coldplay", "Parachutes")!!.genre)
    }

    @Test fun onlyMusicIsNoGenre() {
        val body = """{"data":[${song("X", "Y", "Z", "Music")}]}"""
        assertNull(JmGenreFetch.pickCatalog(body, null, null, null))
    }
}
