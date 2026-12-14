package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.canvas.normalizeForMatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Library health > Genre check: every album's genres against Apple Music's.
 *
 * Apple Music is the source: one look-up per album (by a song's ISRC when it
 * has one, else artist and title), keeping the genres of the best match
 * without Apple's catch-all "Music". Only when Apple Music has no match are
 * Deezer's album genres and MusicBrainz's genre tags asked for, as
 * suggestions to pick from and merge. What was found is kept on the phone
 * ([FILE]), so a run that stops carries on where it left off; nothing is
 * written to a song until Save on the Genre check page.
 */
object JmGenreCheck {
    @Serializable
    data class Suggestion(val source: String, val genres: List<String>)

    @Serializable
    data class Result(
        /** Apple Music's genres for the album; empty when Apple Music has no match. */
        val apple: List<String> = emptyList(),
        /** Other sources' genres, asked for only when Apple Music has none. */
        val others: List<Suggestion> = emptyList(),
        val checked: Long = 0,
        /** Each song's other tags from Apple Music (year, track and disc number, composer, label, ISRC), by path. */
        val songs: Map<String, Map<String, String>> = emptyMap(),
        /** [VERSION] of the check that made this; older ones (genres only) are checked again. */
        val version: Int = 0,
    )

    /** Tags the fetcher fills when a song has them empty (genre is chosen separately). */
    val FILL_KEYS = listOf("DATE", "TRACKNUMBER", "DISCNUMBER", "COMPOSER", "LABEL", "ISRC")
    const val VERSION = 2

    /** What [r] would fill in [album]'s songs: path to the empty fields Apple Music has a value for. */
    fun fills(album: Album, r: Result?): Map<String, Map<String, String>> {
        r ?: return emptyMap()
        return album.songs.mapNotNull { item ->
            val found = r.songs[item.path].orEmpty().filterKeys { it in FILL_KEYS && item.info?.get(it).isNullOrBlank() }
            if (found.isEmpty()) null else item.path to found
        }.toMap()
    }

    /** One album of the library (or one song with no album tag). */
    data class Album(val key: String, val title: String, val artist: String, val songs: List<JmLibraryScan.Item>) {
        /** The genres the album's songs carry now, most used first. */
        val yours: List<String> get() = songs.flatMap { it.info?.all("GENRE").orEmpty() }
            .groupingBy { it.trim() }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.filter { it.isNotEmpty() }
    }

    data class Progress(val done: Int, val total: Int, val current: String?)

    private const val FILE = "jm_genre_check.json"
    private const val USER_AGENT = "JM-Player/1.4 (personal offline music player)"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val serializer = MapSerializer(String.serializer(), Result.serializer())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var app: Context? = null

    private val _results = MutableStateFlow<Map<String, Result>>(emptyMap())
    val results: StateFlow<Map<String, Result>> = _results.asStateFlow()
    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()

    fun load(context: Context) {
        if (app != null) return
        app = context.applicationContext
        _results.value = runCatching { json.decodeFromString(serializer, File(context.filesDir, FILE).readText()) }.getOrDefault(emptyMap())
    }

    fun albums(items: List<JmLibraryScan.Item>): List<Album> =
        items.groupBy { key(it) }.map { (key, songs) ->
            val first = songs.first()
            Album(key, first.album.ifBlank { first.title }, first.tag("ALBUMARTIST") ?: first.artist, songs)
        }.sortedBy { it.title.lowercase() }

    internal fun key(item: JmLibraryScan.Item): String =
        if (item.album.isBlank()) "song:" + item.path
        else item.album.normalizeForMatch() + "|" + (item.tag("ALBUMARTIST") ?: item.artist).normalizeForMatch()

    /** Same genres, ignoring case and order. */
    fun same(a: List<String>, b: List<String>): Boolean =
        a.map { it.trim().lowercase() }.toSet() == b.map { it.trim().lowercase() }.toSet()

    fun running(): Boolean = job?.isActive == true

    /** Looks up every album in [albums] not checked yet ([again]: all of them). */
    fun run(context: Context, albums: List<Album>, again: Boolean = false) {
        if (running()) return
        load(context)
        val todo = if (again) albums else albums.filter { (_results.value[it.key]?.version ?: 0) < VERSION }
        if (todo.isEmpty()) return
        job = scope.launch {
            todo.forEachIndexed { i, a ->
                if (!isActive || !JmOnline.allowed()) return@forEachIndexed
                _progress.value = Progress(i, todo.size, a.title)
                val r = runCatching { check(a) }.getOrNull() ?: return@forEachIndexed
                _results.value = _results.value + (a.key to r)
                if (i % 10 == 9) save()
            }
            save()
            _progress.value = null
        }
    }

    fun stop() {
        job?.cancel()
        save()
        _progress.value = null
    }

    /**
     * Apple Music first: each song is looked up (its own track and disc number,
     * composer and ISRC; the label once per album), the album's genres taken
     * from its songs. The other sources only when Apple Music has no genre.
     */
    private fun check(a: Album): Result {
        val album = a.title.takeIf { !a.key.startsWith("song:") }
        var label: String? = null
        val songs = LinkedHashMap<String, Map<String, String>>()
        val genreVotes = LinkedHashMap<String, Int>()
        for (item in a.songs) {
            if (job?.isActive == false) break
            val d = runCatching {
                JmGenreFetch.details(item.title, item.artist, album, item.tag("ISRC"), withLabel = label == null)
            }.getOrNull() ?: continue
            d.fields["LABEL"]?.let { if (label == null) label = it }
            d.fields["GENRE"]?.split(JmFlacTags.MULTI)?.forEach { g -> genreVotes[g] = (genreVotes[g] ?: 0) + 1 }
            songs[item.path] = d.fields - "GENRE"
        }
        label?.let { l -> songs.replaceAll { _, f -> if ("LABEL" in f) f else f + ("LABEL" to l) } }
        val apple = genreVotes.entries.sortedByDescending { it.value }.map { it.key }.take(3)
        val song = a.songs.first()
        if (apple.isNotEmpty()) return Result(apple = apple, checked = System.currentTimeMillis(), songs = songs, version = VERSION)
        val term = listOfNotNull(a.artist.takeIf { it.isNotBlank() }, album ?: song.title).joinToString(" ")
        val others = listOfNotNull(
            runCatching { deezer(term, album ?: song.title, a.artist) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { Suggestion("Deezer", it) },
            runCatching { musicBrainz(album ?: song.title, a.artist) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { Suggestion("MusicBrainz", it) },
        )
        return Result(others = others, checked = System.currentTimeMillis(), songs = songs, version = VERSION)
    }

    // ---- Other sources (only when Apple Music has no match) ----

    private fun deezer(term: String, title: String, artist: String): List<String> {
        val body = get("https://api.deezer.com/search/album?q=${URLEncoder.encode(term, "UTF-8")}&limit=10") ?: return emptyList()
        val id = deezerAlbum(body, title, artist) ?: return emptyList()
        val album = get("https://api.deezer.com/album/$id") ?: return emptyList()
        return deezerGenres(album)
    }

    private fun obj(body: String): JsonObject? = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.arr(key: String): List<JsonObject> = (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

    internal fun deezerAlbum(body: String, title: String, artist: String): Long? {
        val want = JmMotionFinder.baseTitle(title)
        return obj(body)?.arr("data")?.firstOrNull { r ->
            JmMotionFinder.baseTitle(r.str("title")) == want &&
                (artist.isBlank() || JmMotionFinder.artistOk((r["artist"] as? JsonObject)?.str("name").orEmpty(), artist))
        }?.str("id")?.toLongOrNull()?.takeIf { it > 0 }
    }

    internal fun deezerGenres(body: String): List<String> =
        (obj(body)?.get("genres") as? JsonObject)?.arr("data").orEmpty().map { it.str("name").trim() }.filter { it.isNotEmpty() }.distinct()

    private fun musicBrainz(title: String, artist: String): List<String> {
        val q = buildString {
            append("releasegroup:\"").append(title.replace("\"", "")).append('"')
            if (artist.isNotBlank()) append(" AND artist:\"").append(artist.replace("\"", "")).append('"')
        }
        val body = get("https://musicbrainz.org/ws/2/release-group/?query=${URLEncoder.encode(q, "UTF-8")}&fmt=json&limit=5") ?: return emptyList()
        return musicBrainzGenres(body, title, artist)
    }

    /** The community's tags on the first matching release group, most voted first (at most 5). */
    internal fun musicBrainzGenres(body: String, title: String, artist: String): List<String> {
        val want = JmMotionFinder.baseTitle(title)
        val g = obj(body)?.arr("release-groups")?.firstOrNull { g ->
            JmMotionFinder.baseTitle(g.str("title")) == want &&
                (artist.isBlank() || JmMotionFinder.artistOk(g.arr("artist-credit").firstOrNull()?.str("name").orEmpty(), artist))
        } ?: return emptyList()
        return g.arr("tags")
            .map { it.str("name").trim() to (it.str("count").toIntOrNull() ?: 0) }
            .filter { it.second > 0 && it.first.isNotEmpty() }
            .sortedByDescending { it.second }
            .map { (name, _) -> name.split(' ').joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } }
            .distinct().take(5)
    }

    private fun get(url: String): String? = runCatching {
        JmNet.check(url, "Genres")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val code = runCatching { conn.responseCode }.getOrElse { JmNet.done(url, "Genres", 0); throw it }
            JmNet.done(url, "Genres", code)
            if (code != 200) null else conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()


    private fun save() {
        val c = app ?: return
        runCatching {
            val f = File(c.filesDir, FILE)
            val tmp = File(c.filesDir, "$FILE.tmp")
            tmp.writeText(json.encodeToString(serializer, _results.value))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }
}
