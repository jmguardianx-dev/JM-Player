package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JmFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun song(dir: File, name: String, bytes: Int = 4096): File =
        File(dir, name).apply { writeBytes(ByteArray(bytes) { (it % 251).toByte() }) }

    @Test
    fun `copy is verified and leaves no temporary file`() {
        val a = tmp.newFolder("a"); val b = tmp.newFolder("b")
        val src = song(a, "x.flac")
        val out = JmSafeFile.copyInto(src, b)
        assertEquals(File(b, "x.flac"), out)
        assertTrue(src.exists())
        assertTrue(out.readBytes().contentEquals(src.readBytes()))
        assertEquals(listOf("x.flac"), b.list()!!.toList())
    }

    @Test
    fun `copy never overwrites a file with the same name`() {
        val a = tmp.newFolder("a"); val b = tmp.newFolder("b")
        val src = song(a, "x.flac")
        song(b, "x.flac", 10)
        assertEquals("x (2).flac", JmSafeFile.copyInto(src, b).name)
        assertEquals(10L, File(b, "x.flac").length())
    }

    @Test
    fun `move takes the file out of its old folder`() {
        val a = tmp.newFolder("a"); val b = tmp.newFolder("b")
        val src = song(a, "x.mp3")
        val out = JmSafeFile.moveInto(src, b)
        assertFalse(src.exists())
        assertEquals(4096L, out.length())
    }

    @Test
    fun `a missing source fails and writes nothing`() {
        val b = tmp.newFolder("b")
        assertTrue(runCatching { JmSafeFile.copyInto(File(b, "nope.mp3"), b) }.isFailure)
        assertEquals(0, b.list()!!.size)
    }

    @Test
    fun `rename keeps the extension and refuses a taken name`() {
        val a = tmp.newFolder("a")
        val src = song(a, "old.opus")
        song(a, "taken.opus")
        assertTrue(runCatching { JmSafeFile.rename(src, "taken") }.isFailure)
        assertTrue(src.exists())
        val out = JmSafeFile.rename(src, "New name")
        assertEquals("New name.opus", out.name)
        assertFalse(src.exists())
    }

    @Test
    fun `names with path characters are refused`() {
        assertNull(JmSafeFile.cleanBase("a/b"))
        assertNull(JmSafeFile.cleanBase(" "))
        assertNull(JmSafeFile.cleanBase(".hidden"))
        assertNotNull(JmSafeFile.cleanBase("Song - Live (2024)"))
    }

    @Test
    fun `leftover temporary copies are cleared`() {
        val a = tmp.newFolder("a")
        File(a, ".jm-x.flac.tmp").writeText("partial")
        song(a, "keep.flac")
        JmSafeFile.clearLeftovers(a)
        assertEquals(listOf("keep.flac"), a.list()!!.toList())
    }

    @Test
    fun `queue edits keep the current song`() {
        assertEquals(3, JmQueueEdits.indexAfterMove(current = 2, from = 2, to = 3))
        assertEquals(1, JmQueueEdits.indexAfterMove(current = 2, from = 0, to = 4))
        assertEquals(3, JmQueueEdits.indexAfterMove(current = 2, from = 5, to = 1))
        assertEquals(1, JmQueueEdits.indexAfterRemove(current = 2, removed = 0, newSize = 4))
        assertEquals(1, JmQueueEdits.indexAfterRemove(current = 2, removed = 2, newSize = 2))
    }
}
