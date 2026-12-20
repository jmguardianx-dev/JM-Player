package com.music.bitchord.jmplayer

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale

/**
 * Reads and edits an MP3's ID3v2 tag (versions 2.3 and 2.4), keeping every
 * frame it doesn't change byte for byte and the audio untouched. Its tags are
 * shown to the rest of the app as Vorbis-style fields (TITLE, ARTIST, LYRICS,
 * REPLAYGAIN_TRACK_GAIN ...), the same names [JmFlacTags] uses, so the tag
 * editor, lyrics embed, covers and ReplayGain work on MP3s unchanged.
 *
 * Fields with an ID3 frame of their own go there (TIT2, TPE1, USLT, APIC ...);
 * anything else goes in a TXXX frame named after the field, which is where
 * other taggers put ReplayGain too. [JmFlacTags.write] does the safe write.
 * ID3v2.2 tags (very old) are read for nothing and not written.
 */
internal object JmId3Tags {
    class Frame(val id: String, val flags: Int, val data: ByteArray)

    /** A file's ID3v2 tag: [major] 3 or 4 (3 when the file has none yet). */
    class Tag(val major: Int, val frames: List<Frame>, val audioStart: Long)

    /** No real tag comes near this; a bigger claim is a broken file. */
    private const val MAX_TAG = 64 * 1024 * 1024
    /** Room left for the next edit, so lyrics added afterwards fit without moving the audio. */
    private const val PAD_BYTES = 16384
    private const val MAX_FILL = 256L * 1024

    /** Frames a field has of its own; any other field is a TXXX frame. DATE is TDRC in 2.4, TYER in 2.3. */
    private val FRAME_OF = mapOf(
        "TITLE" to "TIT2", "ARTIST" to "TPE1", "ALBUM" to "TALB", "ALBUMARTIST" to "TPE2", "ALBUM ARTIST" to "TPE2",
        "GENRE" to "TCON", "TRACKNUMBER" to "TRCK", "DISCNUMBER" to "TPOS", "COMPOSER" to "TCOM", "ISRC" to "TSRC",
        "BPM" to "TBPM", "COPYRIGHT" to "TCOP", "LABEL" to "TPUB", "PUBLISHER" to "TPUB", "CONDUCTOR" to "TPE3",
        "LYRICIST" to "TEXT", "ENCODEDBY" to "TENC", "ORIGINALDATE" to "TDOR",
    )
    private val FIELD_OF = mapOf(
        "TIT2" to "TITLE", "TPE1" to "ARTIST", "TALB" to "ALBUM", "TPE2" to "ALBUMARTIST", "TCON" to "GENRE",
        "TRCK" to "TRACKNUMBER", "TPOS" to "DISCNUMBER", "TCOM" to "COMPOSER", "TSRC" to "ISRC", "TBPM" to "BPM",
        "TCOP" to "COPYRIGHT", "TPUB" to "LABEL", "TPE3" to "CONDUCTOR", "TEXT" to "LYRICIST", "TENC" to "ENCODEDBY",
        "TDRC" to "DATE", "TYER" to "DATE", "TDOR" to "ORIGINALDATE", "TORY" to "ORIGINALDATE",
    )

    /** The ID3v1 genres, for the "(17)" form some taggers still write. */
    private val GENRES = listOf(
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz", "Metal", "New Age", "Oldies",
        "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks",
        "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance", "Classical", "Instrumental",
        "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise", "AlternRock", "Bass", "Soul", "Punk", "Space", "Meditative",
        "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk",
        "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
        "Native American", "Cabaret", "New Wave", "Psychadelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal", "Acid Punk",
        "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
    )

    fun isMp3Name(path: String): Boolean = path.endsWith(".mp3", ignoreCase = true)

    /** An .mp3 that starts with an ID3v2.3/2.4 tag or straight with MPEG audio. */
    fun isMp3(file: File): Boolean = isMp3Name(file.name) && runCatching {
        FileInputStream(file).use { input ->
            val h = input.readN(4) ?: return false
            if (h[0] == 'I'.code.toByte() && h[1] == 'D'.code.toByte() && h[2] == '3'.code.toByte()) h[3].toInt() in 3..4
            else sync(h)
        }
    }.getOrDefault(false)

    private fun sync(h: ByteArray) = (h[0].toInt() and 0xFF) == 0xFF && (h[1].toInt() and 0xE0) == 0xE0

    /** The tag of [file] (an empty 2.3 one when it has none), or null when it isn't an MP3 this can edit. */
    fun read(file: File): Tag? = runCatching { FileInputStream(file).buffered(64 * 1024).use { parse(it, file.length()) } }.getOrNull()

    /** Where the audio starts in [file], or null when it can't be told. */
    fun audioStart(file: File): Long? = read(file)?.audioStart

    internal fun parse(input: InputStream, length: Long = Long.MAX_VALUE): Tag? {
        val head = input.readN(10) ?: return null
        if (!(head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte())) {
            return if (sync(head)) Tag(3, emptyList(), 0) else null
        }
        val major = head[3].toInt() and 0xFF
        if (major !in 3..4) return null
        val flags = head[5].toInt() and 0xFF
        val size = syncsafe(head, 6)
        if (size < 0 || size > MAX_TAG) return null
        val audioStart = 10L + size + (if (major == 4 && flags and 0x10 != 0) 10 else 0)
        if (audioStart > length) return null
        var body = input.readN(size) ?: return null
        if (major == 3 && flags and 0x80 != 0) body = deUnsync(body)
        var p = 0
        if (flags and 0x40 != 0) {
            p = if (major == 3) 4 + be(body, 0) else syncsafe(body, 0)
            if (p < 0 || p > body.size) return null
        }
        val frames = ArrayList<Frame>()
        while (p + 10 <= body.size) {
            val idBytes = body.copyOfRange(p, p + 4)
            if (idBytes[0].toInt() == 0) break // padding
            val id = String(idBytes, Charsets.ISO_8859_1)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) break
            val len = if (major == 4) syncsafe(body, p + 4) else be(body, p + 4)
            val fFlags = ((body[p + 8].toInt() and 0xFF) shl 8) or (body[p + 9].toInt() and 0xFF)
            if (len < 0 || p + 10 + len > body.size) break
            frames += Frame(id, fFlags, body.copyOfRange(p + 10, p + 10 + len))
            p += 10 + len
        }
        return Tag(major, frames, audioStart)
    }

    /** The frame's data as written, or null when it is compressed or encrypted (kept, not read). */
    private fun readable(tag: Tag, f: Frame): ByteArray? {
        if (tag.major == 3) return if (f.flags and 0x00C0 != 0) null else f.data
        if (f.flags and 0x000C != 0) return null
        var d = f.data
        if (f.flags and 0x0001 != 0) d = if (d.size >= 4) d.copyOfRange(4, d.size) else return null
        if (f.flags and 0x0002 != 0) d = deUnsync(d)
        return d
    }

    /** The tag as Vorbis-style fields, in frame order. */
    fun comments(tag: Tag): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (f in tag.frames) {
            val d = readable(tag, f) ?: continue
            if (d.isEmpty()) continue
            when {
                f.id == "TXXX" -> {
                    val (desc, at) = term(d, 1, d[0].toInt())
                    val value = texts(d[0].toInt(), d, at).joinToString("; ")
                    if (desc.isNotBlank()) out += desc to value
                }
                f.id == "COMM" || f.id == "USLT" -> {
                    if (d.size < 4) continue
                    val (desc, at) = term(d, 4, d[0].toInt())
                    val text = decode(d[0].toInt(), d, at, d.size).trimEnd('\u0000')
                    if (f.id == "USLT") out += "LYRICS" to text
                    else if (desc.isBlank()) out += "COMMENT" to text
                }
                f.id.startsWith("T") -> {
                    val key = FIELD_OF[f.id] ?: continue
                    for (v in texts(d[0].toInt(), d, 1)) out += key to (if (f.id == "TCON") genre(v) else v)
                }
            }
        }
        return out
    }

    private val GENRE_PAREN = Regex("""^\((\d+)\)(.*)$""")

    /** "(17)", "17" or "(17)Rock" as a name. */
    internal fun genre(v: String): String {
        val m = GENRE_PAREN.matchEntire(v.trim())
        if (m != null) return m.groupValues[2].ifBlank { GENRES.getOrNull(m.groupValues[1].toInt()) ?: v }
        return v.trim().toIntOrNull()?.let { GENRES.getOrNull(it) } ?: v
    }

    /** APIC picture type only, without copying the embedded image bytes. */
    private fun pictureType(tag: Tag, f: Frame): Int? = runCatching {
        val d = readable(tag, f) ?: return null
        var p = 1
        while (d[p].toInt() != 0) p++
        d[p + 1].toInt() and 0xFF
    }.getOrNull()

    /** APIC (type, width x height) without copying the embedded image bytes. */
    private fun pictureSize(tag: Tag, f: Frame): Pair<Int, Pair<Int, Int>>? = runCatching {
        val d = readable(tag, f) ?: return null
        val enc = d[0].toInt()
        var p = 1
        while (d[p].toInt() != 0) p++
        val type = d[p + 1].toInt() and 0xFF
        val (_, at) = term(d, p + 2, enc)
        val size = JmFlacTags.imageSize(d, at, minOf(d.size - at, 256 * 1024))
        type to (size ?: (0 to 0))
    }.getOrNull()

    /** The front cover (or first picture) of the tag. */
    fun pictures(tag: Tag): List<JmFlacTags.Picture> = tag.frames.filter { it.id == "APIC" }.mapNotNull { f ->
        val d = readable(tag, f) ?: return@mapNotNull null
        runCatching {
            val enc = d[0].toInt()
            var p = 1
            while (d[p].toInt() != 0) p++
            val mime = String(d, 1, p - 1, Charsets.ISO_8859_1).ifBlank { "image/jpeg" }
            val type = d[p + 1].toInt() and 0xFF
            val (desc, at) = term(d, p + 2, enc)
            val size = JmFlacTags.imageSize(d, at, minOf(d.size - at, 256 * 1024))
            val data = d.copyOfRange(at, d.size)
            JmFlacTags.Picture(type, if (mime.contains('/')) mime else "image/" + mime.lowercase(Locale.ROOT), desc,
                size?.first ?: 0, size?.second ?: 0, 24, 0, data)
        }.getOrNull()
    }

    /** What the health check and Song info need: fields, cover size and the sample rate. */
    fun info(file: File): JmFlacTags.Info? = runCatching {
        if (!isMp3Name(file.name)) return null
        val tag = read(file) ?: return null
        val pics = tag.frames.filter { it.id == "APIC" }.mapNotNull { pictureSize(tag, it) }
        val cover = pics.firstOrNull { it.first == 3 }?.second ?: pics.firstOrNull()?.second
        JmFlacTags.Info(comments(tag), cover, sampleRate(file, tag.audioStart), 0)
    }.getOrNull()

    /** The sample rate from the first MPEG frame header, or 0. */
    private fun sampleRate(file: File, at: Long): Int = runCatching {
        java.io.RandomAccessFile(file, "r").use { raf ->
            raf.seek(at)
            val h = ByteArray(4)
            raf.readFully(h)
            if (!sync(h)) return 0
            val version = (h[1].toInt() shr 3) and 0x03 // 3 = MPEG1, 2 = MPEG2, 0 = MPEG2.5
            val index = (h[2].toInt() shr 2) and 0x03
            val base = intArrayOf(44100, 48000, 32000).getOrNull(index) ?: return 0
            when (version) { 3 -> base; 2 -> base / 2; 0 -> base / 4; else -> 0 }
        }
    }.getOrDefault(0)

    /**
     * The tag with [edit] applied, as bytes: unchanged frames as they were,
     * padded to [fitTo] when that leaves a reasonable amount of padding (so
     * only the tag area is rewritten), else with [PAD_BYTES] of padding.
     */
    fun build(tag: Tag, edit: JmFlacTags.Edit, fitTo: Long = 0): ByteArray {
        val major = tag.major
        val frames = tag.frames.toMutableList()
        val set = edit.set.mapKeys { it.key.uppercase(Locale.ROOT) }.mapValues { it.value?.takeIf(String::isNotEmpty) } // empty removes, as for FLAC
        fun drop(pred: (Frame) -> Boolean) = frames.removeAll(pred)
        fun txxxDesc(f: Frame): String? = readable(tag, f)?.takeIf { it.isNotEmpty() }?.let { term(it, 1, it[0].toInt()).first }
        fun commDesc(f: Frame): String? = readable(tag, f)?.takeIf { it.size >= 4 }?.let { term(it, 4, it[0].toInt()).first }
        fun current(id: String): String? = frames.firstOrNull { it.id == id }?.let { readable(tag, it) }
            ?.takeIf { it.isNotEmpty() }?.let { texts(it[0].toInt(), it, 1).firstOrNull() }

        for ((key, value) in set) {
            when (key) {
                "TRACKTOTAL", "TOTALTRACKS", "DISCTOTAL", "TOTALDISCS" -> Unit // merged below
                "UNSYNCEDLYRICS" -> if ("LYRICS" !in set) { drop { it.id == "USLT" }; value?.let { frames += lang("USLT", it, major) } }
                "LYRICS" -> { drop { it.id == "USLT" }; value?.let { frames += lang("USLT", it, major) } }
                "COMMENT" -> { drop { it.id == "COMM" && commDesc(it).isNullOrEmpty() }; value?.let { frames += lang("COMM", it, major) } }
                "DATE", "YEAR" -> {
                    drop { it.id == "TDRC" || it.id == "TYER" || it.id == "TDAT" || it.id == "TIME" }
                    value?.takeIf { it.isNotBlank() }?.let { frames += text(if (major == 4) "TDRC" else "TYER", if (major == 4) it else it.take(4), major) }
                }
                else -> {
                    val id = FRAME_OF[key]
                    if (id != null) {
                        // A plain track or disc number keeps the total the frame had ("3" over "2/12" gives "3/12").
                        val total = if (id == "TRCK" || id == "TPOS") current(id)?.substringAfter('/', "")?.trim()?.takeIf { it.isNotEmpty() } else null
                        val v = if (total != null && value != null && '/' !in value) "$value/$total" else value
                        drop { it.id == id || (key == "ORIGINALDATE" && it.id == "TORY") }
                        // Several values: one frame with them all (v2.4 lists them), or "; " between them (v2.3 has no list).
                        v?.let { frames += text(if (id == "TDOR" && major == 3) "TORY" else id, if (major == 4) it else it.replace(JmFlacTags.MULTI, "; "), major) }
                    } else {
                        drop { it.id == "TXXX" && txxxDesc(it)?.equals(key, ignoreCase = true) == true }
                        value?.let { frames += txxx(edit.set.keys.first { k -> k.uppercase(Locale.ROOT) == key }, it.replace(JmFlacTags.MULTI, "; "), major) }
                    }
                }
            }
        }
        // Totals go after the slash of TRCK and TPOS.
        for ((id, totals, numberKey) in listOf(Triple("TRCK", listOf("TRACKTOTAL", "TOTALTRACKS"), "TRACKNUMBER"), Triple("TPOS", listOf("DISCTOTAL", "TOTALDISCS"), "DISCNUMBER"))) {
            val totalKey = totals.firstOrNull { it in set } ?: continue
            val number = (if (numberKey in set) set[numberKey] else current(id))?.substringBefore('/')?.trim()
            drop { it.id == id }
            if (!number.isNullOrBlank()) frames += text(id, set[totalKey]?.takeIf { it.isNotBlank() }?.let { "$number/$it" } ?: number, major)
        }
        if (edit.removeCover || edit.cover != null) {
            drop { f -> f.id == "APIC" && (pictureType(tag, f) ?: 3) == 3 }
        }
        edit.cover?.let { frames += apic(it) }

        val body = ByteArrayOutputStream()
        for (f in frames) {
            body.write(f.id.toByteArray(Charsets.ISO_8859_1))
            val n = f.data.size
            if (major == 4) body.write(syncsafeBytes(n)) else body.write(byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()))
            body.write(f.flags ushr 8 and 0xFF); body.write(f.flags and 0xFF)
            body.write(f.data)
        }
        val used = 10L + body.size()
        val fill = fitTo - used
        val pad = if (fill in 0..MAX_FILL) fill.toInt() else PAD_BYTES
        val size = body.size() + pad
        if (size > MAX_TAG) throw JmFlacTags.Failure("tag too big")
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), major.toByte(), 0, 0))
        out.write(syncsafeBytes(size))
        body.writeTo(out)
        out.write(ByteArray(pad))
        return out.toByteArray()
    }

    // --- Frames -------------------------------------------------------------

    /** Latin-1 when the text fits it; else UTF-8 (2.4) or UTF-16 with a byte order mark (2.3). */
    private fun encodingFor(s: String, major: Int): Int = when {
        s.all { it.code < 0x100 } -> 0
        major == 4 -> 3
        else -> 1
    }

    private fun encode(enc: Int, s: String): ByteArray = when (enc) {
        0 -> s.toByteArray(Charsets.ISO_8859_1)
        1 -> s.toByteArray(Charsets.UTF_16) // with a byte order mark
        2 -> s.toByteArray(Charsets.UTF_16BE)
        else -> s.toByteArray(Charsets.UTF_8)
    }

    private fun terminator(enc: Int) = if (enc == 1 || enc == 2) byteArrayOf(0, 0) else byteArrayOf(0)

    internal fun text(id: String, value: String, major: Int): Frame {
        val enc = encodingFor(value, major)
        return Frame(id, 0, byteArrayOf(enc.toByte()) + encode(enc, value))
    }

    private fun txxx(desc: String, value: String, major: Int): Frame {
        val enc = encodingFor(desc + value, major)
        return Frame("TXXX", 0, byteArrayOf(enc.toByte()) + encode(enc, desc) + terminator(enc) + encode(enc, value))
    }

    /** COMM or USLT, in English with no description. */
    private fun lang(id: String, value: String, major: Int): Frame {
        val enc = encodingFor(value, major)
        return Frame(id, 0, byteArrayOf(enc.toByte()) + "eng".toByteArray(Charsets.ISO_8859_1) + terminator(enc) + encode(enc, value))
    }

    private fun apic(p: JmFlacTags.Picture): Frame {
        val out = ByteArrayOutputStream()
        out.write(0)
        out.write(p.mime.toByteArray(Charsets.ISO_8859_1)); out.write(0)
        out.write(p.type)
        out.write(p.description.filter { it.code < 0x100 }.toByteArray(Charsets.ISO_8859_1)); out.write(0)
        out.write(p.data)
        return Frame("APIC", 0, out.toByteArray())
    }

    /** A string ending at its terminator from [from], and where what follows starts. */
    private fun term(d: ByteArray, from: Int, enc: Int): Pair<String, Int> {
        val wide = enc == 1 || enc == 2
        var p = from
        while (p < d.size) {
            if (!wide && d[p].toInt() == 0) return decode(enc, d, from, p) to p + 1
            if (wide && p + 1 < d.size && d[p].toInt() == 0 && d[p + 1].toInt() == 0) return decode(enc, d, from, p) to p + 2
            p += if (wide) 2 else 1
        }
        return decode(enc, d, from, d.size) to d.size
    }

    /** A text frame's values (2.4 separates several with a null). */
    private fun texts(enc: Int, d: ByteArray, from: Int): List<String> =
        decode(enc, d, from, d.size).split('\u0000').map { it.removePrefix("﻿").trim() }.filter { it.isNotEmpty() }

    private fun decode(enc: Int, d: ByteArray, from: Int, to: Int): String {
        if (to <= from) return ""
        val cs = when (enc) { 0 -> Charsets.ISO_8859_1; 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; else -> Charsets.UTF_8 }
        // UTF-16 values after the first each carry their own byte order mark.
        return String(d, from, to - from, cs).replace("﻿", "").replace("￾", "")
    }

    // --- Bytes --------------------------------------------------------------

    private fun syncsafe(d: ByteArray, at: Int): Int =
        ((d[at].toInt() and 0x7F) shl 21) or ((d[at + 1].toInt() and 0x7F) shl 14) or ((d[at + 2].toInt() and 0x7F) shl 7) or (d[at + 3].toInt() and 0x7F)

    private fun syncsafeBytes(n: Int) = byteArrayOf((n shr 21 and 0x7F).toByte(), (n shr 14 and 0x7F).toByte(), (n shr 7 and 0x7F).toByte(), (n and 0x7F).toByte())

    private fun be(d: ByteArray, at: Int): Int =
        ((d[at].toInt() and 0xFF) shl 24) or ((d[at + 1].toInt() and 0xFF) shl 16) or ((d[at + 2].toInt() and 0xFF) shl 8) or (d[at + 3].toInt() and 0xFF)

    /** Undoes unsynchronisation: every FF 00 back to FF. */
    private fun deUnsync(d: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(d.size)
        var i = 0
        while (i < d.size) {
            out.write(d[i].toInt())
            if ((d[i].toInt() and 0xFF) == 0xFF && i + 1 < d.size && d[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    private fun InputStream.readN(n: Int): ByteArray? {
        val b = ByteArray(n)
        var got = 0
        while (got < n) {
            val r = read(b, got, n - got)
            if (r < 0) return null
            got += r
        }
        return b
    }
}
