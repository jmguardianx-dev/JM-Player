package com.music.bitchord.jmplayer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class JmFlacTagsTest {
    private val audio = ByteArray(50_000) { (it * 31 % 251).toByte() }

    private fun flac(
        comments: List<Pair<String, String>>,
        withCover: Boolean = true,
        padding: Int = 10,
        cover: JmFlacTags.Picture = JmFlacTags.Picture(3, "image/jpeg", "", 600, 600, 24, 0, ByteArray(300) { 7 }),
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray())
        val streamInfo = ByteArray(34).also {
            // 44100 Hz, 2 channels, 24-bit: rate 20 bits, channels-1 3 bits, bits-1 5 bits.
            val v = (44100L shl 12) or (1L shl 9) or (23L shl 4)
            it[10] = (v shr 24).toByte(); it[11] = (v shr 16).toByte(); it[12] = (v shr 8).toByte(); it[13] = v.toByte()
        }
        val blocks = mutableListOf(0 to streamInfo, 4 to JmFlacTags.commentBlock("ref libFLAC", comments))
        if (withCover) blocks += 6 to JmFlacTags.pictureBlock(cover)
        blocks += 1 to ByteArray(padding)
        blocks.forEachIndexed { i, (t, d) ->
            out.write((if (i == blocks.lastIndex) 0x80 else 0) or t)
            out.write(d.size shr 16); out.write(d.size shr 8 and 0xFF); out.write(d.size and 0xFF); out.write(d)
        }
        out.write(audio)
        return out.toByteArray()
    }

    private fun temp(bytes: ByteArray): File = Files.createTempDirectory("jmflac").toFile().let { dir -> File(dir, "song.flac").apply { writeBytes(bytes) } }

    @Test fun readsTagsCoverAndFormat() {
        val meta = JmFlacTags.read(temp(flac(listOf("TITLE" to "Clocks", "ARTIST" to "Coldplay"))))!!
        assertEquals("Clocks", meta.get("title"))
        assertEquals(600, meta.cover!!.width)
        assertEquals(Triple(44100, 24, 2), meta.streamInfo)
    }

    @Test fun editKeepsOtherTagsCoverAndAudio() {
        val file = temp(flac(listOf("TITLE" to "Clocks", "ARTIST" to "Coldplay", "REPLAYGAIN_TRACK_GAIN" to "-6.1 dB", "LYRICS" to "old")))
        JmFlacTags.write(file, JmFlacTags.Edit(set = mapOf("LYRICS" to "[00:01.00]Lights go out", "GENRE" to "Rock", "ARTIST" to null)))
        val meta = JmFlacTags.read(file)!!
        assertEquals(listOf("TITLE" to "Clocks", "REPLAYGAIN_TRACK_GAIN" to "-6.1 dB", "LYRICS" to "[00:01.00]Lights go out", "GENRE" to "Rock"), meta.comments)
        assertEquals(600, meta.cover!!.width)
        val bytes = file.readBytes()
        assertArrayEquals(audio, bytes.copyOfRange(meta.audioStart.toInt(), bytes.size))
        // No leftovers beside the song.
        assertEquals(listOf("song.flac"), file.parentFile!!.list()!!.toList())
    }

    @Test fun replacesTheCover() {
        val file = temp(flac(listOf("TITLE" to "A")))
        JmFlacTags.write(file, JmFlacTags.Edit(cover = JmFlacTags.Picture(3, "image/png", "", 1200, 1200, 24, 0, ByteArray(10) { 1 })))
        val pics = JmFlacTags.read(file)!!.pictures
        assertEquals(1, pics.size)
        assertEquals(1200, pics[0].width)
    }

    @Test fun refusesWhatIsNotFlac() {
        val file = temp("ID3 not a flac".toByteArray())
        assertNull(JmFlacTags.read(file))
        assertTrue(runCatching { JmFlacTags.write(file, JmFlacTags.Edit(set = mapOf("A" to "b"))) }.isFailure)
        assertEquals("ID3 not a flac", file.readText())
    }

    @Test fun smallEditStaysInsideTheTagArea() {
        val file = temp(flac(listOf("TITLE" to "A"), padding = 8000))
        val before = file.length()
        val start = JmFlacTags.read(file)!!.audioStart
        JmFlacTags.write(file, JmFlacTags.Edit(set = mapOf("GENRE" to "Malayalam")))
        val meta = JmFlacTags.read(file)!!
        assertEquals("Malayalam", meta.get("GENRE"))
        assertEquals(before, file.length())
        assertEquals(start, meta.audioStart)
        assertEquals(listOf("song.flac"), file.parentFile!!.list()!!.toList())
    }

    @Test fun refusesWhileAnOldBackupIsThere() {
        val file = temp(flac(listOf("TITLE" to "A")))
        java.io.File(file.parentFile, ".jm-song.flac.bak").writeText("x")
        assertTrue(runCatching { JmFlacTags.write(file, JmFlacTags.Edit(set = mapOf("GENRE" to "Rock"))) }.isFailure)
        assertEquals("A", JmFlacTags.read(file)!!.get("TITLE"))
        assertNull(JmFlacTags.read(file)!!.get("GENRE"))
    }

    @Test fun infoReadsTagsAndCoverSizeOnly() {
        val info = JmFlacTags.info(temp(flac(listOf("TITLE" to "Clocks", "GENRE" to ""))))!!
        assertEquals("Clocks", info.get("title"))
        assertNull(info.get("GENRE"))
        assertEquals(600 to 600, info.cover)
        assertEquals(44100, info.rate)
        assertEquals(24, info.bits)
        assertNull(JmFlacTags.info(temp(flac(listOf("TITLE" to "A"), withCover = false)))!!.cover)
    }

    private fun jpeg(w: Int, h: Int): ByteArray = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(),
        0xFF.toByte(), 0xE0.toByte(), 0, 6, 1, 2, 3, 4, // APP0, 4 bytes of data
        0xFF.toByte(), 0xC0.toByte(), 0, 11, 8, (h shr 8).toByte(), h.toByte(), (w shr 8).toByte(), w.toByte(), 3, 0, 0, 0,
    ) + ByteArray(100)

    @Test fun coverSizeFromTheImageWhenTheTagSaysZero() {
        val pic = JmFlacTags.Picture(3, "image/jpeg", "", 0, 0, 0, 0, jpeg(1400, 1200))
        val info = JmFlacTags.info(temp(flac(listOf("TITLE" to "A"), cover = pic)))!!
        assertEquals(1400 to 1200, info.cover)
        assertEquals("A", info.get("TITLE"))
        assertEquals(44100, info.rate)
    }

    @Test fun imageSizeReadsPngAndJpeg() {
        val png = ByteArray(30).also {
            byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()).copyInto(it)
            it[18] = 0x05; it[19] = 0xDC.toByte() // width 1500
            it[22] = 0x03; it[23] = 0xE8.toByte() // height 1000
        }
        assertEquals(1500 to 1000, JmFlacTags.imageSize(png))
        assertEquals(3000 to 3000, JmFlacTags.imageSize(jpeg(3000, 3000)))
        assertNull(JmFlacTags.imageSize(ByteArray(40)))
    }

    @Test fun sweepRemovesLeftoversAndRestoresAHalfWrittenSong() {
        val bytes = flac(listOf("TITLE" to "Whole"))
        val song = temp(bytes)
        val dir = song.parentFile
        val old = System.currentTimeMillis() - 3_600_000L
        // A temp copy, and a full backup beside a song cut short mid-copy.
        File(dir, ".jm-song.flac.tmp").apply { writeBytes(ByteArray(10)); setLastModified(old) }
        File(dir, ".jm-song.flac.bak").apply { writeBytes(bytes); setLastModified(old) }
        song.writeBytes(bytes.copyOf(bytes.size - 20_000))
        assertEquals(2, JmFlacTags.sweepLeftovers(dir))
        assertArrayEquals(bytes, song.readBytes())
        assertTrue(dir.listFiles()!!.none { it.name.startsWith(".jm-") })
    }

    @Test fun sweepLeavesRecentLeftoversAndDropsBackupOfAWholeSong() {
        val bytes = flac(listOf("TITLE" to "Whole"))
        val song = temp(bytes)
        val dir = song.parentFile
        val fresh = File(dir, ".jm-song.flac.tmp").apply { writeBytes(ByteArray(10)) }
        assertEquals(0, JmFlacTags.sweepLeftovers(dir))
        assertTrue(fresh.exists())
        File(dir, ".jm-song.flac.bak").apply { writeBytes(bytes); setLastModified(System.currentTimeMillis() - 3_600_000L) }
        fresh.setLastModified(System.currentTimeMillis() - 3_600_000L)
        assertEquals(2, JmFlacTags.sweepLeftovers(dir))
        assertArrayEquals(bytes, song.readBytes())
    }

    @Test
    fun severalValuesBecomeSeparateComments() {
        val out = JmFlacTags.applied(
            listOf("TITLE" to "Song", "GENRE" to "Rock", "GENRE" to "Metal", "ARTIST" to "Band"),
            mapOf("GENRE" to JmFlacTags.multi(listOf("Pop", " Dance ", "pop"))),
        )
        assertEquals(listOf("TITLE" to "Song", "GENRE" to "Pop", "GENRE" to "Dance", "ARTIST" to "Band"), out)
    }
}
