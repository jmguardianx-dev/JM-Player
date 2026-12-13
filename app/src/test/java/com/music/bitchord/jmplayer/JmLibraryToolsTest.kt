package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmLibraryToolsTest {
    private data class F(val title: String, val artist: String, val s: Int?, val name: String)

    private fun groups(vararg f: F) = JmDupes.groups(f.toList(), { it.title }, { it.artist }, { it.s }, { it.name })

    @Test fun duplicatesMatchTitleArtistAndLength() {
        val g = groups(
            F("Clocks", "Coldplay", 307, "Clocks.flac"),
            F("Clocks (Remastered)", "Coldplay feat. Nobody", 308, "Clocks (1).flac"),
            F("Clocks", "Coldplay", 420, "Clocks live.flac"),
            F("Yellow", "Coldplay", 266, "Yellow.flac"),
        )
        assertEquals(1, g.size)
        assertEquals(listOf("Clocks.flac", "Clocks (1).flac"), g[0].members.map { it.name })
        assertTrue(g[0].sameFileName)
    }

    @Test fun duplicatesKeepOtherScripts() {
        val g = groups(F("മലരേ", "Vijay Yesudas", 300, "a.flac"), F("മലരേ", "Vijay Yesudas", 301, "b.mp3"), F("Malare", "Vijay Yesudas", 300, "c.flac"))
        assertEquals(1, g.size)
        assertFalse(g[0].sameFileName)
    }

    @Test fun copyNames() {
        assertTrue(JmDupes.looksLikeCopy("Song (1).flac"))
        assertTrue(JmDupes.looksLikeCopy("Song - Copy.flac"))
        assertFalse(JmDupes.looksLikeCopy("Song.flac"))
        assertEquals(JmDupes.fileKey("/x/01 - Song.flac"), JmDupes.fileKey("/y/Song - Copy.flac"))
    }

    private fun item(info: JmFlacTags.Info?, lyrics: JmLibraryScan.Lyrics = JmLibraryScan.Lyrics.TIMED, path: String = "/storage/emulated/0/Music/Malayalam/a.flac") =
        JmLibraryScan.Item(Song("id", "A", "Artist", null, durationText = "3:00", albumName = "Album", localPath = path), path, 1, 180, info, lyrics)

    @Test fun healthChecks() {
        val good = JmFlacTags.Info(
            listOf("ARTIST" to "X", "ALBUM" to "Y", "GENRE" to "Pop", "DATE" to "2019", "TRACKNUMBER" to "1", "REPLAYGAIN_TRACK_GAIN" to "-5 dB"),
            1200 to 1200, 44100, 16,
        )
        assertEquals(emptySet<JmHealth.Issue>(), JmHealth.issues(item(good), 500, false))
        val bare = JmFlacTags.Info(listOf("ARTIST" to "X"), 300 to 300, 44100, 16)
        val issues = JmHealth.issues(item(bare, JmLibraryScan.Lyrics.UNTIMED), 500, true)
        assertEquals(
            setOf(
                JmHealth.Issue.UNTIMED_LYRICS, JmHealth.Issue.SMALL_COVER, JmHealth.Issue.NO_GENRE, JmHealth.Issue.NO_YEAR,
                JmHealth.Issue.NO_TRACK, JmHealth.Issue.NO_REPLAYGAIN, JmHealth.Issue.DUPLICATE,
            ),
            issues,
        )
        // The album falls back to what MediaStore says, so it isn't flagged.
        assertFalse(JmHealth.Issue.NO_ALBUM in issues)
    }

    @Test fun healthFiltersCombine() {
        val it = item(JmFlacTags.Info(emptyList(), null, 44100, 16), JmLibraryScan.Lyrics.NONE)
        val issues = setOf(JmHealth.Issue.NO_LYRICS, JmHealth.Issue.NO_COVER)
        assertTrue(JmHealth.matches(it, issues, setOf(JmHealth.Issue.NO_LYRICS), false, JmHealth.Narrow.FOLDER, "malayalam"))
        assertFalse(JmHealth.matches(it, issues, setOf(JmHealth.Issue.NO_LYRICS), false, JmHealth.Narrow.FOLDER, "Tamil"))
        assertFalse(JmHealth.matches(it, issues, setOf(JmHealth.Issue.NO_LYRICS, JmHealth.Issue.NO_GENRE), true, JmHealth.Narrow.FOLDER, ""))
        assertTrue(JmHealth.matches(it, issues, setOf(JmHealth.Issue.NO_LYRICS, JmHealth.Issue.NO_GENRE), false, JmHealth.Narrow.FOLDER, ""))
    }

    @Test fun durations() {
        assertEquals(225, JmLibraryScan.seconds("3:45"))
        assertEquals(3723, JmLibraryScan.seconds("1:02:03"))
        assertEquals(null, JmLibraryScan.seconds("abc"))
    }

    @Test fun lyricsEditorBuildsLrc() {
        val lines = listOf(JmLrcText.Line("First", 1_000), JmLrcText.Line("Second", null), JmLrcText.Line("Third", 65_432))
        assertEquals("[00:01.00]First\n[00:01.00]Second\n[01:05.43]Third", JmLrcText.build(lines))
        assertEquals("First\nSecond", JmLrcText.build(listOf(JmLrcText.Line("First", null), JmLrcText.Line("Second", null))))
        val parsed = JmLrcText.parse("[00:01.00]First\n[01:05.43]Third")
        assertEquals(listOf(JmLrcText.Line("First", 1_000), JmLrcText.Line("Third", 65_430)), parsed)
        // Editing the words keeps times on unchanged lines only.
        assertEquals(
            listOf(JmLrcText.Line("First", 1_000), JmLrcText.Line("Changed", null)),
            JmLrcText.retext(parsed, "First\nChanged"),
        )
    }
}
