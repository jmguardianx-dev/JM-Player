package com.music.bitchord.jmplayer

import com.music.bitchord.data.canvas.AppleMusicCanvas
import com.music.bitchord.data.canvas.normalizeForMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Genres, years and track numbers for songs that have none, for Library
 * health's No genre, No year and No track number lists.
 *
 * Looks the song up in Apple Music's catalogue (the song's full tags) and
 * keeps only the one field asked for: by ISRC when the file has one, else by artist and
 * title with the artist as a gate. When the catalogue can't be reached it
 * tries Apple's public iTunes search. A song that isn't found takes the genre
 * or year found for another song on the same album in the same run. A track
 * number is only taken from a match on the song's own album (tagged album
 * name), since it differs between releases. Runs only when
 * Find genres is tapped; nothing is written until the listener saves.
 */
object JmGenreFetch {
    enum class How { ISRC, SEARCH, ALBUM }

    /** What is looked up, the tag it is saved to, and whether album-mates share it. */
    enum class Field(val key: String, val shared: Boolean) { GENRE("GENRE", true), YEAR("DATE", true), TRACK("TRACKNUMBER", false) }

    /** [primary]: the values of the best match alone (its genres), before other matches' are added to [options]. */
    data class Found(val value: String, val options: List<String>, val how: How, val matched: String?, val primary: List<String> = listOf(value))

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile private var stopping = false

    /** Ends a run after the song it is on; what it found so far is kept. */
    fun stop() { stopping = true }

    /**
     * Genres for [items], keyed by path, with the songs that were looked up
     * (fewer than [items] when stopped). Songs with no match are left out of
     * the map. [onStep] reports progress.
     */
    suspend fun findAll(
        field: Field,
        items: List<JmLibraryScan.Item>,
        onStep: (done: Int, total: Int) -> Unit,
    ): Pair<List<JmLibraryScan.Item>, Map<String, Found>> = withContext(Dispatchers.IO) {
        stopping = false
        val out = LinkedHashMap<String, Found>()
        var asked = 0
        for (item in items) {
            if (stopping || !isActive) break
            onStep(asked, items.size)
            find(field, item.title, item.artist, item.album, item.tag("ISRC"))?.let { out[item.path] = it }
            asked++
        }
        onStep(asked, items.size)
        val looked = items.take(asked)
        if (!field.shared) return@withContext looked to out
        // Songs not found take their album-mate's genre or year.
        val byAlbum = looked.filter { it.path in out && it.album.isNotBlank() }
            .groupBy { albumKey(it) }
            .mapValues { (_, songs) -> songs.groupingBy { out.getValue(it.path).value }.eachCount().maxBy { it.value }.key }
        looked.filter { it.path !in out && it.album.isNotBlank() }.forEach { item ->
            byAlbum[albumKey(item)]?.let { out[item.path] = Found(it, listOf(it), How.ALBUM, null) }
        }
        looked to out
    }

    private fun albumKey(item: JmLibraryScan.Item) =
        item.album.normalizeForMatch() + "|" + (item.tag("ALBUMARTIST") ?: item.artist).normalizeForMatch()

    /** One song's [field], or null. Network: call off the main thread. */
    fun find(field: Field, title: String, artist: String, album: String?, isrc: String?): Found? {
        if (title.isBlank()) return null
        if (field == Field.TRACK && album.isNullOrBlank()) return null
        val stores = listOf(AppleMusicCanvas.storefront, "us").distinct()
        for (sf in stores) {
            isrc?.trim()?.takeIf { it.isNotEmpty() }?.let { code ->
                amp("$sf/songs", "filter[isrc]" to code.uppercase(Locale.ROOT))?.let { body ->
                    pickCatalog(body, null, null, album, field)?.let { return it.copy(how = How.ISRC) }
                }
            }
            if (artist.isBlank()) continue
            amp("$sf/search", "term" to "$artist $title", "types" to "songs", "limit" to "15")?.let { body ->
                pickCatalog(body, title, artist, album, field)?.let { return it }
            }
        }
        if (artist.isBlank()) return null
        return itunes("$artist $title")?.let { pickItunes(it, title, artist, album, field) }
    }

    // ---- Every field at once (the tag editor's Fill from Apple Music) ----

    /** Tag values found for one song, by Vorbis name (GENRE may hold several, joined with [JmFlacTags.MULTI]). */
    data class Details(val fields: Map<String, String>, val matched: String?)

    /**
     * Genre, year, track and disc number, composer, ISRC and label for one
     * song from Apple Music's catalogue (by ISRC, else artist and title), the
     * label from the song's album. Falls back to the iTunes search, which has
     * no composer or label.
     */
    fun details(title: String, artist: String, album: String?, isrc: String?, withLabel: Boolean = true): Details? {
        if (title.isBlank()) return null
        val stores = listOf(AppleMusicCanvas.storefront, "us").distinct()
        for (sf in stores) {
            val hit = isrc?.trim()?.takeIf { it.isNotEmpty() }?.let { code ->
                amp("$sf/songs", "filter[isrc]" to code.uppercase(Locale.ROOT))?.let { pickDetails(it, null, null, album) }
            } ?: artist.takeIf { it.isNotBlank() }?.let {
                amp("$sf/search", "term" to "$artist $title", "types" to "songs", "limit" to "15")?.let { pickDetails(it, title, artist, album) }
            }
            if (hit != null) {
                val (fields, id) = hit
                val label = id?.takeIf { withLabel }?.let { amp("$sf/songs/$it", "include" to "albums") }?.let(::labelOf)
                return Details(if (label != null) fields + ("LABEL" to label) else fields, fields["MATCHED"]).let {
                    it.copy(fields = it.fields - "MATCHED")
                }
            }
        }
        if (artist.isBlank()) return null
        return itunes("$artist $title")?.let { pickItunesDetails(it, title, artist, album) }
    }

    /** The best song's fields and its catalogue id (MATCHED holds "artist · album"). */
    internal fun pickDetails(body: String, title: String?, artist: String?, album: String?): Pair<Map<String, String>, String?>? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val data = (root["data"] ?: root["results"]?.jsonObject?.get("songs")?.jsonObject?.get("data"))
            ?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        class Song(val id: String?, val a: JsonObject, val name: String, val artist: String, val album: String)
        val songs = data.mapNotNull { it as? JsonObject }.mapNotNull { o ->
            val a = o["attributes"] as? JsonObject ?: return@mapNotNull null
            Song(o.str("id"), a, a.str("name") ?: return@mapNotNull null, a.str("artistName").orEmpty(), a.str("albumName").orEmpty())
        }
        val want = title?.let(JmMotionFinder::baseTitle)
        val tag = album?.takeIf { it.isNotBlank() }?.let(JmMotionFinder::baseTitle)
        val ok = songs.filter { (want == null || JmMotionFinder.baseTitle(it.name) == want) && (artist == null || JmMotionFinder.artistOk(it.artist, artist)) }
        val best = ok.firstOrNull { tag != null && JmMotionFinder.baseTitle(it.album) == tag }
            ?: ok.firstOrNull { JmMotionFinder.kindOf(it.album, false, false) == JmMotionFinder.Kind.ALBUM }
            ?: ok.firstOrNull() ?: return null
        val a = best.a
        val genres = clean(runCatching { a["genreNames"]!!.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull().orEmpty())
        val fields = buildMap {
            JmFlacTags.multi(genres)?.let { put("GENRE", it) }
            year(a.str("releaseDate"))?.let { put("DATE", it) }
            a.num("trackNumber")?.takeIf { it > 0 }?.let { put("TRACKNUMBER", it.toString()) }
            a.num("discNumber")?.takeIf { it > 0 }?.let { put("DISCNUMBER", it.toString()) }
            a.str("composerName")?.let { put("COMPOSER", it) }
            a.str("isrc")?.let { put("ISRC", it.uppercase(Locale.ROOT)) }
            put("MATCHED", "${best.artist} · ${best.album}".trim(' ', '·'))
        }
        return fields to best.id
    }

    /** The record label of the album in a song-with-albums answer. */
    internal fun labelOf(body: String): String? = runCatching {
        val song = json.parseToJsonElement(body).jsonObject["data"]!!.jsonArray.first().jsonObject
        val album = song["relationships"]!!.jsonObject["albums"]!!.jsonObject["data"]!!.jsonArray.first().jsonObject
        (album["attributes"] as JsonObject).str("recordLabel")
    }.getOrNull()

    internal fun pickItunesDetails(body: String, title: String, artist: String, album: String?): Details? {
        val results = runCatching { json.parseToJsonElement(body).jsonObject["results"]!!.jsonArray }.getOrNull() ?: return null
        val want = JmMotionFinder.baseTitle(title)
        val tag = album?.takeIf { it.isNotBlank() }?.let(JmMotionFinder::baseTitle)
        val ok = results.mapNotNull { it as? JsonObject }.filter { r ->
            JmMotionFinder.baseTitle(r.str("trackName").orEmpty()) == want && JmMotionFinder.artistOk(r.str("artistName").orEmpty(), artist)
        }
        val r = ok.firstOrNull { tag != null && JmMotionFinder.baseTitle(it.str("collectionName").orEmpty()) == tag } ?: ok.firstOrNull() ?: return null
        val fields = buildMap {
            r.str("primaryGenreName")?.takeUnless { it.equals("Music", true) }?.let { put("GENRE", it) }
            year(r.str("releaseDate"))?.let { put("DATE", it) }
            r.num("trackNumber")?.takeIf { it > 0 }?.let { put("TRACKNUMBER", it.toString()) }
            r.num("discNumber")?.takeIf { it > 0 }?.let { put("DISCNUMBER", it.toString()) }
        }
        return Details(fields, "${r.str("artistName").orEmpty()} · ${r.str("collectionName").orEmpty()}".trim(' ', '·'))
    }

    // ---- Parsing (no network; tested) ----

    /**
     * The best song in a catalogue answer (a songs-by-ISRC list, or a search's
     * songs). With [title] and [artist], only the same title by the same
     * artist counts; a song on the tagged album wins over the rest.
     */
    internal fun pickCatalog(body: String, title: String?, artist: String?, album: String?, field: Field = Field.GENRE): Found? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val data = (root["data"] ?: root["results"]?.jsonObject?.get("songs")?.jsonObject?.get("data"))
            ?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null
        val songs = data.mapNotNull { (it as? JsonObject)?.get("attributes") as? JsonObject }.mapNotNull { a ->
            val name = a.str("name") ?: return@mapNotNull null
            val genres = runCatching { a["genreNames"]!!.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull().orEmpty()
            Hit(name, a.str("artistName").orEmpty(), a.str("albumName").orEmpty(), genres, year(a.str("releaseDate")), a.num("trackNumber"))
        }
        return pick(field, songs, title, artist, album)
    }

    /** The same for an iTunes search answer. */
    internal fun pickItunes(body: String, title: String, artist: String, album: String?, field: Field = Field.GENRE): Found? {
        val results = runCatching { json.parseToJsonElement(body).jsonObject["results"]!!.jsonArray }.getOrNull() ?: return null
        val songs = results.mapNotNull { it as? JsonObject }.mapNotNull { r ->
            Hit(
                r.str("trackName") ?: return@mapNotNull null, r.str("artistName").orEmpty(), r.str("collectionName").orEmpty(),
                listOfNotNull(r.str("primaryGenreName")), year(r.str("releaseDate")), r.num("trackNumber"),
            )
        }
        return pick(field, songs, title, artist, album)
    }

    private class Hit(val title: String, val artist: String, val album: String, val genres: List<String>, val year: String?, val track: Int?)

    private fun Hit.values(field: Field): List<String> = when (field) {
        Field.GENRE -> clean(genres)
        Field.YEAR -> listOfNotNull(year)
        Field.TRACK -> listOfNotNull(track?.takeIf { it > 0 }?.toString())
    }

    private fun pick(field: Field, hits: List<Hit>, title: String?, artist: String?, album: String?): Found? {
        val want = title?.let(JmMotionFinder::baseTitle)
        val tag = album?.takeIf { it.isNotBlank() }?.let(JmMotionFinder::baseTitle)
        val sameAlbum = { h: Hit -> tag != null && JmMotionFinder.baseTitle(h.album) == tag }
        val ok = hits.filter { h ->
            h.values(field).isNotEmpty() &&
                (want == null || JmMotionFinder.baseTitle(h.title) == want) &&
                (artist == null || JmMotionFinder.artistOk(h.artist, artist)) &&
                (field != Field.TRACK || sameAlbum(h))
        }
        if (ok.isEmpty()) return null
        val best = ok.firstOrNull(sameAlbum)
            ?: ok.firstOrNull { JmMotionFinder.kindOf(it.album, false, false) == JmMotionFinder.Kind.ALBUM }
            ?: ok.first()
        val options = (best.values(field) + ok.flatMap { it.values(field) }).distinct()
        return Found(options.first(), options, How.SEARCH, "${best.artist} · ${best.album}".trim(' ', '·'), best.values(field))
    }

    /** The year from a release date such as "2019-05-03" or "2019-05-03T07:00:00Z". */
    internal fun year(date: String?): String? = date?.trim()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }

    /** Genre names without Apple's catch-all "Music". */
    internal fun clean(genres: List<String>): List<String> =
        genres.map { it.trim() }.filter { it.isNotEmpty() && !it.equals("Music", ignoreCase = true) }.distinct()

    private fun JsonObject.num(key: String): Int? = runCatching { this[key]?.jsonPrimitive?.contentOrNull?.toIntOrNull() }.getOrNull()

    private fun JsonObject.str(key: String): String? = runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()?.takeIf { it.isNotBlank() }

    // ---- Network ----

    private fun amp(path: String, vararg query: Pair<String, String>): String? = runCatching {
        val url = "${AppleMusicCanvas.jmCatalog}/$path".toHttpUrl().newBuilder().apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build().toString()
        AppleMusicCanvas.jmGet(url)
    }.getOrNull()

    private fun itunes(term: String): String? = runCatching {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term).addQueryParameter("entity", "song").addQueryParameter("limit", "15")
            .build().toString()
        JmNet.check(url, "Tags online")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            val code = runCatching { conn.responseCode }.getOrElse { JmNet.done(url, "Tags online", 0); throw it }
            JmNet.done(url, "Tags online", code)
            if (code != 200) null else conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
