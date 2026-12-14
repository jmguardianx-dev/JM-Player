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

    @Test fun pickedArtistsMatchJointCredits() {
        val list = listOf(song("a", "/m/a.flac", artist = "Anirudh"), song("b", "/m/b.flac", artist = "Anirudh, Vijay"),
            song("c", "/m/c.flac", artist = "Vijay"), song("d", "/m/d.flac", artist = "Anirudhan"))
        val ids = JmRulePlaylists.build(JmRulePlaylists.Rule("r", "A", artists = listOf("Anirudh")), list, emptyMap()).map { it.videoId }
        assertEquals(listOf("a", "b"), ids)
    }

    @Test fun bpmBelowBetweenAbove() {
        val list = listOf(song("s", "/m/s.flac"), song("m", "/m/m.flac"), song("f", "/m/f.flac"), song("n", "/m/n.flac"))
        val t = mapOf("/m/s.flac" to JmRulePlaylists.Tags(null, null, 90.0), "/m/m.flac" to JmRulePlaylists.Tags(null, null, 120.0),
            "/m/f.flac" to JmRulePlaylists.Tags(null, null, 150.0))
        fun ids(r: JmRulePlaylists.Rule) = JmRulePlaylists.build(r, list, t).map { it.videoId }
        assertEquals(listOf("s"), ids(JmRulePlaylists.Rule("r", "x", bpmTo = 120)))
        assertEquals(listOf("m", "s"), ids(JmRulePlaylists.Rule("r", "x", bpmFrom = 90, bpmTo = 120)).sorted())
        assertEquals(listOf("f"), ids(JmRulePlaylists.Rule("r", "x", bpmFrom = 120)))
    }

    @Test fun bpmTagsRead() {
        assertEquals(128.0, JmRulePlaylists.bpmOf("128")!!, 0.0)
        assertEquals(127.9, JmRulePlaylists.bpmOf(" 127,9 BPM")!!, 0.001)
        assertEquals(null, JmRulePlaylists.bpmOf("0"))
        assertEquals(null, JmRulePlaylists.bpmOf("fast"))
    }

    @Test fun pickerOptionsSplitGenres() {
        val (genres, artists) = JmRulePlaylists.options(songs, tags.values + JmRulePlaylists.Tags("pop", null))
        assertEquals(listOf("Malayalam", "Pop"), genres)
        assertEquals(listOf("A", "K. J. Yesudas", "Vineeth"), artists)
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
