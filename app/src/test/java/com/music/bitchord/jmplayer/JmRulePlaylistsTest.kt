package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class JmRulePlaylistsTest {
    private fun song(id: String, path: String, artist: String = "A", title: String = id, duration: String? = "3:00") = Song(
        videoId = id, title = title, artist = artist, thumbnailUrl = null, durationText = duration,
        localUri = "content://$id", localPath = path,
    )

    private val songs = listOf(
        song("p1", "/storage/emulated/0/Music/Phonk/a.flac"),
        song("p2", "/storage/emulated/0/Music/Phonk/Old/b.flac"),
        song("x1", "/storage/emulated/0/Music/PhonkLike/c.flac"),
        song("m1", "/storage/emulated/0/Music/Mal/d.flac", artist = "K. J. Yesudas"),
        song("m2", "/storage/emulated/0/Music/Mal/e.flac", artist = "Vineeth"),
    )
    private val tags = mapOf(
        "/storage/emulated/0/Music/Mal/d.flac" to JmRulePlaylists.Tags("Malayalam", 1985),
        "/storage/emulated/0/Music/Mal/e.flac" to JmRulePlaylists.Tags("Malayalam; Pop", 2012),
    )

    private fun ids(rule: JmRulePlaylists.Rule) = JmRulePlaylists.build(rule, songs, tags).map { it.videoId }

    @Test fun folderTakesSubfoldersButNotLookalikes() {
        assertEquals(listOf("p1", "p2"), ids(JmRulePlaylists.Rule("r", "Phonk", folder = "Music/Phonk/")))
    }

    @Test fun genreAndYearsMustAllHold() {
        assertEquals(listOf("m1", "m2"), ids(JmRulePlaylists.Rule("r", "Mal", genre = "malayalam, tamil")))
        assertEquals(listOf("m1"), ids(JmRulePlaylists.Rule("r", "Old Mal", genre = "Malayalam", yearTo = 1999)))
        assertEquals(listOf("m2"), ids(JmRulePlaylists.Rule("r", "New", yearFrom = 2000)))
        assertEquals(listOf("m1"), ids(JmRulePlaylists.Rule("r", "KJY", artist = "yesudas")))
    }

    @Test fun relinkFindsMovedSongsOnly() {
        val old = song("old", "/storage/emulated/0/Download/Song One.flac", title = "Song One").copy(localUri = "content://old")
        val stay = song("p1", "/storage/emulated/0/Music/Phonk/a.flac")
        val gone = song("gone", "/x/Nothing Like It.flac", title = "Nothing Like It").copy(localUri = "content://gone")
        val moved = song("new", "/storage/emulated/0/Music/Song One.flac", title = "Song One").copy(localUri = "content://new")
        val plan = JmRelink.plan(listOf(old, stay, gone), songs + moved)
        assertEquals(mapOf("content://old" to "content://new"), plan.mapValues { it.value.localUri })
    }
}
