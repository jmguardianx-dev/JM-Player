package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JmLibraryExportTest {
    @Test fun headerThenOneCleanLinePerSong() {
        val text = JmLibraryExport.text(listOf(
            JmLibraryExport.Row("/m/a.flac", "Song\tOne", "K. J. Yesudas", year = "1985", genre = "Malayalam; Classical", seconds = 245, bpm = "92"),
            JmLibraryExport.Row("/m/b.mp3", "Two", "Vineeth"),
        ))
        val lines = text.lines().filter { it.isNotEmpty() && !it.startsWith("#") }
        assertEquals("path\ttitle\tartist\talbum\talbum_artist\tyear\tgenre\tseconds\tbpm\tlanguage", lines[0])
        assertEquals("/m/a.flac\tSong One\tK. J. Yesudas\t\t\t1985\tMalayalam; Classical\t245\t92\t", lines[1])
        assertEquals(10, lines[2].split('\t').size)
        assertTrue(text.startsWith("# JM Player library: 2 songs"))
    }

    @Test fun anAnswerInTheAskedFormImports() {
        val answer = "#EXTM3U\n#EXTINF:245,K. J. Yesudas - Song One\n/m/a.flac\n"
        val entries = JmM3u.parse(answer)
        assertEquals("/m/a.flac", entries.single().path)
        assertEquals("Song One", entries.single().title)
    }
}
