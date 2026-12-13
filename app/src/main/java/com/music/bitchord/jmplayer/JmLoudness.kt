package com.music.bitchord.jmplayer

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
 * have no ReplayGain tags (on the phone, see [JmLoudnessMath]) and writes
 * REPLAYGAIN_TRACK_GAIN / _PEAK and REPLAYGAIN_ALBUM_GAIN / _PEAK into them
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

    data class Progress(val done: Int, val total: Int, val written: Int)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var file: File? = null
    private var job: Job? = null
    @Volatile private var cache: Map<String, Measure> = emptyMap()

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()

    private val _last = MutableStateFlow<IntArray?>(null)
    /** How the last run's writes went, by [JmTagWriter.Outcome] ordinal. */
    val last: StateFlow<IntArray?> = _last.asStateFlow()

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

    private fun trackTags(m: Measure) = linkedMapOf<String, String?>(
        "REPLAYGAIN_TRACK_GAIN" to db(JmLoudnessMath.gainDb(m.lufs)),
        "REPLAYGAIN_TRACK_PEAK" to peak(m.peak),
    )

    private fun stampOf(path: String) = File(path).let { "${it.length()}-${it.lastModified()}" }

    private fun albumKey(item: JmLibraryScan.Item): String =
        if (JmLibraryScan.unknown(item.album)) "song:" + item.path
        else item.album.lowercase(Locale.ROOT).trim() + "|" + (item.tag("ALBUMARTIST") ?: item.artist).lowercase(Locale.ROOT).trim()

    /** Measures and tags every FLAC in [items] that has no ReplayGain, album by album, in the background. */
    fun run(context: Context, items: List<JmLibraryScan.Item>) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            withContext(Dispatchers.IO) { load(app) }
            val flacs = items.filter { it.info != null }
            val targets = flacs.filter { needsTags(it) || needsAlbumGain(it) }
            if (targets.isEmpty()) return@launch
            val albums = flacs.groupBy(::albumKey).filter { (_, songs) -> songs.any { needsTags(it) || needsAlbumGain(it) } }
            val toMeasure = targets.count { cache[it.path]?.stamp != stampOf(it.path) }
            var done = 0
            var written = 0
            val tally = IntArray(JmTagWriter.Outcome.entries.size)
            _progress.value = Progress(0, toMeasure, 0)
            // Songs of the album being measured that are measured but not tagged yet: a stop tags them with their track gain.
            var pending = emptyList<JmLibraryScan.Item>()
            try {
                for ((_, songs) in albums) {
                    if (!isActive) break
                    val need = songs.filter { needsTags(it) || needsAlbumGain(it) }
                    pending = need.filter(::needsTags)
                    // Measure this album's songs without tags (two at a time); kept ones are reused.
                    val fresh = need.filter { cache[it.path]?.stamp != stampOf(it.path) }
                    fresh.chunked(2).forEach { pair ->
                        if (!isActive) return@forEach
                        pair.map { item -> async(Dispatchers.IO) { item.path to runCatching { measure(item.path) { !isActive } }.getOrNull() } }
                            .awaitAll()
                            .forEach { (path, m) -> if (m != null) cache = cache + (path to m) }
                        done += pair.size
                        _progress.value = Progress(done, toMeasure, written)
                    }
                    if (!isActive) break
                    // Album gain: the one the album's tagged songs already carry, else worked out from this album's measurements.
                    val tagged = songs.firstOrNull { it.tag("REPLAYGAIN_TRACK_GAIN") != null && it.tag("REPLAYGAIN_ALBUM_GAIN") != null }
                    val album: Pair<String, String>? = if (tagged != null) {
                        tagged.tag("REPLAYGAIN_ALBUM_GAIN")!! to (tagged.tag("REPLAYGAIN_ALBUM_PEAK") ?: "")
                    } else {
                        val ms = songs.mapNotNull { cache[it.path] }
                        val hist = IntArray(JmLoudnessMath.BINS)
                        ms.forEach { m -> JmLoudnessMath.unpack(m.hist).forEachIndexed { i, c -> hist[i] += c } }
                        JmLoudnessMath.integrated(hist)?.let { lufs -> db(JmLoudnessMath.gainDb(lufs)) to peak(ms.maxOf { it.peak }) }
                    }
                    pending = emptyList()
                    for (item in need) {
                        val m = cache[item.path] ?: continue
                        // A song that already has its track gain only gets the album's.
                        val tags = if (needsTags(item)) trackTags(m) else linkedMapOf()
                        if (album != null && !albumKey(item).startsWith("song:")) {
                            tags["REPLAYGAIN_ALBUM_GAIN"] = album.first
                            if (album.second.isNotBlank()) tags["REPLAYGAIN_ALBUM_PEAK"] = album.second
                        }
                        if (tags.isEmpty()) continue
                        val outcome = JmTagWriter.write(app, item.path, JmFlacTags.Edit(set = tags))
                        tally[outcome.ordinal]++
                        if (outcome == JmTagWriter.Outcome.SAVED || outcome == JmTagWriter.Outcome.LATER) written++
                    }
                    _progress.value = Progress(done, toMeasure, written)
                    save()
                }
            } finally {
                withContext(NonCancellable) {
                    // Stopped mid-album: what was measured is written now (track gain), not lost.
                    for (item in pending) {
                        val m = cache[item.path]?.takeIf { it.stamp == stampOf(item.path) } ?: continue
                        val outcome = JmTagWriter.write(app, item.path, JmFlacTags.Edit(set = trackTags(m)))
                        tally[outcome.ordinal]++
                        if (outcome == JmTagWriter.Outcome.SAVED || outcome == JmTagWriter.Outcome.LATER) written++
                    }
                    save()
                    _last.value = tally
                    _progress.value = null
                    JmLibraryScan.reread(targets.map { it.path }.toSet())
                }
            }
        }
    }

    fun stop() { job?.cancel() }

    /** The last run's report was shown. */
    fun clearLast() { _last.value = null }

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
