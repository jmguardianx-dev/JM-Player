package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmMusicFoldersTest {
    private val music = JmMusicFolders.normalize("/storage/emulated/0/Music/Malayalam")
    private val sd = JmMusicFolders.normalize("/storage/1234-ABCD/FLAC")

    @Test
    fun `no folders chosen allows every file`() {
        assertTrue(JmMusicFolders.isInside("/storage/emulated/0/WhatsApp/Media/a.opus", emptyList()))
    }

    @Test
    fun `files inside a chosen folder or its subfolders are allowed`() {
        val folders = listOf(music, sd)
        assertTrue(JmMusicFolders.isInside("/storage/emulated/0/Music/Malayalam/song.flac", folders))
        assertTrue(JmMusicFolders.isInside("/storage/emulated/0/Music/Malayalam/Album/01.flac", folders))
        assertTrue(JmMusicFolders.isInside("/storage/1234-ABCD/FLAC/x.flac", folders))
        assertTrue(JmMusicFolders.isInside("/STORAGE/emulated/0/music/malayalam/Song.FLAC", folders))
    }

    @Test
    fun `files outside, in a sibling with the same prefix, or without a path are not`() {
        val folders = listOf(music)
        assertFalse(JmMusicFolders.isInside("/storage/emulated/0/Recordings/call.m4a", folders))
        assertFalse(JmMusicFolders.isInside("/storage/emulated/0/Music/Malayalam Old/a.flac", folders))
        assertFalse(JmMusicFolders.isInside("/storage/emulated/0/Music/MalayalamX/a.flac", folders))
        assertFalse(JmMusicFolders.isInside(null, folders))
    }

    @Test
    fun `picker document ids map to absolute paths and labels`() {
        assertEquals(
            "/storage/emulated/0/Music/Malayalam" to "Music/Malayalam",
            JmMusicFolders.folderOfDocumentId("primary:Music/Malayalam"),
        )
        assertEquals("/storage/1234-ABCD/FLAC" to "FLAC", JmMusicFolders.folderOfDocumentId("1234-ABCD:FLAC"))
        assertEquals("/storage/1234-ABCD" to "1234-ABCD", JmMusicFolders.folderOfDocumentId("1234-ABCD:"))
        assertEquals(
            "/storage/emulated/0/Download/Music" to "Music",
            JmMusicFolders.folderOfDocumentId("raw:/storage/emulated/0/Download/Music"),
        )
    }
}
