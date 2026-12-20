package com.music.bitchord.jmplayer

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Reads and edits a FLAC file's tags (Vorbis comments) and cover, keeping
 * everything else in the file as it was. Used by Embed lyrics, the lyrics
 * editor and the tag editor.
 *
 * A FLAC is `fLaC`, a chain of metadata blocks, then the audio frames, and
 * nothing in it points at an absolute offset, so a new block chain can be
 * written in front of the untouched frames. Unlike BitChord's download tagger
 * (which writes a fresh comment block with four fields), every existing tag,
 * picture and other block is kept; only the fields asked for change.
 *
 * Writes follow SCOPE's safe write flow: the new file is written to a
 * temporary file beside the song, read back and checked (the tags are what was
 * asked for and the audio is byte-for-byte the same), then swapped in: written
 * into the song's own file with a backup beside it, checked again, and the
 * backup and temporary file deleted. When the new tags fit in the old tag area
 * (FLAC keeps padding for this), only that area is rewritten. A failure puts
 * the original back from the backup and removes the leftovers.
 */
object JmFlacTags {
    private val MAGIC = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte())
    private const val STREAMINFO = 0
    private const val PADDING = 1
    private const val VORBIS_COMMENT = 4
    private const val PICTURE = 6
    /** Room left for the next edit, so small changes don't move the audio. */
    // Room left for later edits, so lyrics added afterwards fit without moving the audio.
    private const val PAD_BYTES = 16384
    /** Padding kept to avoid rewriting the whole file; more than this and the file is rewritten smaller. */
    private const val MAX_FILL = 256L * 1024
    /** No real metadata chain comes near this; a bigger claim is a broken file. */
    private const val MAX_METADATA = 64 * 1024 * 1024

    class Failure(message: String) : IOException(message)

    class Block(val type: Int, val data: ByteArray)

    /** A picture block's parts; [type] 3 is the front cover. */
    class Picture(val type: Int, val mime: String, val description: String, val width: Int, val height: Int, val depth: Int, val colors: Int, val data: ByteArray)

    class Meta(
        val blocks: List<Block>,
        val vendor: String,
        /** In file order; keys as written (compare ignoring case). */
        val comments: List<Pair<String, String>>,
        /** Where the audio frames start. */
        val audioStart: Long,
    ) {
        fun get(key: String): String? = comments.firstOrNull { it.first.equals(key, ignoreCase = true) }?.second
        fun all(key: String): List<String> = comments.filter { it.first.equals(key, ignoreCase = true) }.map { it.second }
        val pictures: List<Picture> get() = blocks.filter { it.type == PICTURE }.mapNotNull { parsePicture(it.data) }
        val cover: Picture? get() = pictures.firstOrNull { it.type == 3 } ?: pictures.firstOrNull()
        /** STREAMINFO's sample rate, bit depth and channel count. */
        val streamInfo: Triple<Int, Int, Int>? get() = blocks.firstOrNull { it.type == STREAMINFO }?.data?.takeIf { it.size >= 18 }?.let { d ->
            val rate = ((d[10].toInt() and 0xFF) shl 12) or ((d[11].toInt() and 0xFF) shl 4) or ((d[12].toInt() and 0xF0) shr 4)
            val channels = ((d[12].toInt() and 0x0E) shr 1) + 1
            val bits = (((d[12].toInt() and 0x01) shl 4) or ((d[13].toInt() and 0xF0) shr 4)) + 1
            Triple(rate, bits, channels)
        }
    }

    /** What to change: a key set to a value, or to null to remove it. A cover of null keeps the old one. */
    class Edit(val set: Map<String, String?> = emptyMap(), val cover: Picture? = null, val removeCover: Boolean = false)

    /**
     * Joins several values of one tag in an [Edit] (several genres): each is
     * written as its own entry (FLAC: one comment each; ID3v2.4: one frame
     * holding them all; ID3v2.3, which has no such list: "; " between them).
     */
    const val MULTI = "\u0000"

    fun multi(values: List<String>): String? =
        values.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.takeIf { it.isNotEmpty() }?.joinToString(MULTI)

    /** Whether JM Player can write [file]'s tags: a FLAC, or an MP3 (see [JmId3Tags]). */
    fun canWrite(file: File): Boolean = isFlac(file) || JmId3Tags.isMp3(file)

    /** Whether a song at [path] is of a kind whose tags JM Player reads and writes. */
    fun taggable(path: String): Boolean = path.endsWith(".flac", ignoreCase = true) || JmId3Tags.isMp3Name(path)

    fun isFlac(file: File): Boolean = runCatching {
        FileInputStream(file).use { val b = ByteArray(4); it.read(b) == 4 && b.contentEquals(MAGIC) }
    }.getOrDefault(false)

    /** The file's tags, or null when it isn't a FLAC this can read. */
    /** What the library health check needs from a FLAC, read without loading cover images. */
    class Info(
        val comments: List<Pair<String, String>>,
        /** Width and height of the front cover (or first picture), or null when there is none. */
        val cover: Pair<Int, Int>?,
        val rate: Int,
        val bits: Int,
    ) {
        fun get(key: String): String? = comments.firstOrNull { it.first.equals(key, ignoreCase = true) }?.second?.takeIf { it.isNotBlank() }

        /** Every value of [key] (several genres), in file order. */
        fun all(key: String): List<String> = comments.filter { it.first.equals(key, ignoreCase = true) }.map { it.second.trim() }.filter { it.isNotEmpty() }

        /** The lyrics the file holds: LYRICS, else UNSYNCEDLYRICS, else JM's word-timed field. */
        fun lyrics(): String? = get("LYRICS") ?: get("UNSYNCEDLYRICS") ?: get(com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD)

        /** The same, with word timing first when the file has it. */
        fun richestLyrics(): String? = get(com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD) ?: get("LYRICS") ?: get("UNSYNCEDLYRICS")
    }

    /**
     * The fields lyrics are written to. LYRICS is what most players read;
     * UNSYNCEDLYRICS gets the same text because some tag editors (Mp3tag among
     * them) only look there; word timings go to JM Player's own field.
     */
    fun lyricsFields(lrc: String?, words: String?): Map<String, String?> = mapOf(
        "LYRICS" to lrc,
        "UNSYNCEDLYRICS" to lrc,
        // Another app's copy goes, so an older word-by-word one can't outrank what is embedded now.
        "SYNCEDLYRICS" to null,
        com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD to words,
    )

    /** The file's tags for the health check: a FLAC's, else an MP3's ID3 tag as the same fields. */
    fun info(file: File): Info? = flacInfo(file) ?: JmId3Tags.info(file)

    private fun flacInfo(file: File): Info? = runCatching {
        FileInputStream(file).buffered(64 * 1024).use { input ->
            val magic = input.readN(4) ?: return null
            if (!magic.contentEquals(MAGIC)) return null
            var comments: List<Pair<String, String>> = emptyList()
            var front: Pair<Int, Int>? = null
            var other: Pair<Int, Int>? = null
            var rate = 0
            var bits = 0
            var read = 0L
            while (true) {
                val header = input.readN(4) ?: return null
                val last = header[0].toInt() and 0x80 != 0
                val type = header[0].toInt() and 0x7F
                val length = ((header[1].toInt() and 0xFF) shl 16) or ((header[2].toInt() and 0xFF) shl 8) or (header[3].toInt() and 0xFF)
                read += 4 + length
                if (read > MAX_METADATA) return null
                when (type) {
                    STREAMINFO -> {
                        val d = input.readN(length) ?: return null
                        if (d.size >= 18) {
                            rate = ((d[10].toInt() and 0xFF) shl 12) or ((d[11].toInt() and 0xFF) shl 4) or ((d[12].toInt() and 0xF0) shr 4)
                            bits = (((d[12].toInt() and 0x01) shl 4) or ((d[13].toInt() and 0xF0) shr 4)) + 1
                        }
                    }
                    VORBIS_COMMENT -> comments = (input.readN(length) ?: return null).let(::parseComments)?.second.orEmpty()
                    PICTURE -> {
                        // Type, mime and description, then the size: the image itself is skipped.
                        val fixed = input.readN(8) ?: return null
                        val picType = be(fixed, 0)
                        val mimeLen = be(fixed, 4)
                        input.skipFully(mimeLen.toLong())
                        val descLen = be(input.readN(4) ?: return null, 0)
                        input.skipFully(descLen.toLong())
                        val dims = input.readN(16) ?: return null
                        var size = be(dims, 0) to be(dims, 4)
                        var rest = length - 8L - mimeLen - 4L - descLen - 16L
                        // Some taggers write 0 × 0 here: then the size comes from the image's own header.
                        if ((size.first <= 0 || size.second <= 0) && rest > 4) {
                            val dataLen = be(input.readN(4) ?: return null, 0)
                            rest -= 4
                            val head = input.readN(minOf(dataLen.toLong(), rest, IMAGE_HEAD.toLong()).toInt()) ?: return null
                            rest -= head.size
                            imageSize(head)?.let { size = it }
                        }
                        if (picType == 3 && front == null) front = size else if (other == null) other = size
                        input.skipFully(rest)
                    }
                    else -> input.skipFully(length.toLong())
                }
                if (last) break
            }
            Info(comments, front ?: other, rate, bits)
        }
    }.getOrNull()

    private const val IMAGE_HEAD = 256 * 1024

    /** Width and height from the start of a PNG or JPEG file, or null. */
    internal fun imageSize(d: ByteArray, offset: Int = 0, length: Int = d.size - offset): Pair<Int, Int>? {
        val end = (offset + length).coerceAtMost(d.size)
        val size = end - offset
        fun u8(i: Int) = d[offset + i].toInt() and 0xFF
        fun u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
        if (size >= 24 && u8(0) == 0x89 && d[offset + 1] == 'P'.code.toByte() && d[offset + 2] == 'N'.code.toByte() && d[offset + 3] == 'G'.code.toByte()) {
            return (be(d, offset + 16) to be(d, offset + 20)).takeIf { it.first > 0 && it.second > 0 }
        }
        if (size < 4 || u8(0) != 0xFF || u8(1) != 0xD8) return null
        var i = 2
        while (i + 9 < size) {
            if (u8(i) != 0xFF) { i++; continue }
            val marker = u8(i + 1)
            when {
                marker == 0xFF -> { i++; continue }
                marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7 -> { i += 2; continue }
                marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC ->
                    return (u16(i + 7) to u16(i + 5)).takeIf { it.first > 0 && it.second > 0 }
                marker == 0xD9 || marker == 0xDA -> return null
            }
            i += 2 + u16(i + 2)
        }
        return null
    }

    private fun be(d: ByteArray, at: Int): Int =
        ((d[at].toInt() and 0xFF) shl 24) or ((d[at + 1].toInt() and 0xFF) shl 16) or ((d[at + 2].toInt() and 0xFF) shl 8) or (d[at + 3].toInt() and 0xFF)

    /** Whether [edit] fits in [file]'s tag area, so the audio isn't moved. */
    fun fitsInPlace(file: File, edit: Edit): Boolean = if (!isFlac(file) && JmId3Tags.isMp3(file)) runCatching {
        val tag = JmId3Tags.read(file) ?: return false
        tag.audioStart > 0 && JmId3Tags.build(tag, edit, fitTo = tag.audioStart).size.toLong() == tag.audioStart
    }.getOrDefault(false) else runCatching {
        read(file)?.let { metadata(it, edit, it.audioStart).size.toLong() == it.audioStart } ?: false
    }.getOrDefault(false)

    fun read(file: File): Meta? = runCatching { FileInputStream(file).buffered(64 * 1024).use { parse(it) } }.getOrNull() ?: readMp3(file)

    /** An MP3's tag in the FLAC shape: its pictures as picture blocks, its frames as fields. */
    private fun readMp3(file: File): Meta? = runCatching {
        if (isFlac(file)) return null
        val tag = JmId3Tags.read(file) ?: return null
        Meta(JmId3Tags.pictures(tag).map { Block(PICTURE, pictureBlock(it)) }, "", JmId3Tags.comments(tag), tag.audioStart)
    }.getOrNull()

    internal fun parse(input: InputStream): Meta? {
        val magic = input.readN(4) ?: return null
        if (!magic.contentEquals(MAGIC)) return null
        val blocks = ArrayList<Block>()
        var offset = 4L
        while (true) {
            val header = input.readN(4) ?: return null
            val last = header[0].toInt() and 0x80 != 0
            val type = header[0].toInt() and 0x7F
            val length = ((header[1].toInt() and 0xFF) shl 16) or ((header[2].toInt() and 0xFF) shl 8) or (header[3].toInt() and 0xFF)
            offset += 4 + length
            if (offset > MAX_METADATA) return null
            val data = input.readN(length) ?: return null
            blocks += Block(type, data)
            if (last) break
        }
        if (blocks.firstOrNull()?.type != STREAMINFO) return null
        val vc = blocks.firstOrNull { it.type == VORBIS_COMMENT }?.data
        val (vendor, comments) = vc?.let(::parseComments) ?: ("JM Player" to emptyList())
        return Meta(blocks, vendor, comments, offset)
    }

    internal fun parseComments(d: ByteArray): Pair<String, List<Pair<String, String>>>? = runCatching {
        var p = 0
        fun le(): Int { val v = (d[p].toInt() and 0xFF) or ((d[p + 1].toInt() and 0xFF) shl 8) or ((d[p + 2].toInt() and 0xFF) shl 16) or ((d[p + 3].toInt() and 0xFF) shl 24); p += 4; return v }
        val vlen = le()
        val vendor = String(d, p, vlen, Charsets.UTF_8); p += vlen
        val n = le()
        val out = ArrayList<Pair<String, String>>(n.coerceIn(0, 10_000))
        repeat(n) {
            val len = le()
            val s = String(d, p, len, Charsets.UTF_8); p += len
            val eq = s.indexOf('=')
            if (eq > 0) out += s.substring(0, eq) to s.substring(eq + 1)
        }
        vendor to out
    }.getOrNull()

    /** [comments] with [set] applied: a key's old values go, its new one takes the first one's place. */
    internal fun applied(comments: List<Pair<String, String>>, set: Map<String, String?>): List<Pair<String, String>> {
        val keys = set.keys.associateBy { it.uppercase() }
        val out = ArrayList<Pair<String, String>>()
        val placed = HashSet<String>()
        for ((k, v) in comments) {
            val up = k.uppercase()
            val key = keys[up]
            if (key == null) { out += k to v; continue }
            if (up in placed) continue
            placed += up
            set[key]?.takeIf { it.isNotEmpty() }?.split(MULTI)?.filter { it.isNotEmpty() }?.forEach { out += k to it }
        }
        for ((k, v) in set) if (k.uppercase() !in placed && !v.isNullOrEmpty()) v.split(MULTI).filter { it.isNotEmpty() }.forEach { out += k.uppercase() to it }
        return out
    }

    internal fun commentBlock(vendor: String, comments: List<Pair<String, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        fun le(v: Int) { out.write(v and 0xFF); out.write(v shr 8 and 0xFF); out.write(v shr 16 and 0xFF); out.write(v shr 24 and 0xFF) }
        val vb = vendor.toByteArray(Charsets.UTF_8)
        le(vb.size); out.write(vb)
        le(comments.size)
        for ((k, v) in comments) { val b = "$k=$v".toByteArray(Charsets.UTF_8); le(b.size); out.write(b) }
        return out.toByteArray()
    }

    internal fun pictureBlock(p: Picture): ByteArray {
        val out = ByteArrayOutputStream()
        fun be(v: Int) { out.write(v shr 24 and 0xFF); out.write(v shr 16 and 0xFF); out.write(v shr 8 and 0xFF); out.write(v and 0xFF) }
        val mime = p.mime.toByteArray(Charsets.US_ASCII)
        val desc = p.description.toByteArray(Charsets.UTF_8)
        be(p.type); be(mime.size); out.write(mime); be(desc.size); out.write(desc)
        be(p.width); be(p.height); be(p.depth); be(p.colors); be(p.data.size); out.write(p.data)
        return out.toByteArray()
    }

    internal fun parsePicture(d: ByteArray): Picture? = runCatching {
        var p = 0
        fun be(): Int { val v = ((d[p].toInt() and 0xFF) shl 24) or ((d[p + 1].toInt() and 0xFF) shl 16) or ((d[p + 2].toInt() and 0xFF) shl 8) or (d[p + 3].toInt() and 0xFF); p += 4; return v }
        val type = be()
        val ml = be(); val mime = String(d, p, ml, Charsets.US_ASCII); p += ml
        val dl = be(); val desc = String(d, p, dl, Charsets.UTF_8); p += dl
        val w = be(); val h = be(); val depth = be(); val colors = be()
        val len = be()
        Picture(type, mime, desc, w, h, depth, colors, d.copyOfRange(p, p + len))
    }.getOrNull()

    /** The new metadata chain for [meta] with [edit] applied. */
    /**
     * The new block chain. When it fits in [fitTo] bytes (the old one's size),
     * its padding fills the rest, so only the tag area of the file changes.
     */
    internal fun metadata(meta: Meta, edit: Edit, fitTo: Long = 0): ByteArray {
        val comments = applied(meta.comments, edit.set)
        val kept = meta.blocks.filter { b ->
            b.type != VORBIS_COMMENT && b.type != PADDING &&
                !(b.type == PICTURE && (edit.removeCover || edit.cover != null) && (parsePicture(b.data)?.type ?: 3) == 3)
        }
        val chain = ArrayList<Block>()
        chain += kept.first()
        chain += Block(VORBIS_COMMENT, commentBlock(meta.vendor, comments))
        chain += kept.drop(1)
        edit.cover?.let { chain += Block(PICTURE, pictureBlock(it)) }
        val used = 4L + chain.sumOf { 4L + it.data.size } + 4L
        val fill = fitTo - used
        chain += Block(PADDING, ByteArray(if (fill in 0..MAX_FILL) fill.toInt() else PAD_BYTES))
        val out = ByteArrayOutputStream()
        out.write(MAGIC)
        chain.forEachIndexed { i, b ->
            if (b.data.size >= 1 shl 24) throw Failure("block too big")
            out.write((if (i == chain.lastIndex) 0x80 else 0) or b.type)
            out.write(b.data.size shr 16 and 0xFF); out.write(b.data.size shr 8 and 0xFF); out.write(b.data.size and 0xFF)
            out.write(b.data)
        }
        return out.toByteArray()
    }

    /**
     * Applies [edit] to [file] with the safe write flow. Throws [Failure] (and
     * leaves the file as it was) when the file can't be read, written or checked.
     */
    fun write(file: File, edit: Edit) {
        if (!file.isFile) throw Failure("missing")
        if (!isFlac(file) && JmId3Tags.isMp3(file)) return writeMp3(file, edit)
        val meta = read(file) ?: throw Failure("not a FLAC file")
        val head = metadata(meta, edit, fitTo = meta.audioStart)
        val expected = applied(meta.comments, edit.set)
        val audioLength = file.length() - meta.audioStart
        swap(file, head, meta.audioStart,
            isNew = { f, digest -> matches(f, expected, audioLength, digest) },
            isOld = { f, digest -> matches(f, meta.comments, audioLength, digest) },
            isHeadNew = { h -> parse(java.io.ByteArrayInputStream(h))?.comments == expected })
    }

    /**
     * The same safe write for an MP3: the new ID3 tag in front of the untouched
     * audio, checked byte for byte (tag as built, audio as it was).
     */
    private fun writeMp3(file: File, edit: Edit) {
        val tag = JmId3Tags.read(file) ?: throw Failure("not an MP3 file")
        val head = JmId3Tags.build(tag, edit, fitTo = tag.audioStart)
        val oldHead = head(file, tag.audioStart)
        val audioLength = file.length() - tag.audioStart
        fun same(f: File, h: ByteArray, digest: ByteArray) =
            f.length() - h.size == audioLength && head(f, h.size.toLong()).contentEquals(h) && audioDigest(f, h.size.toLong()).contentEquals(digest)
        swap(file, head, tag.audioStart,
            isNew = { f, digest -> same(f, head, digest) && JmId3Tags.read(f) != null },
            isOld = { f, digest -> same(f, oldHead, digest) },
            isHeadNew = { h -> h.contentEquals(head) && JmId3Tags.parse(java.io.ByteArrayInputStream(h), h.size.toLong()) != null })
    }

    /**
     * Puts [head] in place of the first [audioStart] bytes of [file]: written
     * to a temporary copy and checked with [isNew] (or [isHeadNew] when only
     * the tag header changes), then swapped in with a backup, checked again,
     * and put back (checked with [isOld]) on failure.
     */
    private fun swap(
        file: File,
        head: ByteArray,
        audioStart: Long,
        isNew: (File, ByteArray) -> Boolean,
        isOld: (File, ByteArray) -> Boolean,
        isHeadNew: (ByteArray) -> Boolean,
    ) {
        val dir = file.parentFile ?: throw Failure("no folder")
        val temp = File(dir, ".jm-" + file.name + ".tmp")
        val backup = File(dir, ".jm-" + file.name + ".bak")
        // A backup still here means an earlier write could not put the original back: leave both alone.
        if (backup.exists()) throw Failure("an earlier backup is still beside the song")
        val headOnly = head.size.toLong() == audioStart
        var keepBackup = false
        try {
            temp.delete()
            val digest: ByteArray
            if (headOnly) {
                // Only the tag area changes: stage and verify just the header bytes instead of copying the whole audio payload.
                FileOutputStream(temp).use { out ->
                    out.write(head)
                    out.flush()
                    out.fd.sync()
                }
                if (!head(temp, head.size.toLong()).contentEquals(head) || !isHeadNew(head)) throw Failure("verify failed")
                digest = audioDigest(file, audioStart)
                // Save the old header bytes aside first.
                FileOutputStream(backup).use { out -> out.write(head(file, audioStart)); out.flush(); out.fd.sync() }
            } else {
                // Audio shifts: hash the original audio stream inline while building the temp copy.
                val md = MessageDigest.getInstance("SHA-256")
                FileOutputStream(temp).use { out ->
                    out.write(head)
                    FileInputStream(file).use { input ->
                        input.skipFully(audioStart)
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            md.update(buf, 0, n)
                            out.write(buf, 0, n)
                        }
                    }
                    out.flush()
                    out.fd.sync()
                }
                digest = md.digest()
                if (!isNew(temp, digest)) throw Failure("verify failed")
                copy(file, backup)
            }
            // Swap. The checked copy goes into the song's own file rather than
            // being renamed over it, so MediaStore keeps the song's entry and
            // every queue, playlist and the player keep pointing at it.
            keepBackup = true
            runCatching {
                if (headOnly) {
                    RandomAccessFile(file, "rw").use { raf -> raf.seek(0); raf.write(head); raf.fd.sync() }
                } else {
                    copy(temp, file)
                }
            }
            if (!isNew(file, digest)) {
                // Put the original back from the backup.
                if (headOnly) {
                    RandomAccessFile(file, "rw").use { raf -> raf.seek(0); raf.write(backup.readBytes()); raf.fd.sync() }
                } else {
                    copy(backup, file)
                }
                if (isOld(file, digest)) keepBackup = false
                throw Failure("swap failed")
            }
            keepBackup = false
        } finally {
            temp.delete()
            if (!keepBackup) backup.delete()
        }
    }

    /**
     * Clears what a write cut short (the app killed mid-write) left in [dir]:
     * `.jm-<song>.tmp` copies go (the song or its backup is always whole
     * without them). A `.jm-<song>.bak` goes once the song reads as a whole
     * FLAC with all its audio; if the song doesn't, the backup is put back
     * first. Files touched in the last [minAgeMs] are left alone, as a write
     * may still be running. Returns how many leftovers were removed.
     */
    fun sweepLeftovers(dir: File, files: Array<File>? = dir.listFiles(), now: Long = System.currentTimeMillis(), minAgeMs: Long = 10 * 60_000L): Int {
        var removed = 0
        for (f in files.orEmpty()) {
            val name = f.name
            if (!name.startsWith(".jm-") || !f.isFile || now - f.lastModified() < minAgeMs) continue
            when {
                name.endsWith(".tmp") -> if (f.delete()) removed++
                name.endsWith(".bak") -> {
                    val song = File(dir, name.removePrefix(".jm-").removeSuffix(".bak"))
                    if (runCatching { settleBackup(song, f) }.getOrDefault(false) && f.delete()) removed++
                }
            }
        }
        return removed
    }

    /** Whether [song] is whole (after putting [backup] back if it wasn't), so the backup can go. */
    private fun settleBackup(song: File, backup: File): Boolean {
        // A backup that doesn't read was itself cut short, before the song was touched.
        val bak = read(backup) ?: return song.isFile && read(song) != null
        val headOnly = backup.length() == bak.audioStart
        fun whole(): Boolean {
            val now = read(song) ?: return false
            return if (headOnly) now.audioStart == bak.audioStart else song.length() - now.audioStart == backup.length() - bak.audioStart
        }
        if (song.isFile && whole()) return true
        if (!song.isFile && !headOnly) return false
        if (headOnly) {
            RandomAccessFile(song, "rw").use { raf -> raf.seek(0); raf.write(backup.readBytes()); raf.fd.sync() }
        } else {
            copy(backup, song)
        }
        return whole()
    }

    private fun matches(f: File, comments: List<Pair<String, String>>, audioLength: Long, digest: ByteArray): Boolean {
        val check = read(f) ?: return false
        return check.comments == comments &&
            f.length() - check.audioStart == audioLength &&
            audioDigest(f, check.audioStart).contentEquals(digest)
    }

    private fun head(f: File, length: Long): ByteArray = FileInputStream(f).use { it.readN(length.toInt()) ?: throw Failure("short file") }

    private fun copy(from: File, to: File) {
        FileInputStream(from).use { input ->
            FileOutputStream(to).use { out ->
                input.copyTo(out, 256 * 1024)
                out.flush()
                out.fd.sync()
            }
        }
    }

    private fun audioDigest(file: File, from: Long): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(from)
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = raf.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest()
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

    private fun InputStream.skipFully(n: Long) {
        var left = n
        while (left > 0) {
            val s = skip(left)
            if (s <= 0) { if (read() < 0) throw Failure("short file"); left-- } else left -= s
        }
    }
}
