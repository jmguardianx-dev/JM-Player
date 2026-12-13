package com.music.bitchord.jmplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class JmMotionRemuxTest {
    private fun box(type: String, body: ByteArray = ByteArray(0)): ByteArray {
        val size = 8 + body.size
        return byteArrayOf((size ushr 24).toByte(), (size ushr 16).toByte(), (size ushr 8).toByte(), size.toByte()) +
            type.toByteArray(Charsets.ISO_8859_1) + body
    }

    private fun file(vararg boxes: ByteArray): File {
        val out = ByteArrayOutputStream()
        boxes.forEach(out::write)
        return File.createTempFile("clip", ".mp4").apply { writeBytes(out.toByteArray()); deleteOnExit() }
    }

    @Test
    fun streamPiecesAreFragmented() {
        val f = file(box("ftyp", ByteArray(8)), box("moov", box("mvex", ByteArray(4))), box("moof", ByteArray(8)), box("mdat", ByteArray(16)))
        assertTrue(JmMotionRemux.fragmented(f))
        assertTrue(JmMotionRemux.needs(f))
    }

    @Test
    fun plainMp4IsLeftAlone() {
        val f = file(box("ftyp", ByteArray(8)), box("moov", box("trak", ByteArray(8))), box("mdat", ByteArray(16)))
        assertFalse(JmMotionRemux.fragmented(f))
    }

    @Test
    fun transportStreamNeedsRewrite() {
        val f = File.createTempFile("clip", ".ts").apply { writeBytes(ByteArray(188)); deleteOnExit() }
        assertTrue(JmMotionRemux.needs(f))
    }
}
