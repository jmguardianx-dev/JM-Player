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
        assertEquals("R&B/Soul", f.value)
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
        assertEquals("Bollywood", f.value)
        assertEquals(listOf("Bollywood", "Indian Pop"), f.options)
    }

    @Test fun itunesAnswer() {
        val body = """{"results":[{"trackName":"Yellow","artistName":"Coldplay","collectionName":"Parachutes","primaryGenreName":"Alternative"}]}"""
        assertEquals("Alternative", JmGenreFetch.pickItunes(body, "Yellow", "Coldplay", "Parachutes")!!.value)
    }

    @Test fun onlyMusicIsNoGenre() {
        val body = """{"data":[${song("X", "Y", "Z", "Music")}]}"""
        assertNull(JmGenreFetch.pickCatalog(body, null, null, null))
    }

    private fun dated(name: String, album: String, date: String, track: Int) =
        """{"attributes":{"name":"$name","artistName":"Coldplay","albumName":"$album","genreNames":["Pop"],"releaseDate":"$date","trackNumber":$track}}"""

    @Test fun yearPrefersTaggedAlbum() {
        val body = """{"results":{"songs":{"data":[${dated("Yellow", "Greatest Hits", "2015-01-01", 3)},${dated("Yellow", "Parachutes", "2000-07-10", 5)}]}}}"""
        assertEquals("2000", JmGenreFetch.pickCatalog(body, "Yellow", "Coldplay", "Parachutes", JmGenreFetch.Field.YEAR)!!.value)
    }

    @Test fun trackNeedsTaggedAlbum() {
        val body = """{"results":{"songs":{"data":[${dated("Yellow", "Greatest Hits", "2015-01-01", 3)}]}}}"""
        assertNull(JmGenreFetch.pickCatalog(body, "Yellow", "Coldplay", "Parachutes", JmGenreFetch.Field.TRACK))
        val itunes = """{"results":[{"trackName":"Yellow","artistName":"Coldplay","collectionName":"Parachutes","releaseDate":"2000-07-10T07:00:00Z","trackNumber":5}]}"""
        assertEquals("5", JmGenreFetch.pickItunes(itunes, "Yellow", "Coldplay", "Parachutes", JmGenreFetch.Field.TRACK)!!.value)
        assertEquals("2000", JmGenreFetch.pickItunes(itunes, "Yellow", "Coldplay", "Parachutes", JmGenreFetch.Field.YEAR)!!.value)
    }
}
