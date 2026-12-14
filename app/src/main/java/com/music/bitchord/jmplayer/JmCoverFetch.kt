package com.music.bitchord.jmplayer

import android.graphics.BitmapFactory
import com.music.bitchord.data.AppleCatalogue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Covers from Apple's public catalogue search, for the tag editor's Find
 * online and the health check's Fetch covers. Only runs when the listener
 * asks; nothing is written into a file until they save.
 */
object JmCoverFetch {
    private const val SIZE = 1200
    private const val MAX_BYTES = 8 * 1024 * 1024

    /** A front cover for the album [album] by [artist] (or the song [title] when there's no album), or null. */
    suspend fun find(artist: String, album: String?, title: String): JmFlacTags.Picture? = withContext(Dispatchers.IO) {
        runCatching {
            val artistKey = AppleCatalogue.matchKey(artist.substringBefore(',').substringBefore('&').trim())
            val queries = buildList {
                if (!album.isNullOrBlank()) add("$artist $album" to "album")
                add("$artist $title" to "song")
            }
            for ((term, entity) in queries) {
                val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(term, "UTF-8")}&entity=$entity&limit=8"
                val body = get(url)?.toString(Charsets.UTF_8) ?: continue
                val results = JSONObject(body).optJSONArray("results") ?: continue
                for (i in 0 until results.length()) {
                    val r = results.getJSONObject(i)
                    val name = AppleCatalogue.matchKey(r.optString("artistName"))
                    if (artistKey.isNotEmpty() && !name.contains(artistKey) && !artistKey.contains(name)) continue
                    val art = r.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: continue
                    val big = art.replace(Regex("""/\d+x\d+bb\."""), "/${SIZE}x${SIZE}bb.")
                    val bytes = get(big) ?: get(art) ?: continue
                    picture(bytes)?.let { return@runCatching it }
                }
            }
            null
        }.getOrNull()
    }

    /** One cover on offer: a release in Apple's catalogue and its artwork. */
    data class Candidate(
        val release: String,
        val artist: String,
        val year: String?,
        val tracks: Int?,
        /** A small copy for the grid. */
        val thumb: String,
        /** The artwork at up to 3000 px (Apple sends the largest it has up to that). */
        val full: String,
        /** The artist matches the song's, so it is shown first. */
        val matched: Boolean,
    )

    /**
     * Every release [query] finds in Apple's catalogue (albums, then songs for
     * singles), one per artwork, those by [artist] first. Nothing is downloaded
     * at full size until one is picked.
     */
    suspend fun candidates(query: String, artist: String): List<Candidate> = withContext(Dispatchers.IO) {
        val artistKey = AppleCatalogue.matchKey(artist.substringBefore(',').substringBefore('&').trim())
        val seen = HashSet<String>()
        val out = ArrayList<Candidate>()
        for ((entity, limit) in listOf("album" to 40, "song" to 25)) {
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(query.trim(), "UTF-8")}&entity=$entity&limit=$limit"
            val body = runCatching { get(url) }.getOrNull()?.toString(Charsets.UTF_8) ?: continue
            val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: continue
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                val art = r.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: continue
                if (!seen.add(art.substringBeforeLast('/'))) continue
                val name = r.optString("artistName")
                val key = AppleCatalogue.matchKey(name)
                out += Candidate(
                    release = r.optString("collectionName").ifBlank { r.optString("trackName") },
                    artist = name,
                    year = r.optString("releaseDate").take(4).takeIf { it.length == 4 },
                    tracks = r.optInt("trackCount", 0).takeIf { it > 0 },
                    thumb = art.replace(Regex("""/\d+x\d+bb\."""), "/300x300bb."),
                    full = art.replace(Regex("""/\d+x\d+bb\."""), "/3000x3000bb."),
                    matched = artistKey.isNotEmpty() && key.isNotEmpty() && (key.contains(artistKey) || artistKey.contains(key)),
                )
            }
        }
        out.sortedByDescending { it.matched }
    }

    /** The picked cover at full size, or null when it can't be fetched. */
    suspend fun download(c: Candidate): JmFlacTags.Picture? = withContext(Dispatchers.IO) {
        runCatching { (get(c.full) ?: get(c.full.replace("/3000x3000bb.", "/${SIZE}x${SIZE}bb.")))?.let(::picture) }.getOrNull()
    }

    /** A front-cover picture block for image [bytes], or null when they aren't an image. */
    fun picture(bytes: ByteArray): JmFlacTags.Picture? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val png = bytes.size > 4 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()
        return JmFlacTags.Picture(3, if (png) "image/png" else "image/jpeg", "", opts.outWidth, opts.outHeight, 24, 0, bytes)
    }

    private fun get(url: String): ByteArray? {
        JmNet.check(url, "Covers")
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "JM-Player")
            val code = runCatching { conn.responseCode }.getOrElse { JmNet.done(url, "Covers", 0); throw it }
            JmNet.done(url, "Covers", code)
            if (code != 200) return null
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) return null
                }
                out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }
}
