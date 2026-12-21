package com.music.bitchord.jmplayer

import android.graphics.BitmapFactory
import com.music.bitchord.data.AppleCatalogue
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.artworkAt
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Covers from open sources (Apple Music, Deezer, MusicBrainz's Cover Art
 * Archive, YouTube Music) for the tag editor's Find online, and Apple's
 * catalogue for the health check's Fetch covers. Only runs when the listener
 * asks; nothing is written into a file until they save.
 */
object JmCoverFetch {
    private const val SIZE = 1200
    private const val MAX_BYTES = 20 * 1024 * 1024
    /** MusicBrainz asks every client to name itself. */
    private const val USER_AGENT = "JM-Player/1.4 (personal offline music player)"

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

    /** One cover on offer: a release in one of the catalogues and its artwork. */
    data class Candidate(
        val release: String,
        val artist: String,
        val year: String?,
        val tracks: Int?,
        /** A small copy for the grid. */
        val thumb: String,
        /** The artwork at the largest size the source gives. */
        val full: String,
        /** A smaller full-size copy, tried when [full] can't be fetched (too big, or missing). */
        val fallback: String?,
        /** The artist matches the song's, so it is shown first. */
        val matched: Boolean,
        /** Where it comes from: Apple Music, Deezer, MusicBrainz or YouTube Music. */
        val source: String,
    )

    /**
     * Releases [query] finds: Apple Music and YouTube Music first, in parallel.
     * Deezer and MusicBrainz (Cover Art Archive) are only asked when neither
     * Apple Music nor YouTube Music returns any covers, since Cover Art Archive
     * checks are slow. One entry per artwork; those by [artist] first. Nothing
     * is fetched at full size until one is picked.
     */
    suspend fun candidates(query: String, artist: String): List<Candidate> = coroutineScope {
        val artistKey = AppleCatalogue.matchKey(artist.substringBefore(',').substringBefore('&').trim())
        fun matches(name: String): Boolean {
            val key = AppleCatalogue.matchKey(name)
            return artistKey.isNotEmpty() && key.isNotEmpty() && (key.contains(artistKey) || artistKey.contains(key))
        }
        val q = query.trim()
        fun interleave(lists: List<List<Candidate>>): List<Candidate> {
            val mixed = ArrayList<Candidate>()
            val longest = lists.maxOfOrNull { it.size } ?: 0
            for (k in 0 until longest) lists.forEach { l -> l.getOrNull(k)?.let(mixed::add) }
            return mixed.sortedByDescending { it.matched }
        }
        val primary = listOf(
            async(Dispatchers.IO) { runCatching { apple(q, ::matches) }.getOrDefault(emptyList()) },
            async(Dispatchers.IO) { runCatching { youtube(q, ::matches) }.getOrDefault(emptyList()) },
        ).awaitAll()
        if (primary.any { it.isNotEmpty() }) return@coroutineScope interleave(primary)
        val fallback = listOf(
            async(Dispatchers.IO) { runCatching { deezer(q, ::matches) }.getOrDefault(emptyList()) },
            async(Dispatchers.IO) { runCatching { musicBrainz(q, ::matches) }.getOrDefault(emptyList()) },
        ).awaitAll()
        interleave(fallback)
    }

    private val SIZE_PART = Regex("""/\d+x\d+bb\.""")

    private suspend fun apple(q: String, matches: (String) -> Boolean): List<Candidate> = coroutineScope {
        val encoded = URLEncoder.encode(q, "UTF-8")
        val bodies = listOf("album" to 40, "song" to 25).map { (entity, limit) ->
            async(Dispatchers.IO) {
                runCatching { get("https://itunes.apple.com/search?term=$encoded&entity=$entity&limit=$limit") }
                    .getOrNull()?.toString(Charsets.UTF_8)
            }
        }.awaitAll()
        val seen = HashSet<String>()
        val out = ArrayList<Candidate>()
        for (body in bodies) {
            body ?: continue
            val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: continue
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                val art = r.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: continue
                if (!seen.add(art.substringBeforeLast('/'))) continue
                val name = r.optString("artistName")
                out += Candidate(
                    release = r.optString("collectionName").ifBlank { r.optString("trackName") },
                    artist = name,
                    year = r.optString("releaseDate").take(4).takeIf { it.length == 4 },
                    tracks = r.optInt("trackCount", 0).takeIf { it > 0 },
                    thumb = art.replace(SIZE_PART, "/300x300bb."),
                    full = art.replace(SIZE_PART, "/3000x3000bb."),
                    fallback = art.replace(SIZE_PART, "/${SIZE}x${SIZE}bb."),
                    matched = matches(name),
                    source = "Apple Music",
                )
            }
        }
        out
    }

    /** Deezer's open search; covers up to 1800 px. */
    private fun deezer(q: String, matches: (String) -> Boolean): List<Candidate> {
        val body = get("https://api.deezer.com/search/album?q=${URLEncoder.encode(q, "UTF-8")}&limit=30")?.toString(Charsets.UTF_8) ?: return emptyList()
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        val seen = HashSet<String>()
        return (0 until data.length()).mapNotNull { i ->
            val r = data.optJSONObject(i) ?: return@mapNotNull null
            val md5 = r.optString("md5_image").takeIf { it.isNotBlank() && seen.add(it) } ?: return@mapNotNull null
            val name = r.optJSONObject("artist")?.optString("name").orEmpty()
            val base = "https://e-cdns-images.dzcdn.net/images/cover/$md5/"
            Candidate(
                release = r.optString("title"), artist = name, year = null,
                tracks = r.optInt("nb_tracks", 0).takeIf { it > 0 },
                thumb = base + "264x264-000000-80-0-0.jpg", full = base + "1800x1800-000000-100-0-0.jpg",
                fallback = r.optString("cover_xl").takeIf { it.isNotBlank() },
                matched = matches(name), source = "Deezer",
            )
        }
    }

    /**
     * MusicBrainz release groups with art in the Cover Art Archive (open,
     * community-kept scans, often at the original size). Groups with no art
     * are checked for and left out.
     */
    private suspend fun musicBrainz(q: String, matches: (String) -> Boolean): List<Candidate> = coroutineScope {
        val url = "https://musicbrainz.org/ws/2/release-group/?query=${URLEncoder.encode(q, "UTF-8")}&fmt=json&limit=15"
        val body = get(url)?.toString(Charsets.UTF_8) ?: return@coroutineScope emptyList()
        val groups = JSONObject(body).optJSONArray("release-groups") ?: return@coroutineScope emptyList()
        (0 until groups.length()).mapNotNull { i -> groups.optJSONObject(i) }.map { g ->
            async(Dispatchers.IO) {
                val id = g.optString("id").takeIf { it.isNotBlank() } ?: return@async null
                val base = "https://coverartarchive.org/release-group/$id/"
                if (!exists(base + "front-250")) return@async null
                val name = g.optJSONArray("artist-credit")?.optJSONObject(0)?.optString("name").orEmpty()
                Candidate(
                    release = g.optString("title"), artist = name,
                    year = g.optString("first-release-date").take(4).takeIf { it.length == 4 }, tracks = null,
                    thumb = base + "front-250", full = base + "front", fallback = base + "front-1200",
                    matched = matches(name), source = "MusicBrainz",
                )
            }
        }.awaitAll().filterNotNull()
    }

    /** YouTube Music's album search, through the app's own YouTube Music client. */
    private suspend fun youtube(q: String, matches: (String) -> Boolean): List<Candidate> {
        if (!JmOnline.allowed()) return emptyList()
        return YtMusicRepository.search(q, SearchFilter.ALBUMS).getOrNull().orEmpty()
            .filterIsInstance<SearchResult.Browse>().map { it.item }
            .filter { it.type == BrowseType.ALBUM && it.thumbnailUrl != null }
            .take(20)
            .map { item ->
                val thumb = item.thumbnailUrl!!
                val parts = item.subtitle.split('•', '·').map { it.trim() }.filter { it.isNotEmpty() }
                val name = parts.getOrNull(1) ?: parts.firstOrNull().orEmpty()
                Candidate(
                    release = item.title, artist = name, year = parts.lastOrNull()?.takeIf { it.length == 4 && it.all(Char::isDigit) },
                    tracks = null, thumb = thumb.artworkAt(300) ?: thumb, full = thumb.artworkAt(2048) ?: thumb,
                    fallback = thumb.artworkAt(SIZE), matched = matches(name), source = "YouTube Music",
                )
            }
    }

    /** The picked cover at full size, or null when it can't be fetched. */
    suspend fun download(c: Candidate): JmFlacTags.Picture? = withContext(Dispatchers.IO) {
        runCatching { (get(c.full) ?: c.fallback?.let(::get))?.let(::picture) }.getOrNull()
    }

    /** Whether [url] answers (a HEAD request that follows redirects). */
    private fun exists(url: String): Boolean = runCatching {
        JmNet.check(url, "Covers")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "HEAD"
            conn.connectTimeout = 4_000
            conn.readTimeout = 4_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val code = conn.responseCode
            JmNet.done(url, "Covers", code)
            code in 200..399
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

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
            conn.setRequestProperty("User-Agent", USER_AGENT)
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
