package com.music.bitchord.jmplayer

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

/**
 * Library health's ReplayGain scanner: measures the loudness of FLACs that
 * have no ReplayGain tags (on the phone, see [JmLoudnessMath]); when the run
 * ends or is stopped the gains are shown for review, and the ones saved are
 * written as REPLAYGAIN_TRACK_GAIN / _PEAK and REPLAYGAIN_ALBUM_GAIN / _PEAK
 * through [JmTagWriter]'s safe write. Only the tags change, never the audio.
 *
 * Every measurement is kept in `files/jm_loudness.json` (keyed by path, with
 * the file's size and date), so a song is measured once: the first run does
 * the whole library, later runs only songs added since. A new song on an
 * album that already has album gain takes that album gain, so the album stays
 * as it was. Runs only when tapped; can be stopped and picks up where it left
 * off.
 */
object JmLoudness {
    @Serializable
    data class Measure(val stamp: String, val lufs: Double, val peak: Double, val hist: String)

    data class Progress(val done: Int, val total: Int, val ready: Int)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var file: File? = null
    private var job: Job? = null
    @Volatile private var cache: Map<String, Measure> = emptyMap()

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()


    private fun load(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "jm_loudness.json")
        file = f
        cache = runCatching { json.decodeFromString<Map<String, Measure>>(f.readText()) }.getOrDefault(emptyMap())
    }

    /** Whether [item] is a FLAC without ReplayGain tags. */
    fun needsTags(item: JmLibraryScan.Item): Boolean {
        val info = item.info ?: return false
        return info.get("REPLAYGAIN_TRACK_GAIN") == null && info.get("R128_TRACK_GAIN") == null
    }

    /**
     * A FLAC this scanner gave track gain when a run was stopped mid-album:
     * its album gain is added once the rest of the album is measured.
     */
    private fun needsAlbumGain(item: JmLibraryScan.Item): Boolean {
        val info = item.info ?: return false
        return info.get("REPLAYGAIN_TRACK_GAIN") != null && info.get("REPLAYGAIN_ALBUM_GAIN") == null &&
            !albumKey(item).startsWith("song:") && cache[item.path] != null
    }

    /** How many songs in [items] wait for their album gain after a stopped run (reads the kept measurements). */
    suspend fun albumGainPending(context: Context, items: List<JmLibraryScan.Item>): Int = withContext(Dispatchers.IO) {
        load(context.applicationContext)
        items.count(::needsAlbumGain)
    }

    private fun stampOf(path: String) = File(path).let { "${it.length()}-${it.lastModified()}" }

    private fun albumKey(item: JmLibraryScan.Item): String =
        if (JmLibraryScan.unknown(item.album)) "song:" + item.path
        else item.album.lowercase(Locale.ROOT).trim() + "|" + (item.tag("ALBUMARTIST") ?: item.artist).lowercase(Locale.ROOT).trim()

    /**
     * The gains a run worked out for one song, shown for review before
     * anything is written. Album gain is there only when the whole album was
     * measured (or the album already had it); otherwise it follows later.
     */
    data class Proposal(
        val item: JmLibraryScan.Item,
        val trackGain: String?,
        val trackPeak: String?,
        val albumGain: String?,
        val albumPeak: String?,
    ) {
        val tags: Map<String, String?> get() = buildMap {
            trackGain?.let { put("REPLAYGAIN_TRACK_GAIN", it) }
            trackPeak?.let { put("REPLAYGAIN_TRACK_PEAK", it) }
            albumGain?.let { put("REPLAYGAIN_ALBUM_GAIN", it) }
            albumPeak?.takeIf { it.isNotBlank() }?.let { put("REPLAYGAIN_ALBUM_PEAK", it) }
        }
    }

    private val _review = MutableStateFlow<List<Proposal>?>(null)
    /** What the last run (finished or stopped) found, waiting to be saved. */
    val review: StateFlow<List<Proposal>?> = _review.asStateFlow()

    fun dismissReview() { _review.value = null }

    /**
     * What can be saved now, worked out from the kept measurements alone (no
     * decoding): every FLAC without ReplayGain that has been measured gets its
     * track gain, and album gain once every song of its album that needs it is
     * measured (or the album already carries one). Songs waiting only for album
     * gain are included once their album is complete.
     */
    private fun proposals(items: List<JmLibraryScan.Item>): List<Proposal> {
        val out = ArrayList<Proposal>()
        val flacs = items.filter { it.info != null }
        for ((key, songs) in flacs.groupBy(::albumKey)) {
            val need = songs.filter { needsTags(it) || needsAlbumGain(it) }
            if (need.isEmpty()) continue
            fun measured(i: JmLibraryScan.Item) = cache[i.path]?.takeIf { it.stamp == stampOf(i.path) }
            val tagged = songs.firstOrNull { it.tag("REPLAYGAIN_TRACK_GAIN") != null && it.tag("REPLAYGAIN_ALBUM_GAIN") != null }
            val whole = need.filter(::needsTags).all { measured(it) != null }
            val album: Pair<String, String>? = when {
                key.startsWith("song:") -> null
                tagged != null -> tagged.tag("REPLAYGAIN_ALBUM_GAIN")!! to (tagged.tag("REPLAYGAIN_ALBUM_PEAK") ?: "")
                !whole -> null
                else -> {
                    val ms = songs.mapNotNull { cache[it.path] }
                    val hist = IntArray(JmLoudnessMath.BINS)
                    ms.forEach { m -> JmLoudnessMath.unpack(m.hist).forEachIndexed { i, c -> hist[i] += c } }
                    JmLoudnessMath.integrated(hist)?.let { lufs -> db(JmLoudnessMath.gainDb(lufs)) to peak(ms.maxOf { it.peak }) }
                }
            }
            for (item in need) {
                val own = needsTags(item)
                val m = if (own) measured(item) ?: continue else null
                if (!own && album == null) continue
                out += Proposal(
                    item,
                    trackGain = m?.let { db(JmLoudnessMath.gainDb(it.lufs)) },
                    trackPeak = m?.let { peak(it.peak) },
                    albumGain = album?.first,
                    albumPeak = album?.second,
                )
            }
        }
        return out
    }

    /** Opens the review with everything measured so far (a run may still be going). */
    suspend fun openReview(context: Context, items: List<JmLibraryScan.Item>) {
        val list = withContext(Dispatchers.IO) {
            load(context.applicationContext)
            proposals(items)
        }
        _review.value = list
    }

    /** How many songs [openReview] would list now. */
    suspend fun readyCount(context: Context, items: List<JmLibraryScan.Item>): Int = withContext(Dispatchers.IO) {
        load(context.applicationContext)
        proposals(items).size
    }

    /**
     * Measures every FLAC in [items] that has no ReplayGain, album by album,
     * in the background. Nothing is written: measurements are kept, and the
     * review (opened when the run ends or is stopped, or from Review at any
     * time) lists what they give, to be saved from there.
     */
    fun run(context: Context, items: List<JmLibraryScan.Item>) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        _review.value = null
        job = scope.launch {
            withContext(Dispatchers.IO) { load(app) }
            val flacs = items.filter { it.info != null }
            val targets = flacs.filter(::needsTags)
            val albums = flacs.groupBy(::albumKey).filter { (_, songs) -> songs.any(::needsTags) }
            val toMeasure = targets.count { cache[it.path]?.stamp != stampOf(it.path) }
            var done = 0
            fun ready() = targets.count { cache[it.path]?.stamp == stampOf(it.path) }
            _progress.value = Progress(0, toMeasure, ready())
            try {
                for ((_, songs) in albums) {
                    if (!isActive) break
                    val fresh = songs.filter { needsTags(it) && cache[it.path]?.stamp != stampOf(it.path) }
                    // Two at a time; each result is kept as soon as it's in.
                    for (pair in fresh.chunked(2)) {
                        if (!isActive) break
                        pair.map { item -> async(Dispatchers.IO) { item.path to runCatching { measure(item.path) { !isActive } }.getOrNull() } }
                            .awaitAll()
                            .forEach { (path, m) -> if (m != null) cache = cache + (path to m) }
                        done += pair.size
                        _progress.value = Progress(done, toMeasure, ready())
                    }
                    save()
                }
            } finally {
                withContext(NonCancellable) {
                    save()
                    // The kept list as it is now: songs saved from a review during the run are no longer offered.
                    val list = withContext(Dispatchers.IO) { proposals(JmLibraryScan.items.value ?: items) }
                    _progress.value = null
                    if (list.isNotEmpty()) _review.value = list
                }
            }
        }
    }

    /** Writes [chosen] (from [review]) into the files; returns the tally by [JmTagWriter.Outcome] ordinal. */
    suspend fun write(context: Context, chosen: List<Proposal>, onStep: (Int, Int) -> Unit): IntArray {
        val app = context.applicationContext
        val tally = IntArray(JmTagWriter.Outcome.entries.size)
        chosen.forEachIndexed { i, p ->
            onStep(i, chosen.size)
            val tags = p.tags
            if (tags.isNotEmpty()) tally[JmTagWriter.write(app, p.item.path, JmFlacTags.Edit(set = tags)).ordinal]++
        }
        save()
        JmLibraryScan.reread(chosen.map { it.item.path }.toSet())
        _review.value = null
        return tally
    }

    fun stop() { job?.cancel() }

    /**
     * Stop: the run ends after the song being measured, and the review opens
     * at once with every song measured so far, to be saved from there.
     */
    suspend fun stopAndReview(context: Context, items: List<JmLibraryScan.Item>) {
        job?.cancelAndJoin()
        openReview(context, items)
    }


    /** Decodes [path] in full and measures it (blocking). */
    internal fun measure(path: String, stop: () -> Boolean): Measure? {
        val stamp = stampOf(path)
        JmPcmReader(path, wantBits = 0).use { r ->
            var meter: JmLoudnessMath.Meter? = null
            val ok = r.stream(stop) { data, frames, channels ->
                val m = meter ?: JmLoudnessMath.Meter(r.rate, channels).also { meter = it }
                m.add(data, frames, channels)
            }
            if (!ok) return null
            val m = meter ?: return null
            val (lufs, peak) = m.result() ?: return null
            return Measure(stamp, lufs, peak, JmLoudnessMath.pack(m.histogram))
        }
    }

    /** After [JmTagWriter] changed only [path]'s tags: its measurement still holds for the new file date. */
    fun restamp(path: String) {
        val m = cache[path] ?: return
        cache = cache + (path to m.copy(stamp = stampOf(path)))
    }

    private suspend fun save() = withContext(Dispatchers.IO) {
        val f = file ?: return@withContext
        lock.withLock {
            runCatching {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(json.encodeToString(cache))
                tmp.renameTo(f)
            }
        }
    }

    private fun db(v: Double) = String.format(Locale.ROOT, "%+.2f dB", v)
    private fun peak(v: Double) = String.format(Locale.ROOT, "%.6f", v)
}
