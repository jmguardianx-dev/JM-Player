package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmLocalMatchTest {
    private fun yt(title: String, artist: String, length: String? = "3:45", artists: List<ArtistRef> = emptyList()) =
        Song(videoId = "yt-$title", title = title, artist = artist, thumbnailUrl = null, durationText = length, artists = artists)

    private fun file(id: String, title: String, artist: String, length: String? = "3:44") =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, durationText = length, localUri = "content://media/$id")

    private val library = listOf(
        file("hukum", "Hukum - Thalaivar Alappara", "Anirudh Ravichander"),
        file("leo", "Badass", "Anirudh Ravichander, Lokesh"),
        file("cover", "Badass", "Some Cover Band"),
        file("live", "Naa Ready", "Anirudh", length = "6:10"),
        file("untagged", "Arabic Kuthu", "Unknown Artist"),
    )

    @Test fun matchesTheSameSongDespiteBracketsAndJointCredits() {
        assertEquals("leo", JmLocalMatch.find(yt("Badass (From \"Leo\")", "Anirudh Ravichander"), library)?.videoId)
        assertEquals("hukum", JmLocalMatch.find(yt("Hukum – Thalaivar Alappara [Official Audio]", "Anirudh Ravichander"), library)?.videoId)
    }

    @Test fun usesYouTubesListOfArtists() {
        val song = yt("Badass", "Anirudh Ravichander & Lokesh", artists = listOf(ArtistRef("Lokesh")))
        assertEquals("leo", JmLocalMatch.find(song, library)?.videoId)
    }

    @Test fun anUntaggedFileMatchesOnTitleAndLength() {
        assertEquals("untagged", JmLocalMatch.find(yt("Arabic Kuthu", "Anirudh Ravichander"), library)?.videoId)
    }

    @Test fun aDifferentArtistOrLengthIsNotTheSameSong() {
        assertNull(JmLocalMatch.find(yt("Naa Ready", "Anirudh"), library)) // 3:45 against 6:10
        assertNull(JmLocalMatch.find(yt("Hukum", "Anirudh Ravichander"), library)) // title differs
        assertNull(JmLocalMatch.find(yt("Badass", "Someone Else"), library))
    }

    @Test fun lengthsAndTitleKeys() {
        assertEquals(225, JmLocalMatch.seconds("3:45"))
        assertEquals(3723, JmLocalMatch.seconds("1:02:03"))
        assertNull(JmLocalMatch.seconds("live"))
        assertEquals("cafe del mar", JmLocalMatch.titleKey("Café  Del-Mar (Remastered 2019)"))
    }
}
