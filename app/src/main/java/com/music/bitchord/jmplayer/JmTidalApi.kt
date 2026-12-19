package com.music.bitchord.jmplayer

import android.content.Context
import android.util.Base64
import com.music.bitchord.data.Http
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.TidalCanvas
import com.music.bitchord.data.canvas.normalizeForMatch
import com.music.bitchord.data.canvas.splitArtists
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

/**
 * Tidal's official API (openapi.tidal.com v2) with the owner's own app keys.
 *
 * In December 2026 Tidal stopped answering the token its embed player ships
 * ("Invalid token" on every v1 endpoint), so motion art from Tidal needs keys
 * of one's own: a free app made at developer.tidal.com gives a Client ID and
 * Client Secret, and with those Tidal hands out a catalogue token (no user
 * sign-in). An album's animated cover is its `coverArt` artwork whose
 * `mediaType` is VIDEO, with mp4 files in several sizes.
 *
 * The keys live in `tidal_keys` (not a `jm_` file, so JmBackup leaves them out;
 * Android's own backup excludes it too) and never leave the phone except to
 * auth.tidal.com.
 */
object JmTidalApi {
    private const val PREFS = "tidal_keys"
    private const val AUTH = "https://auth.tidal.com/v1/oauth2/token"
    private const val API = "https://openapi.tidal.com/v2"

    /** Why nothing came back. */
    enum class Fail { NO_KEYS, OFFLINE, BAD_KEYS, UNREACHABLE }

    data class Album(
        val id: String,
        val title: String,
        val artists: List<String>,
        val year: String?,
        val tracks: Int,
        val still: String?,
        val video: String?,
    )

    data class Track(val id: String, val title: String, val artists: List<String>, val album: Album)

    data class Answer<T>(val items: List<T>, val fail: Fail? = null, val code: Int? = null)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile private var clientId: String? = null
    @Volatile private var clientSecret: String? = null
    @Volatile private var token: String? = null
    @Volatile private var tokenUntil = 0L

    private val _keys = MutableStateFlow<String?>(null)
    /** The Client ID when keys are set (for the settings row), else null. */
    val keys: StateFlow<String?> = _keys.asStateFlow()

    fun hasKeys(): Boolean = !clientId.isNullOrBlank() && !clientSecret.isNullOrBlank()

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        clientId = p.getString("id", null)
        clientSecret = p.getString("secret", null)
        _keys.value = clientId.takeIf { hasKeys() }
    }

    fun save(context: Context, id: String, secret: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("id", id.trim()).putString("secret", secret.trim()).apply()
        token = null
        init(context)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        token = null
        init(context)
    }

    /** Asks Tidal for a token with the keys now set: null when accepted, else why not. */
    fun check(): Answer<Nothing>? {
        if (!JmOnline.allowed()) return Answer(emptyList(), Fail.OFFLINE)
        synchronized(this) { token = null }
        return token().second
    }

    // ---- token ----

    /** A catalogue token, or the reason there is none. */
    @Synchronized
    private fun token(): Pair<String?, Answer<Nothing>?> {
        val id = clientId; val secret = clientSecret
        if (id.isNullOrBlank() || secret.isNullOrBlank()) return null to Answer(emptyList(), Fail.NO_KEYS)
        token?.takeIf { System.currentTimeMillis() < tokenUntil }?.let { return it to null }
        val basic = Base64.encodeToString("$id:$secret".toByteArray(), Base64.NO_WRAP)
        val request = Request.Builder().url(AUTH)
            .header("Authorization", "Basic $basic")
            .post(FormBody.Builder().add("grant_type", "client_credentials").build())
            .build()
        val (code, body) = runCatching {
            Http.client.newCall(request).execute().use { it.code to it.body?.string() }
        }.getOrDefault(-1 to null)
        if (code !in 200..299 || body == null) {
            return null to Answer(emptyList(), if (code == 400 || code == 401) Fail.BAD_KEYS else Fail.UNREACHABLE, code)
        }
        val o = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val t = o?.str("access_token") ?: return null to Answer(emptyList(), Fail.UNREACHABLE, code)
        val life = (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600L
        token = t
        tokenUntil = System.currentTimeMillis() + (life - 60).coerceAtLeast(60) * 1000
        return t to null
    }

    /** GET on the v2 API: the JSON:API document, or the failure. Retries once with a new token on 401. */
    private fun get(url: String): Pair<JsonObject?, Answer<Nothing>?> {
        if (!JmOnline.allowed()) return null to Answer(emptyList(), Fail.OFFLINE)
        repeat(2) { attempt ->
            val (t, fail) = token()
            if (t == null) return null to fail
            val request = Request.Builder().url(url)
                .header("Authorization", "Bearer $t")
                .header("Accept", "application/vnd.api+json")
                .build()
            val (code, body) = runCatching {
                Http.client.newCall(request).execute().use { it.code to it.body?.string() }
            }.getOrDefault(-1 to null)
            if (code == 401 && attempt == 0) { token = null; return@repeat }
            if (code == 404) return JsonObject(emptyMap()) to null
            if (code !in 200..299 || body == null) return null to Answer(emptyList(), Fail.UNREACHABLE, code)
            return runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?.let { it to null } ?: (null to Answer(emptyList(), Fail.UNREACHABLE, code))
        }
        return null to Answer(emptyList(), Fail.BAD_KEYS, 401)
    }

    // ---- search ----

    private fun searchUrl(query: String, country: String, include: String): String =
        API.toHttpUrl().newBuilder()
            .addPathSegment("searchResults")
            .addQueryParameter("filter[query]", query) // was a path id until December 2026 ("Invalid resource ID" now)
            .addQueryParameter("countryCode", country)
            .addQueryParameter("include", include)
            .build().toString()

    private fun albumUrl(id: String, country: String): String =
        API.toHttpUrl().newBuilder()
            .addPathSegment("albums").addPathSegment(id)
            .addQueryParameter("countryCode", country)
            .addQueryParameter("include", "coverArt,artists")
            .build().toString()

    /** Albums for [query], best first, each with its covers (one call; [limit] albums at most). */
    fun searchAlbums(query: String, limit: Int = 8): Answer<Album> {
        var last: Answer<Album>? = null
        for (country in TidalCanvas.jmCountries) {
            val (doc, fail) = get(searchUrl(query, country, "albums,albums.coverArt,albums.artists"))
            if (doc == null) { last = Answer(emptyList(), fail?.fail, fail?.code); if (fail?.fail != Fail.UNREACHABLE) return last; continue }
            val included = included(doc)
            val albums = linkIds(first(doc), "albums").take(limit).mapNotNull { albumIn(it, included, country) }
            if (albums.isNotEmpty()) return Answer(albums)
            last = Answer(emptyList())
        }
        return last ?: Answer(emptyList())
    }

    /** Tracks for [query], each with its album and that album's covers (one call). */
    fun searchTracks(query: String, limit: Int = 8): Answer<Track> {
        var last: Answer<Track>? = null
        for (country in TidalCanvas.jmCountries) {
            val (doc, fail) = get(searchUrl(query, country, "tracks,tracks.artists,tracks.albums,tracks.albums.coverArt,tracks.albums.artists"))
            if (doc == null) { last = Answer(emptyList(), fail?.fail, fail?.code); if (fail?.fail != Fail.UNREACHABLE) return last; continue }
            val included = included(doc)
            val albumCache = HashMap<String, Album?>()
            val tracks = linkIds(first(doc), "tracks").take(limit).mapNotNull { tid ->
                val t = included["tracks" to tid] ?: return@mapNotNull null
                val title = t.attr("title") ?: return@mapNotNull null
                val artists = linkIds(t, "artists").mapNotNull { included["artists" to it]?.attr("name") }
                val aid = linkIds(t, "albums").firstOrNull() ?: return@mapNotNull null
                val album = albumCache.getOrPut(aid) { albumIn(aid, included, country) } ?: return@mapNotNull null
                Track(tid, title, artists.ifEmpty { album.artists }, album)
            }
            if (tracks.isNotEmpty()) return Answer(tracks)
            last = Answer(emptyList())
        }
        return last ?: Answer(emptyList())
    }

    /**
     * An album from a search answer's `included`; asked for on its own when the
     * answer left its artwork out (Tidal trims big includes).
     */
    private fun albumIn(id: String, included: Map<Pair<String, String>, JsonObject>, country: String): Album? {
        val res = included["albums" to id] ?: return album(id, country)
        val art = linkIds(res, "coverArt")
        if (art.any { ("artworks" to it) !in included }) return album(id, country)
        return albumFrom(res, included)
    }

    /** One album with its artists, still cover and animated cover. */
    fun album(id: String, country: String): Album? {
        val (doc, _) = get(albumUrl(id, country))
        return parseAlbum(doc ?: return null, id)
    }

    /** An album document (with coverArt and artists included) as an [Album]. */
    @Suppress("UNUSED_PARAMETER")
    internal fun parseAlbum(doc: JsonObject, id: String): Album? =
        (doc["data"] as? JsonObject)?.let { albumFrom(it, included(doc)) }

    /** An album resource, its artists and covers looked up in [included]. */
    internal fun albumFrom(data: JsonObject, included: Map<Pair<String, String>, JsonObject>): Album? {
        val id = data.str("id") ?: return null
        val a = data["attributes"] as? JsonObject ?: return null
        val title = a.str("title") ?: return null
        val artists = linkIds(data, "artists").mapNotNull { included["artists" to it]?.attr("name") }
        var still: String? = null
        var video: String? = null
        for (aw in linkIds(data, "coverArt").mapNotNull { included["artworks" to it] }) {
            val attrs = aw["attributes"] as? JsonObject ?: continue
            val files = (attrs["files"] as? JsonArray).orEmpty().mapNotNull { f ->
                val o = f as? JsonObject ?: return@mapNotNull null
                val href = o.str("href") ?: return@mapNotNull null
                val w = ((o["meta"] as? JsonObject)?.get("width") as? JsonPrimitive)?.intOrNull ?: 0
                href to w
            }
            if (files.isEmpty()) continue
            if (attrs.str("mediaType") == "VIDEO" || files.all { it.first.substringBefore('?').endsWith(".mp4") }) {
                // The biggest clip, up to 1280 px (what the old v1 cover was).
                video = (files.filter { it.second in 1..1280 }.maxByOrNull { it.second } ?: files.maxByOrNull { it.second })?.first
            } else if (still == null) {
                still = (files.filter { it.second >= 600 }.minByOrNull { it.second } ?: files.maxByOrNull { it.second })?.first
            }
        }
        return Album(
            id = id, title = title, artists = artists,
            year = a.str("releaseDate")?.take(4),
            tracks = (a["numberOfItems"] as? JsonPrimitive)?.intOrNull ?: 0,
            still = still, video = video,
        )
    }

    // ---- motion art for the player (TidalCanvas hooks) ----

    /** The album's animated cover, when its name and artists match. */
    fun motionForAlbum(album: String, artist: String): CanvasArtwork? {
        if (!hasKeys() || album.isBlank()) return null
        return searchAlbums("$album $artist", limit = 6).items
            .firstOrNull { it.video != null && matches(it.title, it.artists, album, artist) }
            ?.let(::artwork)
    }

    /** A song's album's animated cover: by the album when known, else through the song. */
    fun motionForTrack(title: String, artist: String, album: String?): CanvasArtwork? {
        if (!hasKeys()) return null
        if (!album.isNullOrBlank()) motionForAlbum(album, artist)?.let { return it }
        return searchTracks("$artist $title", limit = 6).items
            .firstOrNull { it.album.video != null && matches(it.title, it.artists, title, artist) }
            ?.let { artwork(it.album).copy(title = it.title) }
    }

    fun artwork(a: Album): CanvasArtwork =
        CanvasArtwork(url = a.video!!, title = a.title, artist = a.artists.joinToString(", ").ifBlank { null }, album = a.title)

    /** Exact on the name, and every credited artist asked for present (as TidalCanvas checked). */
    internal fun matches(gotName: String, gotArtists: List<String>, wantName: String, wantArtist: String): Boolean {
        if (gotName.normalizeForMatch() != wantName.normalizeForMatch()) return false
        val wanted = splitArtists(wantArtist)
        val credited = gotArtists.map { it.normalizeForMatch() }.filter { it.isNotBlank() }
        if (wanted.isEmpty() || credited.isEmpty()) return false
        return wanted.all { want -> credited.any { it == want } }
    }

    // ---- JSON:API helpers ----

    /** Ids of a resource's relationship, in order. */
    internal fun linkIds(resource: JsonObject?, rel: String): List<String> {
        val r = (resource?.get("relationships") as? JsonObject)?.get(rel) as? JsonObject ?: return emptyList()
        return when (val d = r["data"]) {
            is JsonArray -> d.mapNotNull { (it as? JsonObject)?.str("id") }
            is JsonObject -> listOfNotNull(d.str("id"))
            else -> emptyList()
        }
    }

    /** The document's primary resource: `data` is a list for searchResults, an object elsewhere. */
    internal fun first(doc: JsonObject): JsonObject? = when (val d = doc["data"]) {
        is JsonArray -> d.firstOrNull() as? JsonObject
        is JsonObject -> d
        else -> null
    }

    /** The document's `included` resources by (type, id). */
    private fun included(doc: JsonObject): Map<Pair<String, String>, JsonObject> =
        (doc["included"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val type = o.str("type") ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            (type to id) to o
        }.toMap()

    private fun JsonObject.attr(key: String): String? = (this["attributes"] as? JsonObject)?.str(key)

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
