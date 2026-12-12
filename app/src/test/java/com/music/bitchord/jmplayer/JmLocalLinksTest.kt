package com.music.bitchord.jmplayer

import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmLocalLinksTest {
    private fun song(id: String, artist: String) = Song(videoId = id, title = id, artist = artist, thumbnailUrl = null)

    @Test fun youTubeArtistAndAlbumOpenTheLibrarysPage() {
        assertEquals(LocalGroups.artistPageId("local:all", "Anirudh"), JmLocalLinks.local("UCabc", "Anirudh", BrowseType.ARTIST))
        assertEquals(LocalGroups.artistPageId("local:all", "Anirudh"), JmLocalLinks.local("", "Anirudh", BrowseType.ARTIST))
        assertEquals(LocalGroups.albumPageId("local:all", "Leo"), JmLocalLinks.local("MPREb_x", "Leo", BrowseType.OTHER))
    }

    @Test fun localPagesAndOtherKindsAreLeftAlone() {
        assertNull(JmLocalLinks.local("local:all", "Library", BrowseType.OTHER))
        assertNull(JmLocalLinks.local(LocalGroups.artistPageId("local:all", "A"), "A", BrowseType.ARTIST))
        assertNull(JmLocalLinks.local("VLPL123", "Mix", BrowseType.PLAYLIST))
        assertNull(JmLocalLinks.local("UCabc", " ", BrowseType.ARTIST))
    }

    @Test fun anArtistPageHasTheirJointCreditsToo() {
        val songs = listOf(
            song("solo", "Anirudh"),
            song("duet", "Anirudh & Dhanush"),
            song("feat", "Dhanush feat. Anirudh Ravichander"),
            song("comma", "Shreya Ghoshal, Anirudh"),
            song("other", "Ilaiyaraaja"),
        )
        assertEquals(listOf("solo", "duet", "comma"), JmLocalLinks.byArtist("Anirudh", songs).map { it.videoId })
        assertEquals(listOf("duet", "feat"), JmLocalLinks.byArtist("Dhanush", songs).map { it.videoId })
    }

    @Test fun creditsSplitOnTheUsualJoins() {
        assertEquals(setOf("a", "b", "c"), JmLocalLinks.credits("A, B & C"))
        assertEquals(setOf("a", "b"), JmLocalLinks.credits("A ft. B"))
        assertEquals(setOf("andrea"), JmLocalLinks.credits("Andrea"))
    }
}
