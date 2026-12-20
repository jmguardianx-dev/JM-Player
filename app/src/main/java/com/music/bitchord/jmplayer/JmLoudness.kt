package com.music.bitchord.jmplayer

import android.content.Context
import android.os.Build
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

    /** A run: [done] of [total] songs tried, [ready] measured and waiting for review, [failed] that couldn't be measured. */
    data class Progress(val done: Int, val total: Int, val ready: Int, val failed: Int = 0, val saving: Boolean = false)

    private val _lastSaved = MutableStateFlow<Int?>(null)
    /** How many songs the last run saved ReplayGain into, for the card. */
    val lastSaved: StateFlow<Int?> = _lastSaved.asStateFlow()

    /** Songs that couldn't be measured, and why (the first reason seen). Cleared when a run starts. */
    data class Problem(val count: Int, val song: String, val reason: String)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var file: File? = null
    private var job: Job? = null
    @Volatile private var cache: Map<String, Measure> = emptyMap()

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()

    private val _problem = MutableStateFlow<Problem?>(null)
    val problem: StateFlow<Problem?> = _problem.asStateFlow()

    /** Songs that failed this session (path to stamp), skipped by later runs so a batch isn't spent on them again. */
    private val failedPaths = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val _measuring = MutableStateFlow<Set<String>>(emptySet())
    /** Paths being decoded right now. */
    val measuring: StateFlow<Set<String>> = _measuring.asStateFlow()

    private val _failures = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Songs that couldn't be measured this session, with why. */
    val failures: StateFlow<Map<String, String>> = _failures.asStateFlow()

    /** Songs that already had ReplayGain and were picked from the list to measure again: offered in the review too. */
    private val redo = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** Where a FLAC stands, for the ReplayGain list. */
    enum class State { TAGGED, MEASURED, UNTAGGED, FAILED }

    data class Row(val item: JmLibraryScan.Item, val state: State, val gain: String?, val why: String?)

    /** Every FLAC in [items] with its state and gain (the tag's, or the one measured and not saved yet). */
    suspend fun rows(context: Context, items: List<JmLibraryScan.Item>): List<Row> = withContext(Dispatchers.IO) {
        load(context.applicationContext)
        val failed = _failures.value
        val snap = cache
        items.filter { it.info != null }.map { item ->
            val tag = item.tag("REPLAYGAIN_TRACK_GAIN")
            val m = snap[item.path]?.takeIf { it.stamp == itemStamp(item) }
            val pending = m != null && (tag == null || item.path in redo)
            when {
                pending -> Row(item, State.MEASURED, db(JmLoudnessMath.gainDb(m!!.lufs)), null)
                tag != null -> Row(item, State.TAGGED, tag, null)
                item.path in failed -> Row(item, State.FAILED, null, failed[item.path])
                else -> Row(item, State.UNTAGGED, null, null)
            }
        }
    }

    /** How many songs [run] would measure now (no ReplayGain, not measured yet, not failed this session). */
    suspend fun toMeasureCount(context: Context, items: List<JmLibraryScan.Item>): Int = withContext(Dispatchers.IO) {
        load(context.applicationContext)
        items.count { it.info != null && needsTags(it) && wanted(it) }
    }

    private fun wanted(item: JmLibraryScan.Item): Boolean {
        val stamp = itemStamp(item)
        return cache[item.path]?.stamp != stamp && failedPaths[item.path] != stamp
    }

    /** The batch size asked last time (0 = all). */
    fun lastBatch(context: Context): Int =
        context.getSharedPreferences("jm_loudness", Context.MODE_PRIVATE).getInt("batch", 50)

    private fun keepBatch(context: Context, n: Int) =
        context.getSharedPreferences("jm_loudness", Context.MODE_PRIVATE).edit().putInt("batch", n).apply()

    private val loadLock = Any()

    private fun load(context: Context) {
        if (file != null) return
        synchronized(loadLock) {
            if (file != null) return
            val f = File(context.filesDir, "jm_loudness.json")
            cache = runCatching { json.decodeFromString<Map<String, Measure>>(f.readText()) }.getOrDefault(emptyMap())
            file = f
        }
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

    private fun itemStamp(item: JmLibraryScan.Item): String = "${item.size}-${item.modified}"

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
            val need = songs.filter { needsTags(it) || needsAlbumGain(it) || it.path in redo }
            if (need.isEmpty()) continue
            fun measured(i: JmLibraryScan.Item) = cache[i.path]?.takeIf { it.stamp == itemStamp(i) }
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
                val own = needsTags(item) || item.path in redo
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
     * Measures up to [batch] FLACs in [items] that have no ReplayGain (0 = all
     * of them), album by album, in the background (a foreground service keeps
     * it going when the screen or the app is left). Nothing is written:
     * measurements are kept, and the review (opened when the batch ends or is
     * paused, or from Review at any time) lists what they give.
     */
    fun run(context: Context, items: List<JmLibraryScan.Item>, batch: Int = 0, only: Set<String>? = null) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        if (only == null) keepBatch(app, batch)
        _review.value = null
        _problem.value = null
        if (only != null) {
            // Picked by hand: tried again even if they failed before, and measured even if already tagged.
            only.forEach { failedPaths.remove(it) }
            _failures.value = _failures.value - only
            items.filter { it.path in only && !needsTags(it) && it.info != null }.forEach { redo += it.path }
        }
        job = scope.launch {
            withContext(Dispatchers.IO) { load(app) }
            val flacs = items.filter { it.info != null }
            fun target(i: JmLibraryScan.Item) = if (only != null) i.path in only else needsTags(i)
            val targets = flacs.filter(::target)
            val targetStamps = targets.associate { it.path to itemStamp(it) }
            val albums = flacs.groupBy(::albumKey).filter { (_, songs) -> songs.any(::target) }
            val waiting = targets.count(::wanted)
            val total = if (batch > 0) minOf(batch, waiting) else waiting
            var done = 0
            var failed = 0
            var readyCount = targets.count { cache[it.path]?.stamp == targetStamps[it.path] }
            val working = HashMap(cache)
            var dirty = false
            var albumsSinceSave = 0
            var lastSaveMs = android.os.SystemClock.elapsedRealtime()
            _progress.value = Progress(0, total, readyCount)
            JmLoudnessService.start(app)
            try {
                outer@ for ((_, songs) in albums) {
                    if (!isActive || done >= total) break
                    val fresh = songs.filter { target(it) && wanted(it) }
                    // Two at a time; each result is kept as soon as it's in.
                    for (pair in fresh.chunked(2)) {
                        if (!isActive || done >= total) break@outer
                        val take = pair.take(total - done)
                        _measuring.value = take.map { it.path }.toSet()
                        var changed = false
                        take.map { item -> async(Dispatchers.IO) { item to measure(item.path) { !isActive } } }
                            .awaitAll()
                            .forEach { (item, out) ->
                                val (m, why) = out
                                if (m != null) {
                                    val prev = working.put(item.path, m)
                                    val st = targetStamps[item.path]
                                    if (st != null && prev?.stamp != st && m.stamp == st) readyCount++
                                    changed = true
                                    dirty = true
                                } else if (why != STOPPED) {
                                    failed++
                                    failedPaths[item.path] = itemStamp(item)
                                    _failures.value = _failures.value + (item.path to why.orEmpty())
                                    val first = _problem.value
                                    _problem.value = Problem(failed, first?.song ?: item.title, first?.reason ?: why.orEmpty())
                                    if (failed <= 5) JmCrashLog.recordError("JmLoudness", "Couldn't measure ${item.path}: $why")
                                }
                            }
                        if (changed) cache = HashMap(working)
                        done += take.size
                        _progress.value = Progress(done, total, readyCount, failed)
                    }
                    albumsSinceSave++
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (dirty && (albumsSinceSave >= 10 || now - lastSaveMs >= 30_000L)) {
                        save()
                        dirty = false
                        albumsSinceSave = 0
                        lastSaveMs = now
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    if (dirty) cache = HashMap(working)
                    save()
                    // The kept list as it is now: songs saved from a review during the run are no longer offered.
                    val list = withContext(Dispatchers.IO) { proposals(JmLibraryScan.items.value ?: items) }
                    _measuring.value = emptySet()
                    // One click: what was measured goes straight into the files, no review (the owner's choice from 1.4.1).
                    if (list.isNotEmpty()) saveAll(app, list, failed)
                    _progress.value = null
                }
            }
        }
    }

    /** Writes [chosen] (from [review]) into the files; returns the tally by [JmTagWriter.Outcome] ordinal. */
    suspend fun write(context: Context, chosen: List<Proposal>, onStep: (Int, Int) -> Unit): IntArray {
        val app = context.applicationContext
        val tally = IntArray(JmTagWriter.Outcome.entries.size)
        val savedPaths = ArrayList<String>()
        chosen.forEachIndexed { i, p ->
            onStep(i, chosen.size)
            val tags = p.tags
            if (tags.isNotEmpty()) {
                val out = JmTagWriter.write(app, p.item.path, JmFlacTags.Edit(set = tags), rescanNow = false)
                tally[out.ordinal]++
                if (out == JmTagWriter.Outcome.SAVED) savedPaths += p.item.path
            }
        }
        if (savedPaths.isNotEmpty()) JmTagWriter.rescan(app, savedPaths)
        save()
        chosen.forEach { redo -= it.item.path }
        JmLibraryScan.reread(chosen.map { it.item.path }.toSet())
        _review.value = null
        return tally
    }

    fun stop() { job?.cancel() }

    /** Writes every proposal, showing it as the run's progress. */
    private suspend fun saveAll(app: Context, list: List<Proposal>, failed: Int = 0) {
        _progress.value = Progress(0, list.size, 0, failed, saving = true)
        val tally = write(app, list) { i, n -> _progress.value = Progress(i, n, 0, failed, saving = true) }
        _lastSaved.value = tally[JmTagWriter.Outcome.SAVED.ordinal] + tally[JmTagWriter.Outcome.LATER.ordinal]
    }

    /** Saves songs measured earlier and not saved yet (from before saving was automatic). */
    suspend fun saveMeasured(context: Context, items: List<JmLibraryScan.Item>) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        withContext(Dispatchers.IO) { load(app) }
        val list = withContext(Dispatchers.IO) { proposals(JmLibraryScan.items.value ?: items) }
        if (list.isEmpty()) return
        JmLoudnessService.start(app)
        try { saveAll(app, list) } finally { _progress.value = null }
    }

    /**
     * Pause: the run ends after the song being measured, and the review opens
     * at once with every song measured so far. Measurements are kept, so the
     * next run carries on where this one paused.
     */
    suspend fun stopAndReview(context: Context, items: List<JmLibraryScan.Item>) {
        // The run's end saves what was measured; nothing to review any more.
        job?.cancelAndJoin()
    }


    private const val STOPPED = "stopped"

    /**
     * Decodes [path] in full and measures it (blocking): the measurement, or
     * null and why not. Asks for float output first and, if that fails, tries
     * once more with the decoder's own output.
     */
    internal fun measure(path: String, stop: () -> Boolean): Pair<Measure?, String?> {
        var why: String? = null
        for (askFloat in booleanArrayOf(true, false)) {
            if (!askFloat && Build.VERSION.SDK_INT < Build.VERSION_CODES.N) break
            val out = runCatching { measureOnce(path, askFloat, stop) }
                .getOrElse { e -> null to (e::class.java.simpleName + (e.message?.let { ": $it" } ?: "")) }
            if (out.first != null) return out
            if (stop()) return null to STOPPED
            why = why ?: out.second
        }
        return null to why
    }

    private fun measureOnce(path: String, askFloat: Boolean, stop: () -> Boolean): Pair<Measure?, String?> {
        val stamp = stampOf(path)
        JmPcmReader(path, wantBits = 0, askFloat = askFloat).use { r ->
            var meter: JmLoudnessMath.Meter? = null
            val ok = r.stream(stop) { data, frames, channels ->
                val m = meter ?: JmLoudnessMath.Meter(r.rate, channels).also { meter = it }
                m.add(data, frames, channels)
            }
            if (!ok) return null to (r.failure ?: "decoder failed")
            val m = meter ?: return null to "the decoder gave no sound"
            val (lufs, peak) = m.result() ?: return null to "silent or shorter than half a second"
            return Measure(stamp, lufs, peak, JmLoudnessMath.pack(m.histogram)) to null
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
                if (!tmp.renameTo(f)) {
                    f.delete()
                    tmp.renameTo(f)
                }
            }
        }
    }

    private fun db(v: Double) = String.format(Locale.ROOT, "%+.2f dB", v)
    private fun peak(v: Double) = String.format(Locale.ROOT, "%.6f", v)
}
