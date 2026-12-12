package com.music.bitchord.jmplayer

import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmFolderScopeTest {
    private fun file(id: String, artist: String, album: String, path: String) = Song(
        videoId = id, title = id, artist = artist, thumbnailUrl = null, albumName = album, localPath = path,
    )

    private val tracks = listOf(
        file("a", "Anirudh", "Leo", "/storage/emulated/0/Music/Tamil/a.mp3"),
        file("b", "Anirudh", "Leo", "/storage/emulated/0/Music/Tamil/b.mp3"),
        file("c", "Anirudh", "Leo", "/storage/emulated/0/Music/Other/c.mp3"),
        file("d", "Ilaiyaraaja", "Nayagan", "/storage/emulated/0/Music/Tamil/d.mp3"),
    )

    private val tamil = LocalGroups.foldersOf("local:all", tracks).first { it.title == "Tamil" }

    @Test fun aFolderPageKnowsItsFolder() {
        assertEquals("/storage/emulated/0/Music/Tamil", JmFolderScope.directoryOf(tamil.browseId))
        assertEquals("local:all", JmFolderScope.root(tamil.browseId))
        assertNull(JmFolderScope.directoryOf("local:all"))
    }

    @Test fun artistsInAFolderCoverOnlyThatFolder() {
        val artists = JmFolderScope.scoped(tamil.browseId, LocalGroups.artistsOf("local:all", tamil.songs))
        assertEquals(listOf("Anirudh", "Ilaiyaraaja"), artists.map { it.title })
        val anirudh = artists.first()
        // Reopened by id alone, the page lists the folder's songs only, not "c" from Other.
        assertEquals(listOf("a", "b"), LocalGroups.songsOf(anirudh.browseId, tracks).map { it.videoId })
        assertEquals("Anirudh", LocalGroups.groupOf(anirudh.browseId, tracks)?.title)
        assertEquals("local:all", LocalGroups.folderOf(anirudh.browseId))
        assertEquals(true, LocalGroups.isArtist(anirudh.browseId))
    }

    @Test fun albumsInAFolderCoverOnlyThatFolder() {
        val albums = JmFolderScope.scoped(tamil.browseId, LocalGroups.albumsOf("local:all", tamil.songs, emptyList()))
        val leo = albums.first { it.title == "Leo" }
        assertEquals(listOf("a", "b"), LocalGroups.songsOf(leo.browseId, tracks).map { it.videoId }.sorted())
    }

    @Test fun otherPagesAreLeftAlone() {
        val artists = LocalGroups.artistsOf("local:all", tracks)
        assertEquals(artists, JmFolderScope.scoped("local:all", artists))
        assertNull(JmFolderScope.split(artists.first().browseId))
        assertEquals(3, LocalGroups.songsOf(artists.first().browseId, tracks).size)
    }
}
