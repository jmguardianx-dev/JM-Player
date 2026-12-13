package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.stats.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One-tap backup (SCOPE.md, Backup and export): everything JM Player knows, in
 * one `.zip` that opens on any computer. Nothing in it is encrypted.
 *
 * - `bitchord.json`: BitChord's own backup (its settings and Replay listening)
 * - `playlists/<name>.m3u8`: every playlist, readable by other players
 * - `playlists.json`: the same playlists with titles and ids, for restoring
 * - `queues/`: the saved queues as JM Player keeps them
 * - `play_counts.json`: how often each song was played, and when last
 * - `jm_settings.json`: JM Player's own settings
 *
 * Restoring maps every playlist entry back to a file on this phone with the
 * M3U matcher ([JmM3u]), so a backup from another phone or after files moved
 * still lands on the right songs. A weekly automatic backup overwrites one
 * file in a chosen folder.
 */
object JmBackup {
    private const val PREFS = "jm_backup"
    private const val KEY_FOLDER = "auto_folder"
    private const val KEY_LAST = "auto_last"
    private const val AUTO_NAME = "JMPlayer-backup.zip"
    private const val WORK = "jm_weekly_backup"

    private val _autoFolder = MutableStateFlow<String?>(null)
    /** The folder the weekly backup goes to, or null when it's off. */
    val autoFolder: StateFlow<String?> = _autoFolder.asStateFlow()
    private val _lastAuto = MutableStateFlow(0L)
    val lastAuto: StateFlow<Long> = _lastAuto.asStateFlow()

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _autoFolder.value = p.getString(KEY_FOLDER, null)
        _lastAuto.value = p.getLong(KEY_LAST, 0L)
    }

    fun suggestedName(): String = "JMPlayer-backup-${LocalDate.now()}.zip"

    // ---- Writing ----

    suspend fun exportTo(context: Context, target: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(target, "wt")?.use { write(context, it) }
                ?: error("Couldn't open that file")
        }
    }

    suspend fun write(context: Context, out: OutputStream) = withContext(Dispatchers.IO) {
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
            fun put(name: String, text: String) = put(name, text.toByteArray(Charsets.UTF_8))

            put("README.txt", "JM Player ${BuildConfig.VERSION_NAME} backup.\n" +
                "playlists/ holds every playlist as .m3u8 for other players. The .json files are\n" +
                "JM Player's own records, readable in any text editor. Restore it from Settings.\n")
            put("bitchord.json", ByteArrayOutputStream().also { Backup.writeTo(it, pretty = true) }.toByteArray())

            val playlists = OfflinePlaylists.playlists.value
            val used = HashSet<String>()
            for (p in playlists) {
                if (p.songs.isEmpty()) continue
                var name = JmPlaylistIo.fileName(p.title)
                var n = 2
                while (!used.add(name.lowercase())) name = JmPlaylistIo.fileName("${p.title} $n").also { n++ }
                put("playlists/$name", JmM3u.write(p.songs))
            }
            put("playlists.json", JSONArray().apply {
                for (p in playlists) put(JSONObject().put("id", p.id).put("title", p.title).put("songs", JSONArray().apply {
                    for (s in p.songs) put(JSONObject()
                        .put("path", s.localPath ?: "").put("title", s.title).put("artist", s.artist)
                        .put("seconds", JmM3u.seconds(s.durationText) ?: -1))
                }))
            }.toString(2))

            File(context.filesDir, "jm_queues").listFiles()?.filter { it.isFile }?.forEach { f ->
                put("queues/${f.name}", f.readBytes())
            }
            // Lyrics fetched online and kept on the phone (word-by-word ones work offline from here).
            File(context.filesDir, "jm_lyrics").listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { f ->
                put("lyrics/${f.name}", f.readBytes())
            }
            // Which saved motion-art clip belongs to which album or song (the clips stay in JM Player/Cache/Motion art).
            JmMotionArt.indexFile(context).takeIf { it.isFile }?.let { put("motion_art.json", it.readBytes()) }
            // Songs marked "Lyrics not needed" in Library health.
            JmNoLyrics.file(context).takeIf { it.isFile }?.let { put("no_lyrics.json", it.readBytes()) }
            put("play_counts.json", JmPlayCounts.encode(JmPlayCounts.snapshot()))
            put("jm_settings.json", jmSettings(context).toString(2))
        }
    }

    // ---- Restoring ----

    data class Restored(val playlists: Int, val songsFound: Int, val songsMissing: Int, val months: Int = 0, val parts: Int = 0)

    /** What a backup can bring back; the listener ticks which (see [JmImportDialog]). */
    enum class Part { LISTENING, PLAYLISTS, QUEUES, PLAY_COUNTS, PINS, SETTINGS, LYRICS }

    /** Settings that are about playlists and the Library's order, offered on their own. */
    private val PIN_KEYS = setOf("pinned_playlists", "library_sort")
    private val PIN_PREFS = setOf("jm_folder_view")
    private val PLAYLIST_PREFS = setOf("jm_rule_playlists", "jm_auto_playlists")

    /** A backup read and checked, nothing applied yet. [counts] holds what is in it, by part. */
    class Opened internal constructor(
        internal val entries: Map<String, ByteArray>,
        internal val bitchord: Backup.BackupFile?,
        val counts: Map<Part, Int>,
    )

    /** Opens a JM Player `.zip` backup or a BitChord `.json` export, whichever [source] is. */
    suspend fun open(context: Context, source: Uri): Result<Opened> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(source)?.use { it.readBytes() } ?: error("Couldn't open that file")
            val zip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
            val entries = HashMap<String, ByteArray>()
            if (zip) {
                // Read whole first: nothing is changed until the file is known to be ours.
                ZipInputStream(bytes.inputStream()).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (!e.isDirectory) entries[e.name] = z.readBytes()
                    }
                }
                require("playlists.json" in entries || "bitchord.json" in entries) { "That isn't a JM Player backup" }
            }
            val bitchord = (if (zip) entries["bitchord.json"] else bytes)?.let { Backup.jmParse(it.inputStream()) }
            val jm = entries["jm_settings.json"]?.let { JSONObject(String(it, Charsets.UTF_8)) }
            val jmNames = jm?.keys()?.asSequence()?.toList().orEmpty()
            val counts = LinkedHashMap<Part, Int>()
            bitchord?.listening?.size?.takeIf { it > 0 }?.let { counts[Part.LISTENING] = it }
            entries["playlists.json"]?.let { JSONArray(String(it, Charsets.UTF_8)).length() }
                ?.let { n -> counts[Part.PLAYLISTS] = n }
            entries.keys.count { it.startsWith("queues/") }.takeIf { it > 0 }?.let { counts[Part.QUEUES] = it }
            entries["play_counts.json"]?.let { JmPlayCounts.decode(String(it, Charsets.UTF_8)).size }?.takeIf { it > 0 }
                ?.let { counts[Part.PLAY_COUNTS] = it }
            val pins = bitchord?.settings?.keys.orEmpty().count { it in PIN_KEYS } + jmNames.count { it in PIN_PREFS }
            if (pins > 0) counts[Part.PINS] = pins
            val other = bitchord?.settings?.keys.orEmpty().count { it !in PIN_KEYS } +
                jmNames.count { it.startsWith("jm_") && it != PREFS && it !in PIN_PREFS && it !in PLAYLIST_PREFS }
            if (other > 0) counts[Part.SETTINGS] = other
            (entries.keys.count { it.startsWith("lyrics/") && it.endsWith(".json") } + (if ("motion_art.json" in entries) 1 else 0)).takeIf { it > 0 }?.let { counts[Part.LYRICS] = it }
            Opened(entries, bitchord, counts)
        }
    }

    /** Brings back the [parts] of [opened] that were ticked; everything else on the phone stays as it is. */
    suspend fun restore(context: Context, opened: Opened, parts: Set<Part>): Restored = withContext(Dispatchers.IO) {
        val entries = opened.entries
        var months = 0
        opened.bitchord?.let { file ->
            val settings = Part.SETTINGS in parts
            val pins = Part.PINS in parts
            if (Part.LISTENING in parts || settings || pins) {
                months = Backup.jmApply(file, listening = Part.LISTENING in parts) { key ->
                    if (key in PIN_KEYS) pins else settings
                }.months
            }
        }
        if (Part.PLAY_COUNTS in parts) {
            entries["play_counts.json"]?.let { JmPlayCounts.merge(JmPlayCounts.decode(String(it, Charsets.UTF_8))) }
        }
        entries["jm_settings.json"]?.let { bytes ->
            restoreJmSettings(context, JSONObject(String(bytes, Charsets.UTF_8))) { name ->
                when (name) {
                    in PIN_PREFS -> Part.PINS in parts
                    in PLAYLIST_PREFS -> Part.PLAYLISTS in parts
                    else -> Part.SETTINGS in parts
                }
            }
        }
        if (Part.QUEUES in parts) {
            val queues = File(context.filesDir, "jm_queues").apply { mkdirs() }
            for ((name, bytes) in entries) {
                if (!name.startsWith("queues/")) continue
                val file = File(queues, name.removePrefix("queues/").substringAfterLast('/'))
                File(queues, file.name + ".tmp").apply { writeBytes(bytes); renameTo(file) }
            }
        }
        if (Part.LYRICS in parts) {
            val lyrics = File(context.filesDir, "jm_lyrics").apply { mkdirs() }
            var anyLyrics = false
            for ((name, bytes) in entries) {
                if (!name.startsWith("lyrics/") || !name.endsWith(".json")) continue
                val file = File(lyrics, name.substringAfterLast('/'))
                if (file.exists()) continue
                File(lyrics, file.name + ".tmp").apply { writeBytes(bytes); renameTo(file) }
                anyLyrics = true
            }
            if (anyLyrics) JmLyricsStore.init(context)
            // The motion-art index travels with the kept lyrics: both are what was fetched online.
            entries["motion_art.json"]?.let { bytes ->
                val f = JmMotionArt.indexFile(context)
                File(f.parentFile, f.name + ".tmp").apply { writeBytes(bytes); renameTo(f) }
                JmMotionArt.reload(context)
            }
            entries["no_lyrics.json"]?.let { bytes ->
                runCatching {
                    val a = org.json.JSONArray(String(bytes, Charsets.UTF_8))
                    JmNoLyrics.mark(context, (0 until a.length()).map { a.getString(it) }, true)
                }
            }
        }
        val playlists = if (Part.PLAYLISTS in parts) restorePlaylists(context, entries) else Restored(0, 0, 0)
        playlists.copy(months = months, parts = parts.size)
    }

    private suspend fun restorePlaylists(context: Context, entries: Map<String, ByteArray>): Restored {
        var found = 0
        var missing = 0
        var count = 0
        entries["playlists.json"]?.let { bytes ->
            JmLocalLibrary.invalidate()
            val library = JmLocalLibrary.songs(context)
            val list = JSONArray(String(bytes, Charsets.UTF_8))
            for (i in 0 until list.length()) {
                val p = list.getJSONObject(i)
                val songs = p.getJSONArray("songs")
                val wanted = (0 until songs.length()).map { j ->
                    val s = songs.getJSONObject(j)
                    JmM3u.Entry(
                        path = s.optString("path"),
                        title = s.optString("title").ifBlank { null },
                        artist = s.optString("artist").ifBlank { null },
                        seconds = s.optInt("seconds", -1).takeIf { it > 0 },
                    )
                }
                val report = JmM3u.match(wanted, library)
                found += report.matched.size
                missing += report.unsure.size + report.missing.size
                OfflinePlaylists.jmPut(p.getString("id"), p.getString("title"), report.matched.map { it.song })
                count++
            }
        }
        return Restored(count, found, missing)
    }

    // ---- JM Player's own settings ----

    /** Every `jm_*` preferences file, each value with its type. */
    private fun jmSettings(context: Context): JSONObject {
        val dir = File(context.applicationInfo.dataDir, "shared_prefs")
        val out = JSONObject()
        dir.listFiles()?.map { it.name.removeSuffix(".xml") }
            ?.filter { it.startsWith("jm_") && it != PREFS }
            ?.forEach { name ->
                val values = JSONObject()
                for ((k, v) in context.getSharedPreferences(name, Context.MODE_PRIVATE).all) {
                    val typed = when (v) {
                        is Boolean -> JSONObject().put("t", "b").put("v", v)
                        is Int -> JSONObject().put("t", "i").put("v", v)
                        is Long -> JSONObject().put("t", "l").put("v", v)
                        is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                        is String -> JSONObject().put("t", "s").put("v", v)
                        is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                        else -> null
                    } ?: continue
                    values.put(k, typed)
                }
                out.put(name, values)
            }
        return out
    }

    private fun restoreJmSettings(context: Context, all: JSONObject, take: (String) -> Boolean) {
        for (name in all.keys()) {
            if (!name.startsWith("jm_") || name == PREFS || !take(name)) continue
            val values = all.getJSONObject(name)
            val edit = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            for (k in values.keys()) {
                val e = values.getJSONObject(k)
                when (e.optString("t")) {
                    "b" -> edit.putBoolean(k, e.getBoolean("v"))
                    "i" -> edit.putInt(k, e.getInt("v"))
                    "l" -> edit.putLong(k, e.getLong("v"))
                    "f" -> edit.putFloat(k, e.getDouble("v").toFloat())
                    "s" -> edit.putString(k, e.getString("v"))
                    "ss" -> edit.putStringSet(k, e.getJSONArray("v").let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } })
                }
            }
            edit.commit()
        }
    }

    // ---- Weekly backup ----

    /** Turns the weekly backup on into [treeUri], or off with null. */
    fun setAutoFolder(context: Context, treeUri: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_FOLDER, treeUri).apply()
        _autoFolder.value = treeUri
        val work = WorkManager.getInstance(context)
        if (treeUri == null) {
            work.cancelUniqueWork(WORK)
        } else {
            work.enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<Weekly>(7, TimeUnit.DAYS).build(),
            )
        }
    }

    /** Writes the weekly backup now, over the last one. */
    suspend fun runAuto(context: Context): Boolean = withContext(Dispatchers.IO) {
        val tree = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FOLDER, null)?.let(Uri::parse)
            ?: return@withContext false
        runCatching {
            val resolver = context.contentResolver
            val treeId = DocumentsContract.getTreeDocumentId(tree)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
            val existing = resolver.query(
                DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId),
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null,
            )?.use { c ->
                var hit: Uri? = null
                while (c.moveToNext()) if (c.getString(1) == AUTO_NAME) hit = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                hit
            }
            val target = existing ?: DocumentsContract.createDocument(resolver, parent, "application/zip", AUTO_NAME)
                ?: error("Couldn't create the backup file")
            resolver.openOutputStream(target, "wt")?.use { write(context, it) } ?: error("Couldn't open the backup file")
            val now = System.currentTimeMillis()
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_LAST, now).apply()
            _lastAuto.value = now
        }.isSuccess
    }

    class Weekly(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result = if (runAuto(applicationContext)) Result.success() else Result.retry()
    }
}
