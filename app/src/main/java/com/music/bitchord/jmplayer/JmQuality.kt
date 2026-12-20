package com.music.bitchord.jmplayer

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.util.Base64
import com.music.bitchord.jmplayer.JmQualityMath.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.round

/**
 * The library health check's sound quality check, done the way Fakin' The
 * Funk describes its own (spectrum cut-off, plus whether the file plays to the
 * end): it decodes a dozen short stretches across each song, averages their
 * spectrum, and looks for the cliff a lossy source leaves (see
 * [JmQualityMath]). For 24-bit files it also checks whether the extra 8 bits
 * are all zero, which means a 16-bit file padded out.
 *
 * Decoding here is for looking only: it uses its own decoder and never
 * touches playback. Results are kept in `files/jm_quality.json`, keyed by the
 * file's size and date, so a song is only checked again after it changes.
 */
object JmQuality {
    @Serializable
    data class Result(
        /** "size-modified": a changed file is checked again. */
        val stamp: String,
        val verdict: Verdict,
        val rate: Int,
        val bits: Int,
        val cutoffHz: Int? = null,
        val kbps: Int? = null,
        /** True: a 24-bit file whose last 8 bits are all zero. Null when it couldn't be told. */
        val padded: Boolean? = null,
        /** The decoder gave up before the end of the file. */
        val damaged: Boolean = false,
        /** The averaged spectrum, one byte per [JmQualityMath.BAND_HZ] band, -dB. */
        val bands: String = "",
        val checkedAt: Long = 0L,
    ) {
        fun spectrum(): FloatArray = runCatching {
            val bytes = Base64.decode(bands, Base64.NO_WRAP)
            FloatArray(bytes.size) { -(bytes[it].toInt() and 0xFF).toFloat() }
        }.getOrDefault(FloatArray(0))
    }

    private val CHECKABLE_FORMATS = setOf("FLAC", "WAV", "M4A", "ALAC", "AIFF", "AIF", "MP3", "AAC", "OGG", "OPUS")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var file: File? = null
    private var job: Job? = null

    private val _results = MutableStateFlow<Map<String, Result>>(emptyMap())
    /** Kept results by file path. */
    val results: StateFlow<Map<String, Result>> = _results.asStateFlow()

    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    /** Songs checked and songs to check, while a check runs. */
    val progress: StateFlow<Pair<Int, Int>?> = _progress.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "jm_quality.json")
        file = f
        loading = scope.launch {
            _results.value = runCatching { json.decodeFromString<Map<String, Result>>(f.readText()) }.getOrDefault(emptyMap())
        }
    }

    private var loading: Job? = null

    /** [init], then waits until the kept results are read. */
    suspend fun ready(context: Context) {
        init(context)
        loading?.join()
    }

    fun stamp(f: File): String = "${f.length()}-${f.lastModified()}"

    /** The kept result for [item], if it is still about the file as it is now. */
    fun resultFor(item: JmLibraryScan.Item): Result? =
        _results.value[item.path]?.takeIf { it.stamp == "${item.size}-${item.modified}" }

    /** Songs [check] can look at: anything the phone can decode, lossless or not. */
    fun checkable(item: JmLibraryScan.Item): Boolean = item.format in CHECKABLE_FORMATS

    /** Checks [items] that have no up-to-date result, two at a time, in the background. */
    fun check(context: Context, items: List<JmLibraryScan.Item>, again: Boolean = false) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        init(app)
        job = scope.launch {
            ready(app)
            val todo = items.filter { checkable(it) && (again || resultFor(it) == null) }
            if (todo.isEmpty()) return@launch
            val done = AtomicInteger(0)
            _progress.value = 0 to todo.size
            val queue = java.util.concurrent.ConcurrentLinkedQueue(todo)
            val workers = List(2) {
                launch(Dispatchers.IO) {
                    while (true) {
                        ensureActive()
                        val item = queue.poll() ?: break
                        val result = runCatching { analyse(item) }.getOrNull()
                        if (result != null) _results.update { it + (item.path to result) }
                        val d = done.incrementAndGet()
                        _progress.value = d to todo.size
                        if (d % 40 == 0) save()
                    }
                }
            }
            try { workers.forEach { it.join() } } finally {
                _progress.value = null
                save()
            }
        }
    }

    fun stop() { job?.cancel() }

    /** After [JmTagWriter] changed only [path]'s tags: the result still holds for the new file date. */
    fun restamp(path: String) {
        val next = stamp(File(path))
        var changed = false
        _results.update { cur ->
            val r = cur[path] ?: return@update cur
            changed = true
            cur + (path to r.copy(stamp = next))
        }
        if (changed) scope.launch { save() }
    }

    /** Checks one song now (the detail page's Check again). */
    suspend fun checkOne(context: Context, item: JmLibraryScan.Item): Result? = withContext(Dispatchers.IO) {
        ready(context.applicationContext)
        val r = runCatching { analyse(item) }.getOrNull() ?: return@withContext null
        _results.update { it + (item.path to r) }
        save()
        r
    }

    private suspend fun save() = withContext(Dispatchers.IO) {
        val f = file ?: return@withContext
        lock.withLock {
            runCatching {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(json.encodeToString(_results.value))
                if (!tmp.renameTo(f)) {
                    f.delete()
                    tmp.renameTo(f)
                }
            }
        }
    }

    /** Checks one file (blocking). */
    fun analyse(item: JmLibraryScan.Item): Result {
        val f = File(item.path)
        val stamp = stamp(f)
        JmPcmReader(item.path, wantBits = item.info?.bits ?: 0).use { r ->
            val rate = r.rate
            val n = JmQualityMath.fftSize(rate)
            val spectrum = JmQualityMath.Spectrum(n)
            val durUs = r.durationUs.coerceAtLeast(1L)
            val readBuf = FloatArray(n * 4)
            var damaged = false
            for (i in 0 until 12) {
                val at = (durUs * (0.06 + i * 0.08)).toLong()
                val samples = runCatching { r.read(at, n * 4, readBuf) }.getOrElse { damaged = true; null } ?: continue
                spectrum.add(samples.first, samples.second)
            }
            // Does it play to the end? A cut-short file has nothing to give there.
            val tail = runCatching { r.read((durUs * 0.985).toLong(), 1024, readBuf) }.getOrNull()
            if (tail == null || tail.second == 0) damaged = true
            val bands = spectrum.bands(rate)
            val cutoff = JmQualityMath.cutoff(bands)
            val kbps = r.kbps ?: (if (durUs > 0) (f.length() * 8_000L / durUs).toInt() else null)
            val verdict = JmQualityMath.verdict(cutoff, rate, item.lossless, kbps, spectrum.frames)
            val bytes = ByteArray(bands.size) { (-bands[it]).toInt().coerceIn(0, 255).toByte() }
            return Result(
                stamp = stamp,
                verdict = verdict,
                rate = rate,
                bits = item.info?.bits ?: r.bits,
                cutoffHz = cutoff,
                kbps = if (item.lossless) null else kbps,
                padded = r.padded,
                damaged = damaged,
                bands = Base64.encodeToString(bytes, Base64.NO_WRAP),
                checkedAt = System.currentTimeMillis(),
            )
        }
    }

    /**
     * A spectrogram of [path] for the detail page: [columns] moments across the
     * song, each a column of dB values from 0 Hz up to half the sample rate.
     */
    suspend fun spectrogram(path: String, columns: Int = 140): Pair<List<FloatArray>, Int>? =
        gram(path, columns)?.let { it.columns to it.rate }

    /** A spectrogram with the song's length, for the song menu's Spectrogram page (2.0). */
    class Gram(val columns: List<FloatArray>, val rate: Int, val durationUs: Long)

    /**
     * Decodes the song once from start to end and keeps [n] mono samples at each
     * of [columns] points, rather than seeking 320 times: every seek resets the
     * decoder, and on a phone that made the page sit on its spinner for minutes.
     * [onProgress] gets 0..1. Falls back to plain 16-bit output if float fails.
     */
    suspend fun gram(path: String, columns: Int = 140, onProgress: (Float) -> Unit = {}): Gram? = withContext(Dispatchers.IO) {
        for (askFloat in listOf(true, false)) {
            val g = runCatching { gramOnce(path, columns, askFloat, onProgress) }.getOrNull()
            if (g != null) return@withContext g
            ensureActive()
        }
        null
    }

    private suspend fun gramOnce(path: String, columns: Int, askFloat: Boolean, onProgress: (Float) -> Unit): Gram? {
        val job = kotlin.coroutines.coroutineContext[Job]
        return JmPcmReader(path, wantBits = 0, askFloat = askFloat).use { r ->
            val n = JmQualityMath.fftSize(r.rate)
            val spec = JmQualityMath.Spectrum(n)
            val total = (r.durationUs.coerceAtLeast(1L) * r.rate / 1_000_000L).coerceAtLeast(1L)
            val targets = LongArray(columns) { c -> (total * (0.01 + c * 0.98 / columns)).toLong() }
            val out = ArrayList<FloatArray>(columns)
            val buf = FloatArray(n)
            var filled = 0
            var pos = 0L
            var lastShown = -1
            r.stream(stop = { job?.isActive == false || out.size >= columns }) { block, frames, ch ->
                for (f in 0 until frames) {
                    if (out.size < columns && pos >= targets[out.size]) {
                        var m = 0f
                        for (k in 0 until ch) m += block[f * ch + k]
                        buf[filled++] = m / ch
                        if (filled == n) {
                            val col = FloatArray(n / 2)
                            spec.frameDb(buf, 0, col)
                            out += col
                            filled = 0
                        }
                    }
                    pos++
                }
                val shown = (pos * 100 / total).toInt()
                if (shown != lastShown) { lastShown = shown; onProgress((shown / 100f).coerceIn(0f, 1f)) }
            }
            // Most of the song read is enough; the rest stays silent.
            if (out.size < columns * 9 / 10) return@use null
            while (out.size < columns) out += FloatArray(n / 2) { -160f }
            Gram(out, r.rate, r.durationUs)
        }
    }
}

/**
 * Short stretches of a song decoded to mono floats, for looking at only.
 * Asks the decoder for float output, which keeps 24-bit samples whole so
 * padding can be told; older decoders give 16-bit, and then it can't.
 */
internal class JmPcmReader(path: String, private val wantBits: Int, askFloat: Boolean = true) : Closeable {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    val rate: Int
    val durationUs: Long
    val kbps: Int?
    var bits: Int = 16
        private set
    private var channels: Int
    private var encoding = AudioFormat.ENCODING_PCM_16BIT

    /** Nothing fed to the decoder yet: no flush needed (a flush straight after start can drop the codec's setup data). */
    private var fresh = true

    /** Why the last [stream] returned false, for the log and the screen. */
    var failure: String? = null
        private set

    private var nonZero = 0L
    private var notPadded = false
    private var sawWide = false

    /** True when every 24-bit sample read so far ended in eight zero bits. */
    val padded: Boolean?
        get() = when {
            wantBits != 24 || !sawWide || nonZero < 20_000 -> null
            else -> !notPadded
        }

    init {
        extractor.setDataSource(path)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: run { extractor.release(); error("no audio") }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        kbps = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) format.getInteger(MediaFormat.KEY_BIT_RATE) / 1000 else null
        codec = start(mime, format, askFloat)
    }

    private fun start(mime: String, format: MediaFormat, askFloat: Boolean): MediaCodec {
        if (askFloat && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val c = MediaCodec.createDecoderByType(mime)
            val asked = MediaFormat(format).apply { setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT) }
            if (runCatching { c.configure(asked, null, null, 0); c.start() }.isSuccess) return c
            c.release()
        }
        return MediaCodec.createDecoderByType(mime).apply { configure(format, null, null, 0); start() }
    }

    private fun takeFormat(f: MediaFormat) {
        if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        encoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && f.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            f.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else AudioFormat.ENCODING_PCM_16BIT
        bits = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> 32
            AudioFormat.ENCODING_PCM_8BIT -> 8
            21 -> 24 // ENCODING_PCM_24BIT_PACKED
            22 -> 32 // ENCODING_PCM_32BIT
            else -> 16
        }
    }

    /**
     * Up to [frames] mono samples from [atUs] on, and how many there are; null
     * at the end of the file. Throws when the decoder fails (a damaged file).
     */
    fun read(atUs: Long, frames: Int, buffer: FloatArray? = null): Pair<FloatArray, Int>? {
        extractor.seekTo(atUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        if (!fresh) codec.flush()
        fresh = false
        val out = if (buffer != null && buffer.size >= frames) buffer else FloatArray(frames)
        var got = 0
        var inputDone = false
        var ended = false
        val info = MediaCodec.BufferInfo()
        var spins = 0
        while (got < frames && !ended && spins++ < 4000) {
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(2_000)
                if (i >= 0) {
                    val buf = codec.getInputBuffer(i)!!
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 2_000)
            when {
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> takeFormat(codec.outputFormat)
                o >= 0 -> {
                    if (info.size > 0) {
                        val b = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        b.position(info.offset); b.limit(info.offset + info.size)
                        got = copy(b, out, got)
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) ended = true
                    codec.releaseOutputBuffer(o, false)
                }
            }
        }
        return if (got == 0 && ended) null else out to got
    }

    /**
     * Decodes the whole song from the start and hands each buffer to [onBlock]
     * as interleaved samples in -1..1 (frames, channels). Stops early when
     * [stop] says so. False when the decoder failed or was stopped.
     */
    fun stream(stop: () -> Boolean, onBlock: (FloatArray, Int, Int) -> Unit): Boolean {
        failure = null
        if (!fresh) {
            extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            codec.flush()
        }
        fresh = false
        var scratch = FloatArray(8192)
        var inputDone = false
        val info = MediaCodec.BufferInfo()
        var frames = 0L
        var quietSince = System.nanoTime()
        while (true) {
            if (stop()) { failure = "stopped"; return false }
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(5_000)
                if (i >= 0) {
                    val buf = codec.getInputBuffer(i)!!
                    val size = extractor.readSampleData(buf, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 5_000)
            when {
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> takeFormat(codec.outputFormat)
                o >= 0 -> {
                    quietSince = System.nanoTime()
                    if (info.size > 0) {
                        val b = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        b.position(info.offset); b.limit(info.offset + info.size)
                        val bytesPer = when (encoding) { AudioFormat.ENCODING_PCM_FLOAT, 22 -> 4; 21 -> 3; else -> 2 }
                        val count = (info.size / bytesPer) / channels * channels
                        if (scratch.size < count) scratch = FloatArray(count)
                        when (encoding) {
                            AudioFormat.ENCODING_PCM_FLOAT -> b.asFloatBuffer().get(scratch, 0, count)
                            22 -> { val ib = b.asIntBuffer(); for (k in 0 until count) scratch[k] = ib.get() / 2147483648f }
                            21 -> for (k in 0 until count) {
                                val lo = b.get().toInt() and 0xFF; val mid = b.get().toInt() and 0xFF; val hi = b.get().toInt()
                                scratch[k] = ((hi shl 16) or (mid shl 8) or lo) / 8388608f
                            }
                            else -> { val sb = b.asShortBuffer(); for (k in 0 until count) scratch[k] = sb.get() / 32768f }
                        }
                        frames += count / channels
                        onBlock(scratch, count / channels, channels)
                    }
                    val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(o, false)
                    if (end) return true
                }
                else -> if (System.nanoTime() - quietSince > 8_000_000_000L) {
                    // The decoder stopped answering. Nearly the whole song decoded counts as done.
                    val gotUs = if (rate > 0) frames * 1_000_000L / rate else 0L
                    if (inputDone && durationUs > 0 && gotUs >= durationUs * 98 / 100) return true
                    failure = "decoder stopped answering after ${gotUs / 1_000_000} s of ${durationUs / 1_000_000} s" +
                        (if (inputDone) "" else " (input not finished)") + ", output ${encodingName()}"
                    return false
                }
            }
        }
    }

    private fun encodingName() = when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> "float"; 22 -> "32-bit"; 21 -> "24-bit"; AudioFormat.ENCODING_PCM_8BIT -> "8-bit"; else -> "16-bit"
    }

    private fun copy(b: java.nio.ByteBuffer, out: FloatArray, start: Int): Int {
        var got = start
        val ch = channels
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val fb = b.asFloatBuffer()
                val frameCount = fb.remaining() / ch
                for (f in 0 until frameCount) {
                    var sum = 0f
                    for (c in 0 until ch) {
                        val v = fb.get()
                        sum += v
                        if (wantBits == 24 && v != 0f) {
                            sawWide = true
                            nonZero++
                            if (!notPadded) { val x = v * 32768f; if (abs(x - round(x)) > 1e-3f) notPadded = true }
                        }
                    }
                    if (got < out.size) out[got++] = sum / ch
                }
            }
            22 -> {
                val ib = b.asIntBuffer()
                val frameCount = ib.remaining() / ch
                for (f in 0 until frameCount) {
                    var sum = 0f
                    for (c in 0 until ch) {
                        val v = ib.get()
                        sum += v / 2147483648f
                        if (wantBits == 24 && v != 0) { sawWide = true; nonZero++; if (v and 0xFFFF != 0) notPadded = true } // 16 bits padded to 32 end in 16 zeros
                    }
                    if (got < out.size) out[got++] = sum / ch
                }
            }
            21 -> {
                val frameCount = b.remaining() / (3 * ch)
                for (f in 0 until frameCount) {
                    var sum = 0f
                    for (c in 0 until ch) {
                        val lo = b.get().toInt() and 0xFF
                        val mid = b.get().toInt() and 0xFF
                        val hi = b.get().toInt()
                        val v = (hi shl 16) or (mid shl 8) or lo
                        sum += v / 8388608f
                        if (wantBits == 24 && v != 0) { sawWide = true; nonZero++; if (lo != 0) notPadded = true }
                    }
                    if (got < out.size) out[got++] = sum / ch
                }
            }
            else -> {
                val sb = b.asShortBuffer()
                val frameCount = sb.remaining() / ch
                for (f in 0 until frameCount) {
                    var sum = 0f
                    for (c in 0 until ch) sum += sb.get() / 32768f
                    if (got < out.size) out[got++] = sum / ch
                }
            }
        }
        return got
    }

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }
}
