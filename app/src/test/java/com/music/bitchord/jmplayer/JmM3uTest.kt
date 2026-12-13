package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JmM3uTest {
    private fun song(path: String, title: String, artist: String, duration: String = "3:30") =
        Song(videoId = path, title = title, artist = artist, thumbnailUrl = null, durationText = duration, localUri = "content://$path", localPath = path)

    private val library = listOf(
        song("/storage/emulated/0/Music/Phonk/Murder In My Mind.flac", "Murder In My Mind", "Kordhell", "2:24"),
        song("/storage/emulated/0/Music/Tamil/Hukum.flac", "Hukum", "Anirudh Ravichander", "3:27"),
        song("/storage/emulated/0/Music/A/Intro.flac", "Intro", "Band A", "1:00"),
        song("/storage/emulated/0/Music/B/Intro.flac", "Intro", "Band B", "2:00"),
    )

    @Test fun readsExtinfAndPaths() {
        val text = "\uFEFF#EXTM3U\r\n#EXTINF:144,Kordhell - Murder In My Mind\r\nC:\\Users\\Joel\\Music\\Phonk\\Murder In My Mind.flac\r\n\r\nfile:///sdcard/Music/Tamil/Hukum.flac\n"
        val entries = JmM3u.parse(text)
        assertEquals(2, entries.size)
        assertEquals(JmM3u.Entry("C:/Users/Joel/Music/Phonk/Murder In My Mind.flac", "Murder In My Mind", "Kordhell", 144), entries[0])
        assertEquals("/sdcard/Music/Tamil/Hukum.flac", entries[1].path)
        assertEquals("Hukum", entries[1].title)
    }

    @Test fun matchesByPathTailThenNameThenTags() {
        val entries = listOf(
            JmM3u.Entry("/sdcard/Music/Phonk/Murder In My Mind.flac"),
            JmM3u.Entry("D:/Old/Hukum.flac"),
            JmM3u.Entry("x/y/hukum (from jailer).mp3", title = "Hukum (From \"Jailer\")", artist = "Anirudh Ravichander", seconds = 206),
            JmM3u.Entry("/nowhere/Not Here.flac", title = "Not Here", artist = "Nobody"),
        )
        val report = JmM3u.match(entries, library)
        val r = report.results
        assertEquals(JmM3u.How.PATH, (r[0] as JmM3u.Result.Matched).how)
        assertEquals(JmM3u.How.FILE_NAME, (r[1] as JmM3u.Result.Matched).how)
        assertEquals(JmM3u.How.TAGS, (r[2] as JmM3u.Result.Matched).how)
        assertTrue(r[3] is JmM3u.Result.Missing)
    }

    @Test fun sameFileNameUsesFolderElseUnsure() {
        val r = JmM3u.match(listOf(JmM3u.Entry("E:/B/Intro.flac", title = null), JmM3u.Entry("E:/C/Intro.flac", title = null)), library).results
        assertEquals("/storage/emulated/0/Music/B/Intro.flac", (r[0] as JmM3u.Result.Matched).song.localPath)
        assertTrue(r[1] is JmM3u.Result.Unsure)
    }

    @Test fun titleWithoutArtistIsUnsure() {
        val r = JmM3u.match(listOf(JmM3u.Entry("z/Unknown file.mp3", title = "Hukum")), library).results
        assertTrue(r[0] is JmM3u.Result.Unsure)
    }

    @Test fun writesRelativeWhereItCan() {
        val text = JmM3u.write(library.take(2), relativeTo = "/storage/emulated/0/Music")
        assertEquals(
            "#EXTM3U\n#EXTINF:144,Kordhell - Murder In My Mind\nPhonk/Murder In My Mind.flac\n#EXTINF:207,Anirudh Ravichander - Hukum\nTamil/Hukum.flac\n",
            text,
        )
        // What it writes reads back to the same songs.
        val back = JmM3u.match(JmM3u.parse(text), library).matched.map { it.song }
        assertEquals(library.take(2), back)
    }
}
