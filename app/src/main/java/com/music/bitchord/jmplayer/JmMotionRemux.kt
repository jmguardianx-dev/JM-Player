package com.music.bitchord.jmplayer

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Saved motion art as a plain MP4. A clip is saved from Apple's HLS stream, so
 * the file is the stream's pieces joined: fragmented MP4 (or MPEG-TS) with no
 * index. A player has to read such a file from the top to start it and can't
 * seek in it, and the motion art player seeks to loop and to pick up where a
 * still left off: slow starts, and sometimes no start at all. Rewritten here
 * into an ordinary MP4 with its index, the video copied as it is (no
 * re-encoding, so no quality lost and only a second or two per clip).
 */
object JmMotionRemux {
    /** Whether [file] still needs rewriting: MPEG-TS, or an MP4 made of fragments. */
    fun needs(file: File): Boolean {
        if (file.extension.equals("ts", ignoreCase = true)) return true
        return runCatching { fragmented(file) }.getOrDefault(false)
    }

    /** Walks the top-level boxes: a `moof` means fragments, a `moov` before any means a normal file. */
    internal fun fragmented(file: File): Boolean = RandomAccessFile(file, "r").use { f ->
        var pos = 0L
        val len = f.length()
        val head = ByteArray(16)
        var boxes = 0
        while (pos + 8 <= len && boxes < 64) {
            f.seek(pos)
            f.readFully(head, 0, 8)
            var size = ((head[0].toLong() and 0xFF) shl 24) or ((head[1].toLong() and 0xFF) shl 16) or
                ((head[2].toLong() and 0xFF) shl 8) or (head[3].toLong() and 0xFF)
            val type = String(head, 4, 4, Charsets.ISO_8859_1)
            if (size == 1L) {
                f.readFully(head, 8, 8)
                size = (8 until 16).fold(0L) { acc, i -> (acc shl 8) or (head[i].toLong() and 0xFF) }
            } else if (size == 0L) {
                size = len - pos
            }
            if (type == "moof" || type == "mvex") return@use true
            if (type == "mdat") return@use false
            if (type == "moov") {
                // An index with mvex inside is fragmented too.
                val body = ByteArray(minOf(size, 1L shl 20).toInt())
                f.seek(pos)
                f.readFully(body, 0, body.size)
                var i = 0
                val last = body.size - 4
                while (i <= last) {
                    if (body[i] == 'm'.code.toByte() && body[i + 1] == 'v'.code.toByte() &&
                        body[i + 2] == 'e'.code.toByte() && body[i + 3] == 'x'.code.toByte()
                    ) return@use true
                    i++
                }
                return@use false
            }
            if (size < 8) return@use false
            pos += size
            boxes++
        }
        false
    }

    /** Copies [input]'s video into [output] as a plain MP4. False (and [output] removed) when it can't. */
    fun remux(input: File, output: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        val ok = runCatching {
            extractor.setDataSource(input.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return@runCatching false
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            val m = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            val out = m.addTrack(format)
            m.start()
            val size = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(1 shl 20) else 2 shl 20
            val buffer = ByteBuffer.allocate(size)
            val info = MediaCodec.BufferInfo()
            var samples = 0
            while (true) {
                buffer.clear()
                val n = extractor.readSampleData(buffer, 0)
                if (n < 0) break
                info.set(0, n, extractor.sampleTime, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                m.writeSampleData(out, buffer, info)
                samples++
                extractor.advance()
            }
            m.stop()
            samples > 0
        }.getOrDefault(false)
        runCatching { muxer?.release() }
        extractor.release()
        if (!ok || output.length() == 0L) {
            output.delete()
            return false
        }
        return true
    }
}
