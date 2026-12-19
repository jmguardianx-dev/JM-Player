package com.music.bitchord.jmplayer

import com.music.bitchord.data.canvas.CANVAS_UA
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.TidalCanvas
import com.music.bitchord.data.canvas.canvasGet
import com.music.bitchord.data.canvas.normalizeForMatch
import com.music.bitchord.data.canvas.splitArtists
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * The Tidal tab of the motion art tools: every Tidal release (or track) that
 * matches, with or without a video cover, so the listener can compare it with
 * Apple Music's and pick one. Search only; saving goes through [JmMotionArt.useClip].
 */
object JmTidalSearch {
    data class Hit(
        val id: String,
        val name: String,
        val artists: List<String>,
        val year: String?,
        val tracks: Int,
        val artUrl: String?,
        /** The video cover, or null when this release has only a still. */
        val motion: CanvasArtwork?,
        /** Track mode: the album the track is on. */
        val album: String? = null,
    )

    data class Result(val hits: List<Hit>, val reached: Boolean)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Albums matching [album] by [artist]. */
    fun albums(album: String, artist: String): Result = search("$album $artist", "ALBUMS") { root ->
        root["albums"]?.jsonObject?.get("items")?.jsonArray.orEmpty().mapNotNull { (it as? JsonObject)?.let(::albumHit) }
            .filter { artistOk(it.artists, artist) }
            .sortedWith(compareByDescending<Hit> { it.name.normalizeForMatch() == album.normalizeForMatch() }.thenByDescending { it.motion != null })
    }

    /** Tracks matching [title] by [artist]; each with its album's video cover. */
    fun tracks(title: String, artist: String): Result = search("$artist $title", "TRACKS") { root ->
        root["tracks"]?.jsonObject?.get("items")?.jsonArray.orEmpty().mapNotNull { item ->
            val t = item as? JsonObject ?: return@mapNotNull null
            val album = t["album"]?.jsonObject ?: return@mapNotNull null
            val base = albumHit(album) ?: return@mapNotNull null
            base.copy(
                id = t.str("id") ?: base.id,
                name = t.str("title") ?: return@mapNotNull null,
                artists = names(t["artists"]),
                album = base.name,
            )
        }.filter { artistOk(it.artists, artist) }
            .sortedWith(compareByDescending<Hit> { it.name.normalizeForMatch() == title.normalizeForMatch() }.thenByDescending { it.motion != null })
    }

    private fun search(query: String, type: String, parse: (JsonObject) -> List<Hit>): Result {
        if (!JmOnline.allowed()) return Result(emptyList(), false)
        var reached = false
        for (country in TidalCanvas.jmCountries) {
            val url = "https://api.tidal.com/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("query", query)
                .addQueryParameter("limit", "25")
                .addQueryParameter("types", type)
                .addQueryParameter("countryCode", country)
                .build().toString()
            val body = canvasGet(url, mapOf("X-Tidal-Token" to TidalCanvas.JM_TOKEN, "User-Agent" to CANVAS_UA)) ?: continue
            reached = true
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
            val hits = parse(root).distinctBy { it.id }
            if (hits.isNotEmpty()) return Result(hits, true)
        }
        return Result(emptyList(), reached)
    }

    private fun albumHit(o: JsonObject): Hit? {
        val title = o.str("title") ?: return null
        val artists = names(o["artists"]).ifEmpty { listOfNotNull(o["artist"]?.jsonObject?.str("name")) }
        val video = o.str("videoCover")?.takeIf { it.isNotBlank() }?.let(TidalCanvas::coverUrl)
        return Hit(
            id = o.str("id") ?: title,
            name = title,
            artists = artists,
            year = o.str("releaseDate")?.take(4),
            tracks = o["numberOfTracks"]?.jsonPrimitive?.intOrNull ?: 0,
            artUrl = o.str("cover")?.let { imageUrl(it) },
            motion = video?.let { CanvasArtwork(url = it, title = title, artist = artists.joinToString(", ").ifBlank { null }, album = title) },
        )
    }

    /** A still cover id ("ab12-...") as its 640 px image. */
    internal fun imageUrl(id: String): String? {
        val parts = id.split("-")
        if (parts.size != 5) return null
        return "https://resources.tidal.com/images/${parts.joinToString("/")}/640x640.jpg"
    }

    private fun names(e: kotlinx.serialization.json.JsonElement?): List<String> =
        (e as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("name") }

    private fun JsonObject.str(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

    /** Any credited artist is one of the artists asked for. */
    internal fun artistOk(credited: List<String>, wanted: String): Boolean {
        val want = splitArtists(wanted).toSet()
        if (want.isEmpty()) return true
        return credited.any { it.normalizeForMatch() in want }
    }
}
