package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmGenreCheckTest {
    @Test fun sameIgnoresCaseAndOrder() {
        assertTrue(JmGenreCheck.same(listOf("Pop", "Dance"), listOf("dance", "POP ")))
        assertFalse(JmGenreCheck.same(listOf("Pop"), listOf("Pop", "Dance")))
    }

    @Test fun deezerAlbumMatchesTitleAndArtist() {
        val body = """{"data":[{"id":1,"title":"Blue (Deluxe)","artist":{"name":"Other"}},{"id":42,"title":"Blue","artist":{"name":"Jonas Blue"}}]}"""
        assertEquals(42L, JmGenreCheck.deezerAlbum(body, "Blue", "Jonas Blue"))
        assertNull(JmGenreCheck.deezerAlbum(body, "Red", "Jonas Blue"))
    }

    @Test fun deezerGenresReadsNames() {
        val body = """{"id":42,"genres":{"data":[{"id":132,"name":"Pop"},{"id":113,"name":"Dance"}]}}"""
        assertEquals(listOf("Pop", "Dance"), JmGenreCheck.deezerGenres(body))
    }

    @Test fun musicBrainzTakesVotedTagsOfTheMatchingGroup() {
        val body = """{"release-groups":[{"title":"Blue","artist-credit":[{"name":"Jonas Blue"}],
            "tags":[{"count":1,"name":"tropical house"},{"count":3,"name":"dance-pop"},{"count":0,"name":"junk"}]}]}"""
        assertEquals(listOf("Dance-pop", "Tropical House"), JmGenreCheck.musicBrainzGenres(body, "Blue", "Jonas Blue"))
    }
}
