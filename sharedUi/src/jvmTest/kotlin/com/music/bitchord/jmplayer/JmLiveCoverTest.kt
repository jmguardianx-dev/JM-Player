package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JmLiveCoverTest {
    private val still = "https://i.ytimg.com/vi/abc/hqdefault.jpg"
    private val album = "https://lh3.googleusercontent.com/x=w120-h120-l90-rj"
    private fun song(id: String, cover: String?) = Song(videoId = id, title = "T", artist = "A", thumbnailUrl = cover)

    @Test
    fun onlySquareRowsWithAStillAreLookedUp() {
        assertTrue(JmLiveCover.wants(song("abc", still)))
        assertFalse(JmLiveCover.wants(song("abc", still).copy(isVideo = true)))
        assertFalse(JmLiveCover.wants(song("abc", still).copy(localUri = "content://x")))
        assertFalse(JmLiveCover.wants(song("abc", album)))
        assertFalse(JmLiveCover.wants(song("abc", null)))
        assertEquals(still, JmLiveCover.of(song("abc", still)))
    }

    @Test
    fun aMatchIsUsedOnlyForARealCover() {
        assertEquals(album, JmLiveCover.better("abc", song("def", album)))
        assertNull(JmLiveCover.better("abc", song("def", still)))
        assertNull(JmLiveCover.better("abc", song("abc", album)))
        assertNull(JmLiveCover.better("abc", song("def", null)))
    }
}
