package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JmClipsTest {
    private val song = Song(videoId = "1", title = "I Want to Know What Love Is", artist = "Foreigner", thumbnailUrl = null, albumName = "No End in Sight")
    private val onPhone = { c: JmMotionArt.Clip? -> c?.file != null }

    @Test fun albumClipPlaysWhenTheSongWasCheckedAndHasNone() {
        val index = JmMotionArt.Index(
            albums = mapOf(JmMotionArt.albumKey("No End in Sight", "Foreigner")!! to JmMotionArt.Clip(file = "a.mp4", checked = 1)),
            songs = mapOf(JmMotionArt.keyOf(song) to JmMotionArt.Clip(checked = 1)),
        )
        val p = JmMotionArt.playing(song, index, onPhone)!!
        assertTrue(p.ofAlbum)
        assertEquals("a.mp4", p.clip.file)
        // Under an older album name the store has nothing: what the file's tags are read for.
        assertNull(JmMotionArt.playing(song.copy(albumName = "Greatest Hits"), index, onPhone))
    }

    @Test fun aPickFollowsTheFileWhateverTheQueueCallsIt() {
        val index = JmMotionArt.Index(
            songs = mapOf("k" to JmMotionArt.Clip(file = "p.mp4", checked = 1, chosen = true)),
            picks = mapOf("/m/a.flac" to "s:k"),
        )
        val old = song.copy(title = "Old name", albumName = null, localPath = "/m/a.flac")
        assertEquals("p.mp4", JmMotionArt.playing(old, index, onPhone)!!.clip.file)
        assertNull(JmMotionArt.playing(old.copy(localPath = "/m/b.flac"), index, onPhone))
    }

    @Test fun ownClipComesFirst() {
        val index = JmMotionArt.Index(
            albums = mapOf(JmMotionArt.albumKey("No End in Sight", "Foreigner")!! to JmMotionArt.Clip(file = "a.mp4", checked = 1)),
            songs = mapOf(JmMotionArt.keyOf(song) to JmMotionArt.Clip(file = "s.mp4", checked = 1)),
        )
        assertFalse(JmMotionArt.playing(song, index, onPhone)!!.ofAlbum)
    }

    @Test fun unknownAlbumIsNoAlbum() =
        assertEquals(JmMotionArt.keyOf(song.copy(albumName = null)), JmMotionArt.keyOf(song.copy(albumName = "<unknown>")))

    @Test fun whatReplacesTheClipShowing() {
        assertTrue(JmClips.replaces(null, "file:///a", false))
        assertTrue(JmClips.replaces("file:///a", "file:///b", false))
        assertFalse(JmClips.replaces("https://x", "file:///a", false))
        assertTrue(JmClips.replaces("https://x", "file:///a", true))
        assertFalse(JmClips.replaces("file:///a", null, true))
        assertFalse(JmClips.replaces("file:///a", "file:///a", true))
    }
}
