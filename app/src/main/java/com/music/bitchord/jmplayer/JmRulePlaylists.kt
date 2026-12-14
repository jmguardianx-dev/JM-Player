package com.music.bitchord.jmplayer

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Rule playlists (SCOPE.md, Auto-mapping playlists): a playlist made from
 * rules over tags, such as genre Malayalam by K. J. Yesudas, or anything
 * under 100 BPM. Folder and year rules from before 1.4.5 still work but
 * can't be set any more. Every rule given must hold; blank ones are
 * ignored. The playlist is rebuilt when the app starts and on every Library
 * refresh, so new songs that fit join on their own.
 *
 * The rules live in the `jm_rule_playlists` preferences, so they go into the
 * backup with the other JM settings. Deleting the playlist deletes its rule.
 */
object JmRulePlaylists {
    const val PREFIX = "rule_"
    private const val PREFS = "jm_rule_playlists"
    private const val KEY = "rules"

    data class Rule(
        val id: String,
        val title: String,
        /** Part of the folder path, e.g. "Music/Phonk". */
        val folder: String = "",
        /** One genre, or several separated by commas: any of them. */
        val genre: String = "",
        /** Part of the artist credit (rules from before 1.4.5). */
        val artist: String = "",
        /** Artists picked from the library: a song credited to any of them (alone or jointly). */
        val artists: List<String> = emptyList(),
        /** BPM above this (from the file's BPM tag). */
        val bpmFrom: Int? = null,
        /** BPM below this; with [bpmFrom], a range that takes both ends. */
        val bpmTo: Int? = null,
        val yearFrom: Int? = null,
        val yearTo: Int? = null,
        /** Built at least once, so a missing playlist means the listener deleted it. */
        val built: Boolean = false,
    )

    data class Tags(val genre: String?, val year: Int?, val bpm: Double? = null)

    private val _rules = MutableStateFlow<List<Rule>>(emptyList())
    val rules: StateFlow<List<Rule>> = _rules.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var app: Context? = null

    fun init(context: Context) {
        app = context.applicationContext
        _rules.value = decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
    }

    fun isRule(id: String) = id.startsWith(PREFIX)

    /** Adds [rule], or replaces the one with its id, and builds its playlist. */
    fun save(context: Context, rule: Rule) {
        val list = _rules.value.filterNot { it.id == rule.id } + rule.copy(built = false)
        store(context, list)
        refresh(context)
    }

    fun delete(context: Context, id: String) {
        store(context, _rules.value.filterNot { it.id == id })
        OfflinePlaylists.jmDrop(setOf(id))
    }

    fun newId() = PREFIX + System.currentTimeMillis()

    /** Rebuilds every rule playlist in the background. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { rebuild(app) } }
    }

    private suspend fun rebuild(context: Context): Unit = lock.withLock {
        // Settings restored from a backup change the stored rules under us.
        _rules.value = decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
        val rules = _rules.value
        if (rules.isEmpty()) return
        val songs = JmLocalLibrary.songs(context)
        if (songs.isEmpty()) return
        val present = OfflinePlaylists.playlists.value.mapTo(HashSet()) { it.id }
        val kept = rules.filterNot { it.built && it.id !in present }
        val tags = tags(context, withBpm = kept.any { it.bpmFrom != null || it.bpmTo != null }, songs = songs)
        for (rule in kept) OfflinePlaylists.jmPut(rule.id, rule.title, build(rule, songs, tags))
        store(context, kept.map { it.copy(built = true) })
    }

    internal fun build(rule: Rule, songs: List<Song>, tags: Map<String, Tags>): List<Song> {
        val known = if (rule.artists.isEmpty()) emptySet() else JmArtistSplit.known(songs)
        return songs.filter { matches(rule, it, tags[it.localPath], known) }
            .sortedWith(compareBy({ it.localPath?.substringBeforeLast('/')?.lowercase(Locale.ROOT) }, { it.title.lowercase(Locale.ROOT) }))
    }

    /** The genres in [tags] (each part of a multi-genre tag) and the artists of [songs], for the pickers. */
    internal fun options(songs: List<Song>, tags: Collection<Tags>): Pair<List<String>, List<String>> {
        val genres = tags.flatMap { t -> t.genre?.split(';', '/', ',').orEmpty().map { it.trim() } }
            .filter { it.isNotEmpty() }.groupBy { it.lowercase(Locale.ROOT) }
            .map { (_, all) -> all.groupingBy { it }.eachCount().maxBy { it.value }.key }
        val artists = JmArtistSplit.groups(songs).map { it.first }
        val order = compareBy<String> { it.lowercase(Locale.ROOT) }
        return genres.sortedWith(order) to artists.sortedWith(order)
    }

    /** [options] read from the phone. */
    suspend fun options(context: Context): Pair<List<String>, List<String>> =
        options(JmLocalLibrary.songs(context), tags(context, withBpm = false, songs = emptyList()).values)

    internal fun matches(rule: Rule, song: Song, tags: Tags?, known: Set<String> = emptySet()): Boolean {
        val path = song.localPath ?: return false
        if (rule.folder.isNotBlank()) {
            val dir = path.substringBeforeLast('/').lowercase(Locale.ROOT) + "/"
            val want = rule.folder.trim().trim('/').lowercase(Locale.ROOT)
            if ("/$want/" !in "/${dir.trimStart('/')}") return false
        }
        if (rule.artist.isNotBlank() && !song.artist.contains(rule.artist.trim(), ignoreCase = true)) return false
        if (rule.artists.isNotEmpty() && rule.artists.none { JmArtistSplit.credits(song, it, known) }) return false
        if (rule.genre.isNotBlank()) {
            val wanted = rule.genre.split(',').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
            val have = tags?.genre?.split(';', '/', ',')?.map { it.trim().lowercase(Locale.ROOT) }.orEmpty()
            if (wanted.none { it in have }) return false
        }
        if (rule.yearFrom != null || rule.yearTo != null) {
            val year = tags?.year ?: return false
            if (rule.yearFrom != null && year < rule.yearFrom) return false
            if (rule.yearTo != null && year > rule.yearTo) return false
        }
        if (rule.bpmFrom != null || rule.bpmTo != null) {
            val bpm = tags?.bpm ?: return false
            when {
                rule.bpmFrom != null && rule.bpmTo != null -> if (bpm < rule.bpmFrom || bpm > rule.bpmTo) return false
                rule.bpmFrom != null -> if (bpm <= rule.bpmFrom) return false
                rule.bpmTo != null -> if (bpm >= rule.bpmTo) return false
            }
        }
        return true
    }

    private val BPM = Regex("^[0-9]+(?:[.,][0-9]+)?")

    /** A BPM tag as a number ("128", "127.9", "128 BPM"); null when absent or 0. */
    internal fun bpmOf(text: String?): Double? =
        text?.trim()?.let { BPM.find(it)?.value }?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }

    /** Each song's BPM tag: from the Library health scan when the file hasn't changed, else read from the file. */
    private fun bpms(context: Context, songs: List<Song>): Map<String, Double> {
        val kept = runCatching { JmScanCache.load(context) }.getOrDefault(emptyMap())
        val out = HashMap<String, Double>()
        for (song in songs) {
            val path = song.localPath ?: continue
            if (!JmFlacTags.taggable(path)) continue
            val file = java.io.File(path)
            val k = kept[path]
            val info = if (k?.info != null && k.size == file.length() && k.modified == file.lastModified()) k.info
                else runCatching { JmFlacTags.info(file) }.getOrNull()
            bpmOf(info?.get("BPM"))?.let { out[path] = it }
        }
        return out
    }

    /** File path to genre and year, from Android's media library, and BPM from the files when [withBpm]. */
    private fun tags(context: Context, withBpm: Boolean, songs: List<Song>): Map<String, Tags> {
        val out = HashMap<String, Tags>()
        val genre = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val columns = buildList {
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.YEAR)
            if (genre) add(MediaStore.Audio.Media.GENRE)
        }.toTypedArray()
        runCatching {
            context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    val year = c.getInt(1).takeIf { it > 0 }
                    val g = if (genre) c.getString(2)?.takeIf { it.isNotBlank() } else null
                    out[path] = Tags(g, year)
                }
            }
        }
        if (withBpm) for ((path, bpm) in bpms(context, songs)) out[path] = (out[path] ?: Tags(null, null)).copy(bpm = bpm)
        return out
    }

    private fun store(context: Context, list: List<Rule>) {
        _rules.value = list
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, encode(list)).apply()
    }

    internal fun encode(list: List<Rule>): String = JSONArray().apply {
        for (r in list) put(JSONObject()
            .put("id", r.id).put("title", r.title).put("folder", r.folder).put("genre", r.genre).put("artist", r.artist)
            .put("yearFrom", r.yearFrom ?: JSONObject.NULL).put("yearTo", r.yearTo ?: JSONObject.NULL).put("built", r.built)
            .put("artists", JSONArray(r.artists)).put("bpmFrom", r.bpmFrom ?: JSONObject.NULL).put("bpmTo", r.bpmTo ?: JSONObject.NULL))
    }.toString()

    internal fun decode(text: String?): List<Rule> = runCatching {
        val a = JSONArray(text ?: return emptyList())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Rule(
                id = o.getString("id"), title = o.getString("title"),
                folder = o.optString("folder"), genre = o.optString("genre"), artist = o.optString("artist"),
                yearFrom = if (o.isNull("yearFrom")) null else o.optInt("yearFrom"),
                yearTo = if (o.isNull("yearTo")) null else o.optInt("yearTo"),
                built = o.optBoolean("built"),
                artists = o.optJSONArray("artists")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
                bpmFrom = if (o.isNull("bpmFrom")) null else o.optInt("bpmFrom"),
                bpmTo = if (o.isNull("bpmTo")) null else o.optInt("bpmTo"),
            )
        }
    }.getOrDefault(emptyList())
}
