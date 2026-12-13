package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class JmArtistPhotosTest {
    @Test
    fun applePhotoAsksForASquare800() {
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Features/v4/aa/bb/x.jpg/800x800cc.jpg",
            JmArtistPhotos.appleAt("https://is1-ssl.mzstatic.com/image/thumb/Features/v4/aa/bb/x.jpg/1200x630cw.png"),
        )
    }

    @Test
    fun urlWithoutSlashIsKept() {
        assertEquals("plain", JmArtistPhotos.appleAt("plain"))
    }
}
