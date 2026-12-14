package com.music.bitchord.jmplayer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class JmId3TagsTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Fake MPEG audio: a frame header (MPEG1, 44.1 kHz) then bytes that include FF 00 pairs. */
    private val audio = ByteArray(5000) { i -> if (i % 97 == 0) 0xFF.toByte() else (i * 7).toByte() }.also {
        it[0] = 0xFF.toByte(); it[1] = 0xFB.toByte(); it[2] = 0x90.toByte(); it[3] = 0x64
    }

    private fun syncsafe(n: Int) = byteArrayOf((n shr 21 and 0x7F).toByte(), (n shr 14 and 0x7F).toByte(), (n shr 7 and 0x7F).toByte(), (n and 0x7F).toByte())

    private fun frame3(id: String, data: ByteArray): ByteArray {
        val n = data.size
        return id.toByteArray() + byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte(), 0, 0) + data
    }

    private fun tag3(vararg frames: ByteArray, padding: Int = 100): ByteArray {
        val body = ByteArrayOutputStream().apply { frames.forEach { write(it) }; write(ByteArray(padding)) }.toByteArray()
        return byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0) + syncsafe(body.size) + body
    }

    private fun latin(s: String) = byteArrayOf(0) + s.toByteArray(Charsets.ISO_8859_1)

    private fun mp3(vararg frames: ByteArray, padding: Int = 100): File =
        tmp.newFile("song.mp3").apply { writeBytes(tag3(*frames, padding = padding) + audio) }

    private fun audioOf(f: File): ByteArray {
        val bytes = f.readBytes()
        val start = JmId3Tags.audioStart(f)!!.toInt()
        return bytes.copyOfRange(start, bytes.size)
    }

    @Test
    fun readsFramesAsFields() {
        val f = mp3(
            frame3("TIT2", latin("Song")), frame3("TPE1", latin("Band")), frame3("TALB", latin("Record")),
            frame3("TRCK", latin("3/12")), frame3("TCON", latin("(17)")), frame3("TYER", latin("1999")),
            frame3("TXXX", latin("REPLAYGAIN_TRACK_GAIN") + byteArrayOf(0) + "-6.50 dB".toByteArray()),
            frame3("USLT", byteArrayOf(1) + "eng".toByteArray() + byteArrayOf(0, 0) + "[00:01.00]Hé".toByteArray(Charsets.UTF_16)),
        )
        val info = JmFlacTags.info(f)!!
        assertEquals("Song", info.get("TITLE"))
        assertEquals("Band", info.get("ARTIST"))
        assertEquals("3/12", info.get("TRACKNUMBER"))
        assertEquals("Rock", info.get("GENRE"))
        assertEquals("1999", info.get("DATE"))
        assertEquals("-6.50 dB", info.get("REPLAYGAIN_TRACK_GAIN"))
        assertEquals("[00:01.00]Hé", info.lyrics())
        assertEquals(44100, info.rate)
        assertTrue(JmFlacTags.canWrite(f))
    }

    @Test
    fun writeChangesTagsAndKeepsAudioAndOtherFrames() {
        val unknown = frame3("PRIV", "owner\u0000data".toByteArray())
        val f = mp3(frame3("TIT2", latin("Old")), unknown, frame3("TRCK", latin("2/12")))
        JmFlacTags.write(f, JmFlacTags.Edit(mapOf(
            "TITLE" to "Neue Größe", "TRACKNUMBER" to "3", "LYRICS" to "[00:01.00]line", "UNSYNCEDLYRICS" to "[00:01.00]line",
            "REPLAYGAIN_ALBUM_GAIN" to "+1.20 dB", "SYNCEDLYRICS" to null, "DATE" to "2021-05-01",
        )))
        val info = JmFlacTags.info(f)!!
        assertEquals("Neue Größe", info.get("TITLE"))
        assertEquals("3/12", info.get("TRACKNUMBER")) // the total was kept
        assertEquals("[00:01.00]line", info.lyrics())
        assertEquals(1, info.comments.count { it.first == "LYRICS" }) // one USLT, not two
        assertEquals("+1.20 dB", info.get("REPLAYGAIN_ALBUM_GAIN"))
        assertEquals("2021", info.get("DATE")) // TYER in a 2.3 tag
        assertArrayEquals(audio, audioOf(f))
        assertTrue(f.readBytes().let { b -> String(b, Charsets.ISO_8859_1).contains("owner\u0000data") })
        assertFalse(File(f.parentFile, ".jm-song.mp3.bak").exists())
        assertFalse(File(f.parentFile, ".jm-song.mp3.tmp").exists())
        // And the ReplayGain reader used for playback sees the new tag.
        val rg = f.inputStream().use(JmReplayGain::readFlacTags)!!
        assertEquals(1.2, rg.albumGainDb!!, 0.001)
    }

    @Test
    fun smallEditStaysInTheTagArea() {
        val f = mp3(frame3("TIT2", latin("Old")), padding = 4000)
        val before = f.length()
        val edit = JmFlacTags.Edit(mapOf("TITLE" to "New title"))
        assertTrue(JmFlacTags.fitsInPlace(f, edit))
        JmFlacTags.write(f, edit)
        assertEquals(before, f.length())
        assertEquals("New title", JmFlacTags.info(f)!!.get("TITLE"))
        assertArrayEquals(audio, audioOf(f))
    }

    @Test
    fun fileWithoutATagGetsOne() {
        val f = tmp.newFile("bare.mp3").apply { writeBytes(audio) }
        JmFlacTags.write(f, JmFlacTags.Edit(mapOf("ARTIST" to "Someone", "REMOVED" to null)))
        assertEquals("Someone", JmFlacTags.info(f)!!.get("ARTIST"))
        assertArrayEquals(audio, audioOf(f))
    }

    @Test
    fun coverIsReplacedAndRemoved() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A,
            0, 0, 0, 13, 'I'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte(), 0, 0, 2, 0, 0, 0, 1, 0x80.toByte()) + ByteArray(40)
        val f = mp3(frame3("TIT2", latin("T")))
        JmFlacTags.write(f, JmFlacTags.Edit(cover = JmFlacTags.Picture(3, "image/png", "", 512, 384, 24, 0, png)))
        val meta = JmFlacTags.read(f)!!
        assertNotNull(meta.cover)
        assertArrayEquals(png, meta.cover!!.data)
        assertEquals(512 to 384, JmFlacTags.info(f)!!.cover)
        JmFlacTags.write(f, JmFlacTags.Edit(removeCover = true))
        assertNull(JmFlacTags.read(f)!!.cover)
        assertArrayEquals(audio, audioOf(f))
    }

    @Test
    fun version4TagsKeepTheirVersionAndWriteUtf8() {
        val body = ByteArrayOutputStream().apply {
            val d = byteArrayOf(3) + "Ünïcode".toByteArray(Charsets.UTF_8)
            write("TIT2".toByteArray()); write(syncsafe(d.size)); write(byteArrayOf(0, 0)); write(d)
            write(ByteArray(50))
        }.toByteArray()
        val tag = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 4, 0, 0) + syncsafe(body.size) + body
        val f = tmp.newFile("v4.mp3").apply { writeBytes(tag + audio) }
        assertEquals("Ünïcode", JmFlacTags.info(f)!!.get("TITLE"))
        JmFlacTags.write(f, JmFlacTags.Edit(mapOf("ALBUM" to "日本語", "DATE" to "2020-02-02")))
        assertEquals(4, f.readBytes()[3].toInt())
        val info = JmFlacTags.info(f)!!
        assertEquals("日本語", info.get("ALBUM"))
        assertEquals("2020-02-02", info.get("DATE"))
        assertEquals("Ünïcode", info.get("TITLE"))
        assertArrayEquals(audio, audioOf(f))
    }

    @Test
    fun notAnMp3IsNotWritable() {
        val f = tmp.newFile("notes.mp3").apply { writeText("hello") }
        assertFalse(JmFlacTags.canWrite(f))
        assertNull(JmFlacTags.info(f))
        assertTrue(JmFlacTags.taggable("/m/a.MP3"))
        assertFalse(JmFlacTags.taggable("/m/a.m4a"))
    }

    @Test
    fun severalGenresInV23AreJoined() {
        val f = mp3(frame3("TIT2", latin("Song")), frame3("TCON", latin("Rock")))
        JmFlacTags.write(f, JmFlacTags.Edit(mapOf("GENRE" to JmFlacTags.multi(listOf("Pop", "Dance")))))
        assertEquals("Pop; Dance", JmFlacTags.info(f)!!.get("GENRE"))
        assertEquals("Song", JmFlacTags.info(f)!!.get("TITLE"))
    }
}
