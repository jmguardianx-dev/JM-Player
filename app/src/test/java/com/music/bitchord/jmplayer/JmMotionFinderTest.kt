package com.music.bitchord.jmplayer

import com.music.bitchord.jmplayer.JmMotionFinder.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmMotionFinderTest {
    @Test
    fun kindsFromReleaseNames() {
        assertEquals(Kind.SINGLE, JmMotionFinder.kindOf("Blinding Lights - Single", single = false, compilation = false))
        assertEquals(Kind.EP, JmMotionFinder.kindOf("Something - EP", single = false, compilation = false))
        assertEquals(Kind.DELUXE, JmMotionFinder.kindOf("After Hours (Deluxe)", single = false, compilation = false))
        assertEquals(Kind.LIVE, JmMotionFinder.kindOf("Live at Wembley", single = false, compilation = false))
        assertEquals(Kind.REMIX, JmMotionFinder.kindOf("After Hours (Remixes)", single = false, compilation = false))
        assertEquals(Kind.COMPILATION, JmMotionFinder.kindOf("Greatest Hits", single = false, compilation = false))
        assertEquals(Kind.ALBUM, JmMotionFinder.kindOf("After Hours", single = false, compilation = false))
        // "Olive" isn't live.
        assertEquals(Kind.ALBUM, JmMotionFinder.kindOf("Olive Tree", single = false, compilation = false))
    }

    @Test
    fun baseTitleDropsEditions() {
        val plain = JmMotionFinder.baseTitle("Abbey Road")
        assertEquals(plain, JmMotionFinder.baseTitle("Abbey Road (Remastered 2019)"))
        assertEquals(plain, JmMotionFinder.baseTitle("Abbey Road [Explicit]"))
        assertEquals(JmMotionFinder.baseTitle("Here Comes the Sun"), JmMotionFinder.baseTitle("Here Comes the Sun - 2019 Mix Remastered"))
        assertEquals(JmMotionFinder.baseTitle("Song"), JmMotionFinder.baseTitle("Song - Single"))
    }

    @Test
    fun songSearchKeepsSameTitleAndArtistOnly() {
        val body = """{"results":{"songs":{"data":[
          {"id":"1","attributes":{"name":"Starboy","artistName":"The Weeknd & Daft Punk","url":"https://music.apple.com/us/album/starboy/111?i=1"}},
          {"id":"2","attributes":{"name":"Starboy (Remastered)","artistName":"The Weeknd"},"relationships":{"albums":{"data":[{"id":"222"}]}}},
          {"id":"3","attributes":{"name":"Starboy","artistName":"Someone Else"},"relationships":{"albums":{"data":[{"id":"333"}]}}},
          {"id":"4","attributes":{"name":"Die For You","artistName":"The Weeknd"},"relationships":{"albums":{"data":[{"id":"444"}]}}}
        ]}}}"""
        val ids = JmMotionFinder.searchSongAlbumIds(body, "Starboy", "The Weeknd feat. Daft Punk").map { it.first }
        assertEquals(listOf("111", "222"), ids)
    }

    @Test
    fun closestNameStandsForTheTagWhenNoneIsExact() {
        val body = """{"data":[
          {"id":"20","attributes":{"name":"Abbey Road (Super Deluxe Edition)","artistName":"The Beatles"}},
          {"id":"21","attributes":{"name":"Abbey Road (Remastered)","artistName":"The Beatles"}}
        ]}"""
        val marked = JmMotionFinder.markTagged(JmMotionFinder.parseAlbums(body, "us", "Abbey Road"), "Abbey Road")
        assertEquals(listOf("21"), marked.filter { it.tagged }.map { it.id })
    }

    @Test
    fun albumsParseWithMotionAndRanking() {
        val body = """{"data":[
          {"id":"10","attributes":{"name":"After Hours","artistName":"The Weeknd","releaseDate":"2020-03-20","trackCount":14,
            "artwork":{"url":"https://x/{w}x{h}bb.{f}"}}},
          {"id":"11","attributes":{"name":"After Hours (Deluxe)","artistName":"The Weeknd","releaseDate":"2020-03-23","trackCount":17,
            "editorialVideo":{"motionDetailSquare":{"video":"https://v/square.m3u8"}}}},
          {"id":"12","attributes":{"name":"After Hours (Live)","artistName":"The Weeknd",
            "editorialVideo":{"motionDetailSquare":{"video":"https://v/live.m3u8"}}}}
        ]}"""
        val releases = JmMotionFinder.parseAlbums(body, "us", "After Hours")
        assertEquals(3, releases.size)
        val tagged = releases.first { it.id == "10" }
        assertTrue(tagged.tagged)
        assertNull(tagged.motion)
        assertEquals("2020", tagged.year)
        assertEquals("https://x/300x300bb.jpg", tagged.artUrl)
        // Only the exact name is the tagged release.
        val deluxe = releases.first { it.id == "11" }
        assertTrue(!deluxe.tagged)
        assertNotNull(deluxe.motion)
        assertEquals(Kind.DELUXE, deluxe.kind)

        val ranked = JmMotionFinder.rank(releases)
        assertEquals("11", ranked.first().id)
        val lookup = JmMotionFinder.Lookup(ranked, "", null, listOf("us"), reached = true)
        // The live album has motion art too, but is never picked by itself.
        assertEquals("11", JmMotionFinder.best(lookup)?.id)
        val onlyLive = JmMotionFinder.Lookup(ranked.filter { it.id != "11" }, "", null, listOf("us"), reached = true)
        assertNull(JmMotionFinder.best(onlyLive))
    }
}
