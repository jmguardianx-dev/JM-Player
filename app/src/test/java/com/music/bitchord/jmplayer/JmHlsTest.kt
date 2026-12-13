package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmHlsTest {
    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=720x720,CODECS="avc1.640020"
        v720/prog.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=2048x2048,CODECS="avc1.640033"
        v2048/prog.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1080x1080,CODECS="hvc1.2.4.L123"
        h1080/prog.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1080x1080,CODECS="avc1.640028"
        v1080/prog.m3u8
    """.trimIndent()

    @Test fun picksTheBestH264UpTo1080() {
        val vs = JmHls.variants(master, "https://a.example/clip/master.m3u8")
        assertEquals(4, vs.size)
        val pick = JmHls.pick(vs)!!
        assertEquals("https://a.example/clip/v1080/prog.m3u8", pick.uri)
        assertTrue(JmHls.isMaster(master))
    }

    @Test fun mediaPlaylistGivesMapThenSegmentsOnce() {
        val media = """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:2.0,
            seg1.m4s
            #EXTINF:2.0,
            seg2.m4s
        """.trimIndent()
        val m = JmHls.media(media, "https://a.example/clip/v1080/prog.m3u8")
        assertEquals(listOf("init.mp4", "seg1.m4s", "seg2.m4s").map { "https://a.example/clip/v1080/$it" }, m.parts)
        assertFalse(m.encrypted)
    }

    @Test fun byteRangesOfOneFileGiveThatFileOnce() {
        val media = """
            #EXTM3U
            #EXT-X-MAP:URI="clip.mp4",BYTERANGE="800@0"
            #EXT-X-BYTERANGE:5000@800
            clip.mp4
            #EXT-X-BYTERANGE:5000@5800
            clip.mp4
        """.trimIndent()
        assertEquals(listOf("https://a.example/clip.mp4"), JmHls.media(media, "https://a.example/p.m3u8").parts)
    }

    @Test fun encryptedIsFlagged() {
        val media = "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"k\"\nseg.ts\n"
        assertTrue(JmHls.media(media, "https://a.example/p.m3u8").encrypted)
        assertNull(JmHls.pick(emptyList()))
    }

    @Test fun motionArtKeysAndNames() {
        assertEquals(JmMotionArt.albumKey("Thriller", "Michael Jackson"), JmMotionArt.albumKey("THRILLER", "michael jackson, Someone"))
        assertNull(JmMotionArt.albumKey("<unknown>", "X"))
        assertEquals("AC_DC - Back_In Black", JmMotionArt.safe("AC/DC - Back\\In Black"))
    }
}
