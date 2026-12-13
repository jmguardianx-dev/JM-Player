package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * How many times each song on the phone has been played, and when last, kept
 * for good (BitChord's own stats are monthly and trimmed). Fed by the same
 * "counts as a play" BitChord's Replay uses, and read by the auto playlists
 * (Most played, Never played) and the backup.
 *
 * Keyed by the file's path when known, so a count survives the library being
 * re-scanned; else by its content address.
 */
object JmPlayCounts {
    data class Entry(val count: Int, val lastPlayedMs: Long)

    private const val FILE = "jm_play_counts.json"
    private val counts = ConcurrentHashMap<String, Entry>()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var file: File? = null
    private var pendingWrite: Job? = null
    private var app: Context? = null
    /** Done once the saved counts are read; Most played waits for it so it isn't built from nothing. */
    val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()

    fun init(context: Context) {
        val f = File(context.filesDir, FILE)
        file = f
        app = context.applicationContext
        io.launch {
            try {
                runCatching { decode(f.readText()) }.getOrNull()?.let { counts.putAll(it) }
            } finally {
                loaded.complete(Unit)
            }
        }
    }

    fun keyOf(song: Song): String? = song.localPath?.takeIf { it.isNotBlank() } ?: song.localUri

    /** One whole listen of [song]; songs not on the phone aren't counted. */
    fun record(song: Song) {
        val key = keyOf(song) ?: return
        val now = System.currentTimeMillis()
        counts.compute(key) { _, old -> Entry((old?.count ?: 0) + 1, now) }
        scheduleWrite()
        app?.let(JmAutoPlaylists::playsChanged)
    }

    fun of(song: Song): Entry? = keyOf(song)?.let { counts[it] }

    /** Everything, for the backup. */
    fun snapshot(): Map<String, Entry> = HashMap(counts)

    /** Restores counts from a backup, keeping the higher figure for songs counted on both sides. */
    fun merge(from: Map<String, Entry>) {
        for ((k, v) in from) {
            counts.merge(k, v) { a, b -> Entry(maxOf(a.count, b.count), maxOf(a.lastPlayedMs, b.lastPlayedMs)) }
        }
        scheduleWrite()
    }

    /** A file moved or renamed: its count follows it. */
    fun moved(oldKey: String, newKey: String) {
        counts.remove(oldKey)?.let { counts[newKey] = it; scheduleWrite() }
    }

    internal fun encode(map: Map<String, Entry>): String = JSONObject().apply {
        for ((k, v) in map) put(k, JSONObject().put("n", v.count).put("t", v.lastPlayedMs))
    }.toString()

    internal fun decode(text: String): Map<String, Entry> {
        val obj = JSONObject(text)
        return obj.keys().asSequence().associateWith { k ->
            val e = obj.getJSONObject(k)
            Entry(e.optInt("n"), e.optLong("t"))
        }
    }

    private fun scheduleWrite() {
        pendingWrite?.cancel()
        pendingWrite = io.launch {
            delay(2_000)
            val f = file ?: return@launch
            runCatching {
                val tmp = File(f.parentFile, "$FILE.tmp")
                tmp.writeText(encode(snapshot()))
                if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
            }
        }
    }
}
