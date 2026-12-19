package com.music.bitchord.jmplayer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmTidalApiTest {
    private fun doc(s: String) = Json.parseToJsonElement(s).jsonObject

    private val withVideo = """
        {"data":{"id":"270322331","type":"albums",
          "attributes":{"title":"SOS","releaseDate":"2022-12-09","numberOfItems":23},
          "relationships":{"coverArt":{"data":[{"id":"img1","type":"artworks"},{"id":"vid1","type":"artworks"}]},
                           "artists":{"data":[{"id":"7","type":"artists"}]}}},
         "included":[
          {"id":"7","type":"artists","attributes":{"name":"SZA"}},
          {"id":"img1","type":"artworks","attributes":{"mediaType":"IMAGE","files":[
            {"href":"https://resources.tidal.com/images/a/b/c/d/e/80x80.jpg","meta":{"width":80,"height":80}},
            {"href":"https://resources.tidal.com/images/a/b/c/d/e/640x640.jpg","meta":{"width":640,"height":640}},
            {"href":"https://resources.tidal.com/images/a/b/c/d/e/1280x1280.jpg","meta":{"width":1280,"height":1280}}]}},
          {"id":"vid1","type":"artworks","attributes":{"mediaType":"VIDEO","files":[
            {"href":"https://resources.tidal.com/videos/a/b/c/d/e/320x320.mp4","meta":{"width":320,"height":320}},
            {"href":"https://resources.tidal.com/videos/a/b/c/d/e/1280x1280.mp4","meta":{"width":1280,"height":1280}},
            {"href":"https://resources.tidal.com/videos/a/b/c/d/e/origin.mp4","meta":{"width":3000,"height":3000}}]}}]}
    """.trimIndent()

    @Test fun albumWithVideoCover() {
        val a = JmTidalApi.parseAlbum(doc(withVideo), "270322331")!!
        assertEquals("SOS", a.title)
        assertEquals(listOf("SZA"), a.artists)
        assertEquals("2022", a.year)
        assertEquals(23, a.tracks)
        assertTrue(a.still!!.endsWith("640x640.jpg"))
        assertTrue(a.video!!.endsWith("1280x1280.mp4"))
    }

    @Test fun albumWithStillOnly() {
        val s = withVideo.replace("""{"id":"vid1","type":"artworks"}""", """{"id":"none","type":"artworks"}""")
        val a = JmTidalApi.parseAlbum(doc(s), "270322331")!!
        assertNull(a.video)
    }

    @Test fun searchOrderKept() {
        // As Tidal answers searchResults?filter[query]= (checked 19 December 2026): data is a list.
        val d = doc("""{"data":[{"id":"1FBq","type":"searchResults","attributes":{"query":"SOS SZA"},"relationships":{"albums":{"data":[{"id":"3","type":"albums"},{"id":"1","type":"albums"}]}}}]}""")
        assertEquals(listOf("3", "1"), JmTidalApi.linkIds(JmTidalApi.first(d), "albums"))
    }

    @Test fun matchNeedsNameAndArtist() {
        assertTrue(JmTidalApi.matches("SOS", listOf("SZA"), "sos", "SZA"))
        assertTrue(!JmTidalApi.matches("Ctrl", listOf("SZA"), "SOS", "SZA"))
    }
}
