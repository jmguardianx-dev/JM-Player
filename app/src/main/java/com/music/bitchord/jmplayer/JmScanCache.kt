package com.music.bitchord.jmplayer

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The library health scan kept on disk: each file's size, date and tags. The
 * next scan, even after the app was closed, reads again only the files whose
 * size or date changed, so opening Library health is a quick check of dates.
 * Lyrics found next to the files are looked up afresh each time.
 */
internal object JmScanCache {
    private const val FILE = "jm_library_scan.json"
    private const val VERSION = 3 // 2: cover sizes read from the image when the tag says 0 × 0; 3: MP3 tags read

    @Serializable
    private data class Entry(
        val path: String,
        val size: Long,
        val modified: Long,
        val flac: Boolean = false,
        val tags: List<List<String>> = emptyList(),
        val coverW: Int = -1,
        val coverH: Int = -1,
        val rate: Int = 0,
        val bits: Int = 0,
    )

    @Serializable
    private data class Saved(val version: Int = VERSION, val files: List<Entry> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var app: Context? = null
    private var pending: Job? = null

    fun load(context: Context): Map<String, JmLibraryScan.Kept> {
        app = context.applicationContext
        val saved = runCatching { json.decodeFromString(Saved.serializer(), file(context).readText()) }.getOrNull()
            ?.takeIf { it.version == VERSION } ?: return emptyMap()
        return saved.files.associate { e ->
            val info = if (!e.flac) null else JmFlacTags.Info(
                comments = e.tags.mapNotNull { if (it.size == 2) it[0] to it[1] else null },
                cover = if (e.coverW >= 0 && e.coverH >= 0) e.coverW to e.coverH else null,
                rate = e.rate,
                bits = e.bits,
            )
            e.path to JmLibraryScan.Kept(e.size, e.modified, info)
        }
    }

    fun save(context: Context, items: List<JmLibraryScan.Item>) {
        app = context.applicationContext
        val saved = Saved(files = items.map { i ->
            val info = i.info
            Entry(
                path = i.path, size = i.size, modified = i.modified, flac = info != null,
                tags = info?.comments?.map { listOf(it.first, it.second) }.orEmpty(),
                coverW = info?.cover?.first ?: -1, coverH = info?.cover?.second ?: -1,
                rate = info?.rate ?: 0, bits = info?.bits ?: 0,
            )
        })
        runCatching {
            val f = file(context)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(json.encodeToString(Saved.serializer(), saved))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    /** Saves the kept list a moment after an edit, once for a run of edits. */
    fun saveLater() {
        val c = app ?: return
        pending?.cancel()
        pending = scope.launch {
            delay(2_000)
            JmLibraryScan.items.value?.let { save(c, it) }
        }
    }

    private fun file(context: Context) = File(context.filesDir, FILE)
}
