package com.music.bitchord.jmplayer

import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.LocalMusicSort
import org.junit.Assert.assertEquals
import org.junit.Test

class JmFolderViewTest {
    private fun song(added: Long, modified: Long) =
        Song(videoId = "s$added", title = "t", artist = "a", thumbnailUrl = null, localDateAddedSeconds = added, localDateModifiedSeconds = modified)

    private fun group(title: String, vararg songs: Song) =
        LocalGroup(browseId = title, title = title, subtitle = "", thumbnailUrl = null, type = BrowseType.OTHER, songs = songs.toList())

    private val groups = listOf(
        group("beta", song(10, 300)),
        group("Alpha", song(30, 100), song(5, 50)),
        group("gamma", song(20, 200)),
    )

    @Test fun byName() {
        assertEquals(listOf("Alpha", "beta", "gamma"), JmFolderView.sorted(groups, LocalMusicSort.TITLE_ASC).map { it.title })
        assertEquals(listOf("gamma", "beta", "Alpha"), JmFolderView.sorted(groups, LocalMusicSort.TITLE_DESC).map { it.title })
    }

    @Test fun byNewestSong() {
        assertEquals(listOf("Alpha", "gamma", "beta"), JmFolderView.sorted(groups, LocalMusicSort.DATE_ADDED).map { it.title })
        assertEquals(listOf("beta", "gamma", "Alpha"), JmFolderView.sorted(groups, LocalMusicSort.DATE_MODIFIED).map { it.title })
    }
}
