package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * ReplayGain for local FLACs and MP3s (SCOPE.md, Audio quality): reads the track and
 * album gain tags and hands BitChord's loudness stage the gain, so songs play
 * at an even volume without the files being changed. Album mode keeps the
 * steps between an album's songs as mastered.
 *
 * The gain is applied by BitChord's own per-player loudness stage and limiter
 * (PlaybackService.loudnessGainMb has the hook), so crossfade and Automix see
 * it exactly as they see BitChord's own normalisation. Bit-perfect output
 * bypasses it, as it bypasses all processing.
 */
object JmReplayGain {
    private const val TAG = "JmReplayGain"
    private const val PREFS = "jm_replaygain"
    private const val KEY_MODE = "mode"

    /** Applied gain limits, in dB, beyond what any sane tag asks for. */
    private const val MIN_DB = -24.0
    private const val MAX_DB = 12.0

    enum class Mode { OFF, TRACK, ALBUM }

    data class Tags(
        val trackGainDb: Double? = null,
        val trackPeak: Double? = null,
        val albumGainDb: Double? = null,
        val albumPeak: Double? = null,
    ) {
        val isEmpty: Boolean get() = trackGainDb == null && albumGainDb == null
    }

    private val _mode = MutableStateFlow(Mode.TRACK)
    val mode: StateFlow<Mode> = _mode.asStateFlow()

    /** Tags as read, and the [generation] they were read in. */
    private class Entry(val tags: Tags, val generation: Int)

    private val cache = ConcurrentHashMap<String, Entry>()

    /** Goes up when ReplayGain tags are written; older entries are used until they are read again. */
    private val generation = AtomicInteger()

    @Volatile
    private var appContext: Context? = null
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        JmNerdHooks.describe = { song -> describe(app, song) }
        // 2.0: the Automix button on Now Playing turns the same setting as Settings does.
        JmAutomixHooks.toggle = { on -> com.music.bitchord.data.settings.AppSettings.setSmartFadeEnabled(on) }
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, null)
        _mode.value = stored?.let { runCatching { Mode.valueOf(it) }.getOrNull() } ?: Mode.TRACK
    }

    fun setMode(context: Context, mode: Mode) {
        _mode.value = mode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, mode.name).apply()
    }

    /**
     * The gain for [mediaId] in millibels, or null to leave the track to
     * BitChord's own normalisation (ReplayGain off, not a local file, no tags,
     * or tags not read yet). Called on the audio thread: a cache lookup, plus a
     * background read when the tags are missing or were written since.
     */
    fun gainMb(mediaId: String?): Int? {
        val mode = _mode.value
        if (mode == Mode.OFF || mediaId.isNullOrBlank()) return null
        if (isLocal(mediaId) && !isFresh(mediaId)) appContext?.let { prefetch(it, mediaId) }
        val tags = cache[mediaId]?.tags?.takeUnless { it.isEmpty } ?: return null
        return gainDbFor(tags, mode)?.let { (it * 100).roundToInt() }
    }

    /**
     * The stats for nerds line for [song]: the gain applied and which tag it
     * came from, "ReplayGain off", or "No ReplayGain tags". Null for songs not
     * on the phone, and while the tags are still being read.
     */
    fun describe(context: Context, song: Song): String? {
        val id = song.videoId.takeIf(::isLocal) ?: song.localUri?.takeIf(::isLocal) ?: return null
        val mode = _mode.value
        if (mode == Mode.OFF) return context.getString(R.string.jm_nerd_rg_off)
        val tags = cache[id]?.tags
        if (tags == null) {
            prefetch(context, id)
            return null
        }
        val gain = gainDbFor(tags, mode) ?: return context.getString(R.string.jm_nerd_rg_none)
        val usedAlbum = mode == Mode.ALBUM && tags.albumGainDb != null || mode == Mode.TRACK && tags.trackGainDb == null
        val tagGain = if (usedAlbum) tags.albumGainDb else tags.trackGainDb
        val kind = context.getString(if (usedAlbum) R.string.jm_nerd_rg_album else R.string.jm_nerd_rg_track)
        val limited = tagGain != null && kotlin.math.abs(tagGain - gain) >= 0.05
        val db = { d: Double -> String.format(java.util.Locale.ROOT, "%+.2f dB", d) }
        return if (limited) context.getString(R.string.jm_nerd_rg_limited, db(gain), kind, db(tagGain!!))
        else context.getString(R.string.jm_nerd_rg, db(gain), kind)
    }

    /**
     * Reads the tags of [mediaIds] in the background, once each. [onRead] gets each id whose
     * tags were read (on a background thread), so the pipeline readout can show the gain.
     */
    fun prefetch(context: Context, vararg mediaIds: String?, onRead: (String) -> Unit = {}) {
        val app = context.applicationContext
        for (id in mediaIds) {
            if (id.isNullOrBlank() || isFresh(id) || !isLocal(id) || !loading.add(id)) continue
            scope.launch {
                read(id) { app.contentResolver.openInputStream(Uri.parse(id)) }
                loading.remove(id)
                JmNerdHooks.version.value++ // stats for nerds can say the gain now
                onRead(id)
            }
        }
    }

    private fun isFresh(id: String): Boolean = cache[id]?.generation == generation.get()

    /** Reads the tags of [id] now, on this thread. A file that can't be read counts as untagged. */
    internal fun read(id: String, open: () -> InputStream?) {
        val from = generation.get()
        val tags = runCatching { open()?.use(::readFlacTags) }
            .onFailure { Log.w(TAG, "Could not read tags of $id: ${it.message}") }.getOrNull()
        cache[id] = Entry(tags ?: Tags(), from)
    }

    /**
     * [upstream], with a song's ReplayGain read before its first byte is handed over, so its
     * very first sample is at the right volume. The player fills its output buffer ahead of
     * the speaker, so a gain that arrives late is heard later still. Runs on the player's
     * loading thread; the tags sit at the start of the file it is about to read anyway.
     */
    @OptIn(UnstableApi::class)
    fun readFirst(context: Context, upstream: DataSource.Factory): DataSource.Factory {
        val app = context.applicationContext
        return ResolvingDataSource.Factory(upstream) { spec ->
            val id = spec.uri.toString()
            if (_mode.value != Mode.OFF && isLocal(id) && !cache.containsKey(id)) {
                read(id) { app.contentResolver.openInputStream(spec.uri) }
            }
            spec
        }
    }

    /** Forget a file's tags, so the next play reads them again (after a tag edit). */
    fun invalidate(mediaId: String) {
        cache.remove(mediaId)
    }

    /**
     * ReplayGain tags were written: read every file's again when it is next needed. What was
     * read before stays in use until then, so the song playing doesn't jump to no gain.
     */
    fun forgetAll() {
        generation.incrementAndGet()
    }

    private fun isLocal(id: String): Boolean = id.startsWith("content://") || id.startsWith("file://")

    /** The gain to apply in dB, peak-limited so the result never clips. */
    internal fun gainDbFor(tags: Tags, mode: Mode): Double? {
        val (gain, peak) = when (mode) {
            Mode.OFF -> return null
            Mode.ALBUM -> (tags.albumGainDb ?: tags.trackGainDb) to
                (if (tags.albumGainDb != null) tags.albumPeak else tags.trackPeak)
            Mode.TRACK -> (tags.trackGainDb ?: tags.albumGainDb) to
                (if (tags.trackGainDb != null) tags.trackPeak else tags.albumPeak)
        }
        if (gain == null) return null
        val headroom = peak?.takeIf { it > 0.0 }?.let { -20.0 * log10(it) }
        val limited = if (headroom != null) min(gain, headroom) else gain
        return limited.coerceIn(MIN_DB, MAX_DB)
    }

    private const val MAX_ID3_TAG = 64 * 1024 * 1024

    /**
     * The REPLAYGAIN_* Vorbis comments of a FLAC stream, or null when it is
     * not a FLAC. Reads only the metadata blocks; skips any ID3v2 header some
     * taggers put in front.
     */
    internal fun readFlacTags(input: InputStream): Tags? {
        val data = DataInputStream(input.buffered())
        try {
            var magic = ByteArray(4).also(data::readFully)
            val magic0 = magic
            if (magic[0] == 'I'.code.toByte() && magic[1] == 'D'.code.toByte() && magic[2] == '3'.code.toByte()) {
                val rest = ByteArray(6).also(data::readFully)
                val size = (rest[2].toInt() and 0x7F shl 21) or (rest[3].toInt() and 0x7F shl 14) or
                    (rest[4].toInt() and 0x7F shl 7) or (rest[5].toInt() and 0x7F)
                if (size < 0 || size > MAX_ID3_TAG) return null
                val tag = ByteArray(size).also(data::readFully)
                magic = ByteArray(4)
                val n = runCatching { data.readFully(magic); 4 }.getOrDefault(0)
                if (n < 4 || String(magic, Charsets.US_ASCII) != "fLaC") {
                    // An MP3: its ReplayGain is in TXXX frames of this ID3 tag.
                    val prefix = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), magic0[3],
                        rest[0], rest[1], rest[2], rest[3], rest[4], rest[5])
                    val seq = java.io.SequenceInputStream(java.io.ByteArrayInputStream(prefix), java.io.ByteArrayInputStream(tag))
                    val id3 = JmId3Tags.parse(seq) ?: return null
                    return tagsOf(JmId3Tags.comments(id3))
                }
            }
            if (String(magic, Charsets.US_ASCII) != "fLaC") return null
            while (true) {
                val header = data.readUnsignedByte()
                val last = header and 0x80 != 0
                val type = header and 0x7F
                val length = (data.readUnsignedByte() shl 16) or (data.readUnsignedByte() shl 8) or data.readUnsignedByte()
                if (type == 4) {
                    val block = ByteArray(length).also(data::readFully)
                    return parseVorbisComments(block)
                }
                skipFully(data, length.toLong())
                if (last) return Tags()
            }
        } catch (_: EOFException) {
            return Tags()
        }
    }

    /** The ReplayGain fields among [pairs]. */
    internal fun tagsOf(pairs: List<Pair<String, String>>): Tags = pairs.fold(Tags()) { tags, (k, value) ->
        when (k.uppercase(Locale.ROOT)) {
            "REPLAYGAIN_TRACK_GAIN" -> tags.copy(trackGainDb = parseNumber(value))
            "REPLAYGAIN_TRACK_PEAK" -> tags.copy(trackPeak = parseNumber(value))
            "REPLAYGAIN_ALBUM_GAIN" -> tags.copy(albumGainDb = parseNumber(value))
            "REPLAYGAIN_ALBUM_PEAK" -> tags.copy(albumPeak = parseNumber(value))
            else -> tags
        }
    }

    internal fun parseVorbisComments(block: ByteArray): Tags {
        var at = 0
        fun int(): Int {
            val v = (block[at].toInt() and 0xFF) or ((block[at + 1].toInt() and 0xFF) shl 8) or
                ((block[at + 2].toInt() and 0xFF) shl 16) or ((block[at + 3].toInt() and 0xFF) shl 24)
            at += 4
            return v
        }
        var tags = Tags()
        runCatching {
            val vendor = int()
            at += vendor
            val count = int()
            repeat(count) {
                val len = int()
                if (len < 0 || at + len > block.size) return tags
                val comment = String(block, at, len, Charsets.UTF_8)
                at += len
                val key = comment.substringBefore('=').uppercase(Locale.ROOT)
                val value = comment.substringAfter('=', "")
                tags = when (key) {
                    "REPLAYGAIN_TRACK_GAIN" -> tags.copy(trackGainDb = parseNumber(value))
                    "REPLAYGAIN_TRACK_PEAK" -> tags.copy(trackPeak = parseNumber(value))
                    "REPLAYGAIN_ALBUM_GAIN" -> tags.copy(albumGainDb = parseNumber(value))
                    "REPLAYGAIN_ALBUM_PEAK" -> tags.copy(albumPeak = parseNumber(value))
                    else -> tags
                }
            }
        }
        return tags
    }

    /** "-6.20 dB", "+1.5", "0.98765" → the number. */
    internal fun parseNumber(raw: String): Double? =
        raw.trim().removeSuffix("dB").removeSuffix("DB").removeSuffix("db").trim()
            .removePrefix("+").replace(',', '.').toDoubleOrNull()

    private fun skipFully(input: DataInputStream, count: Long) {
        var left = count
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped <= 0) {
                if (input.read() < 0) throw EOFException()
                left--
            } else {
                left -= skipped
            }
        }
    }
}
