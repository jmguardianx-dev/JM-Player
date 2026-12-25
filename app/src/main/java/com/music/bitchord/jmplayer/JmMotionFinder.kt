package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.canvas.AppleMusicCanvas
import com.music.bitchord.data.canvas.TidalCanvas
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.canvas.normalizeForMatch
import com.music.bitchord.data.canvas.splitArtists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.util.Locale

/**
 * Finds every release a song is on in Apple Music's catalogue, and which of
 * them has motion art, for the Motion art tools in Library health.
 *
 * The player's own check (JmMotionArt) asks for the release named in the
 * song's album tag and nothing else, so a clip that sits on the deluxe, the
 * remaster or the single is never seen. This looks wider:
 *
 *  - by ISRC, when the file has one: every release that carries this exact
 *    recording, which can't be confused with a live take or a remix;
 *  - by artist and title: releases whose track has the same title, with the
 *    artist as a gate (another artist's song is never a match);
 *  - by album name: so the release the tag names shows up even when the
 *    song search misses it, and the page can say what that release lacks.
 *
 * The phone's country catalogue first, then the US one when nothing there has
 * motion art (clips differ by country). It only searches and shows: nothing
 * found here is saved or used for the library (only the names of releases
 * with motion art, for the list). It runs when an album's Motion art page
 * opens or when Look in other releases or Refresh is tapped.
 */
object JmMotionFinder {
    enum class Kind { ALBUM, DELUXE, SINGLE, EP, LIVE, REMIX, COMPILATION }

    data class Release(
        val id: String,
        val storefront: String,
        val name: String,
        val artist: String,
        val year: String?,
        val tracks: Int,
        val artUrl: String?,
        val kind: Kind,
        val motion: CanvasArtwork?,
        /** The release the song's album tag names. */
        val tagged: Boolean,
        /** Carries the same recording (found by ISRC). */
        val sameRecording: Boolean,
        /** The matched track's own title on this release, when known. */
        val track: String?,
    )

    data class Lookup(
        val releases: List<Release>,
        val searched: String,
        val isrc: String?,
        val storefronts: List<String>,
        /** False when Apple Music couldn't be reached at all (offline, or no token). */
        val reached: Boolean,
    ) {
        val tagged: Release? get() = releases.firstOrNull { it.tagged }
        val withMotion: List<Release> get() = releases.filter { it.motion != null }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ---- Looking up (network; call off the main thread) ----

    fun lookup(title: String, artist: String, album: String?, isrc: String?): Lookup {
        val stores = listOf(AppleMusicCanvas.storefront, "us").distinct()
        val searched = listOfNotNull(artist, title, album?.let { "($it)" }).joinToString(" ")
        val found = LinkedHashMap<String, Release>()
        val used = ArrayList<String>()
        var reached = false
        for (sf in stores) {
            used += sf
            val ids = LinkedHashMap<String, Pair<Boolean, String?>>() // album id -> (same recording, track title)
            isrc?.takeIf { it.isNotBlank() }?.let { code ->
                get("$sf/songs", "filter[isrc]" to code.uppercase(Locale.ROOT), "include" to "albums")?.let { body ->
                    reached = true
                    songAlbumIds(body).forEach { (id, track) -> ids[id] = true to track }
                }
            }
            get("$sf/search", "term" to "$artist $title", "types" to "songs", "limit" to "25", "include" to "albums")?.let { body ->
                reached = true
                searchSongAlbumIds(body, title, artist).forEach { (id, track) -> if (id !in ids) ids[id] = false to track }
            }
            if (!album.isNullOrBlank()) {
                val term = if (album.contains(artist, ignoreCase = true)) album else "$artist $album"
                get("$sf/search", "term" to term, "types" to "albums", "limit" to "10")?.let { body ->
                    reached = true
                    searchAlbumIds(body, album, artist).forEach { if (it !in ids) ids[it] = false to null }
                }
            }
            if (ids.isEmpty()) continue
            for (chunk in ids.keys.toList().chunked(25)) {
                val body = get("$sf/albums", "ids" to chunk.joinToString(","), "extend" to "editorialVideo") ?: continue
                parseAlbums(body, sf, album).forEach { r ->
                    val (same, track) = ids[r.id] ?: (false to null)
                    // The same release from another country only fills in what the first lacked.
                    val key = r.name.normalizeForMatch() + "|" + r.kind
                    val prior = found[key]
                    if (prior == null || (prior.motion == null && r.motion != null)) {
                        found[key] = r.copy(sameRecording = same || prior?.sameRecording == true, track = track ?: prior?.track)
                    }
                }
            }
            if (found.values.any { it.motion != null }) break
        }
        return Lookup(rank(markTagged(found.values.toList(), album)), searched, isrc, used, reached)
    }

    private fun get(path: String, vararg query: Pair<String, String>): String? = runCatching {
        val url = "${AppleMusicCanvas.jmCatalog}/$path".toHttpUrl().newBuilder().apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build().toString()
        AppleMusicCanvas.jmGet(url)
    }.getOrNull()

    // ---- Parsing (no network; tested) ----

    /** Album ids (and the track's title) from a songs-by-ISRC answer. */
    internal fun songAlbumIds(body: String): List<Pair<String, String?>> {
        val data = runCatching { json.parseToJsonElement(body).jsonObject["data"]?.jsonArray }.getOrNull() ?: return emptyList()
        return data.mapNotNull { it as? JsonObject }.flatMap { song ->
            val track = song["attributes"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
            albumIdsOf(song).map { it to track }
        }
    }

    /** Album ids from a song search, kept only for the same title by the same artist. */
    internal fun searchSongAlbumIds(body: String, title: String, artist: String): List<Pair<String, String?>> {
        val hits = runCatching {
            json.parseToJsonElement(body).jsonObject["results"]?.jsonObject?.get("songs")?.jsonObject?.get("data")?.jsonArray
        }.getOrNull() ?: return emptyList()
        val want = baseTitle(title)
        return hits.mapNotNull { it as? JsonObject }.filter { song ->
            val a = song["attributes"]?.jsonObject ?: return@filter false
            artistOk(a["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty(), artist) &&
                baseTitle(a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()) == want
        }.flatMap { song ->
            val track = song["attributes"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
            albumIdsOf(song).map { it to track }
        }
    }

    /** Album ids from an album search whose name matches the tag, by the same artist. */
    internal fun searchAlbumIds(body: String, album: String, artist: String): List<String> {
        val hits = runCatching {
            json.parseToJsonElement(body).jsonObject["results"]?.jsonObject?.get("albums")?.jsonObject?.get("data")?.jsonArray
        }.getOrNull() ?: return emptyList()
        val want = baseTitle(album)
        return hits.mapNotNull { it as? JsonObject }.filter { rec ->
            val a = rec["attributes"]?.jsonObject ?: return@filter false
            artistOk(a["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty(), artist) &&
                baseTitle(a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()) == want
        }.mapNotNull { it["id"]?.jsonPrimitive?.contentOrNull }
    }

    private fun albumIdsOf(song: JsonObject): List<String> {
        val rel = (song["relationships"]?.jsonObject?.get("albums")?.jsonObject?.get("data") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull }.orEmpty()
        if (rel.isNotEmpty()) return rel.filterNot { it.startsWith("pl.") }
        val url = song["attributes"]?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: return emptyList()
        return listOfNotNull(
            url.substringAfter("/album/", "").substringBefore("?").substringAfterLast("/").takeIf { it.isNotBlank() && it.all(Char::isDigit) },
        )
    }

    internal fun parseAlbums(body: String, storefront: String, taggedAlbum: String?): List<Release> {
        val data = runCatching { json.parseToJsonElement(body).jsonObject["data"]?.jsonArray }.getOrNull() ?: return emptyList()
        val tag = taggedAlbum?.normalizeForMatch()
        return data.mapNotNull { it as? JsonObject }.mapNotNull { rec ->
            val id = rec["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val a = rec["attributes"]?.jsonObject ?: return@mapNotNull null
            val name = a["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val artist = a["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val motion = (a["editorialVideo"] as? JsonObject)?.let { v ->
                AppleMusicCanvas.jmMotion(v)?.let { (primary, alt) ->
                    CanvasArtwork(primary, alt, null, artist, name, source = CanvasSource.APPLE, portraitUrl = AppleMusicCanvas.jmTall(v))
                }
            }
            Release(
                id = id,
                storefront = storefront,
                name = name,
                artist = artist,
                year = a["releaseDate"]?.jsonPrimitive?.contentOrNull?.take(4),
                tracks = a["trackCount"]?.jsonPrimitive?.intOrNull ?: 0,
                artUrl = a["artwork"]?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                    ?.replace("{w}", "300")?.replace("{h}", "300")?.replace("{f}", "jpg"),
                kind = kindOf(name, a["isSingle"]?.jsonPrimitive?.booleanOrNull == true, a["isCompilation"]?.jsonPrimitive?.booleanOrNull == true),
                motion = motion,
                tagged = tag != null && name.normalizeForMatch() == tag,
                sameRecording = false,
                track = null,
            )
        }
    }

    internal fun kindOf(name: String, single: Boolean, compilation: Boolean): Kind {
        val n = name.lowercase(Locale.ROOT)
        return when {
            compilation || listOf("greatest hits", "best of", "essentials", "playlist", "dj mix").any { it in n } -> Kind.COMPILATION
            Regex("""\blive\b""").containsMatchIn(n) -> Kind.LIVE
            Regex("""\bremix(es|ed)?\b""").containsMatchIn(n) -> Kind.REMIX
            single || n.endsWith("- single") -> Kind.SINGLE
            n.endsWith("- ep") || n.endsWith(" ep") -> Kind.EP
            listOf("deluxe", "expanded", "anniversary", "remaster", "edition", "bonus").any { it in n } -> Kind.DELUXE
            else -> Kind.ALBUM
        }
    }

    /** A title without its "(Remastered 2011)", "[Explicit]", "- Single" and the like, for matching. */
    internal fun baseTitle(s: String): String =
        s.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), " ")
            .replace(Regex("""\s+-\s+(single|ep)\s*$""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+-\s+.*(remaster|version|edit|mono|stereo).*$""", RegexOption.IGNORE_CASE), " ")
            .normalizeForMatch()

    /**
     * When no release has exactly the tagged name, the closest one ("Abbey
     * Road (Remastered)" for "Abbey Road") stands for it: a plain album before
     * a deluxe. Only one release is ever marked.
     */
    internal fun markTagged(list: List<Release>, album: String?): List<Release> {
        if (album.isNullOrBlank() || list.any { it.tagged }) return list
        val want = baseTitle(album)
        val stand = list.filter { baseTitle(it.name) == want }.minWithOrNull(compareBy<Release>({ it.kind.ordinal }, { it.name.length })) ?: return list
        return list.map { if (it === stand) it.copy(tagged = true) else it }
    }

    internal fun artistOk(credited: String, wanted: String): Boolean {
        val want = splitArtists(wanted)
        val got = splitArtists(credited)
        if (want.isEmpty() || got.isEmpty()) return false
        // The first credited artist is enough: file tags often list features Apple leaves out.
        return got.contains(want.first())
    }

    /** Motion art first, then the tagged release, then the same recording, then plain albums before the rest. */
    internal fun rank(list: List<Release>): List<Release> = list.sortedWith(
        compareByDescending<Release> { it.motion != null }
            .thenByDescending { it.tagged }
            .thenByDescending { it.sameRecording }
            .thenBy { it.kind.ordinal }
            .thenBy { it.year ?: "9999" },
    )

    suspend fun lookupFor(album: JmMotionAlbums.Album): Lookup = withContext(Dispatchers.IO) {
        // A song opened from the Songs list is on the album its tag names, not one named after the song.
        val tag = album.album ?: album.songs.first().song.albumName?.takeUnless { JmLibraryScan.unknown(it) }
        lookup(album.searchTitle, album.artist, tag, album.isrc).also { l ->
            val saved = saveOwn(album, l)
            remember(album.key, l, saved, tidal = saved == null && saveTidal(album) == true)
        }
    }

    /**
     * When the look found motion art on the album's own release and the store
     * has none, saves that clip (the player's search can miss a release the
     * look finds). Null when there was nothing to save, else whether it saved.
     */
    private suspend fun saveOwn(album: JmMotionAlbums.Album, l: Lookup): Boolean? {
        val name = album.album ?: return null
        // Only the release with exactly the album's name: a closest stand-in could be another album.
        val own = ownRelease(l, name) ?: return null
        val motion = own.motion ?: return null
        if (album.hasClip || !JmOnline.allowed()) return null
        return runCatching { JmMotionArt.saveAlbum(name, album.artist, motion) }.getOrDefault(false)
    }

    /**
     * Apple Music has no clip on the album's own release: tries Tidal for the
     * same album (exact name, same artist) and saves its clip, as the player
     * would. Null when Tidal has none or nothing needed saving, else whether it saved.
     */
    private suspend fun saveTidal(album: JmMotionAlbums.Album): Boolean? {
        val name = album.album ?: return null
        if (album.hasClip || !JmOnline.allowed()) return null
        val found = runCatching { TidalCanvas.searchAlbum(name, album.artist) }.getOrNull() ?: return null
        return runCatching { JmMotionArt.saveAlbum(name, album.artist, found) }.getOrDefault(false)
    }

    // ---- Look in other releases (search only) ----
    //
    // Goes through albums without motion art and notes which other releases of
    // them have a clip, so the Motion art list can put those first. Only the
    // release names are kept, in a file of its own: no clip is downloaded,
    // nothing is tagged, embedded or used by the player.

    /** What the last look found for one album: the releases with motion art. */
    @Serializable
    data class Elsewhere(
        val releases: List<String> = emptyList(),
        val checked: Long = 0,
        /** The album's own release (the one its tag names) has motion art. */
        val own: Boolean = false,
        /** That clip was found but couldn't be saved on the phone. */
        val saveFailed: Boolean = false,
        /** The clip came from Tidal (Apple Music had none for this album). */
        val tidal: Boolean = false,
    )

    /**
     * Other releases with motion art for [album], leaving out its own release:
     * notes made before 1.4.2 listed it too, so "Blue" showed as on "Blue".
     */
    fun others(album: JmMotionAlbums.Album, e: Elsewhere?): List<String> {
        if (album.hasClip || e == null || ownWaiting(album, e)) return emptyList()
        val own = album.album?.normalizeForMatch()
        return e.releases.filterNot { own != null && it.normalizeForMatch() == own }
    }

    /** With tab: a clip on the phone, or motion art on the album's own release still to be saved. */
    fun hasMotion(album: JmMotionAlbums.Album, e: Elsewhere?): Boolean = album.hasClip || ownWaiting(album, e)

    private fun ownRelease(l: Lookup, album: String): Release? =
        l.tagged?.takeIf { it.name.normalizeForMatch() == album.normalizeForMatch() }

    /** Whether [album]'s own release has motion art that isn't on the phone yet. */
    fun ownWaiting(album: JmMotionAlbums.Album, e: Elsewhere?): Boolean {
        if (album.hasClip || e == null) return false
        val own = album.album?.normalizeForMatch() ?: return false
        return e.own || e.releases.any { it.normalizeForMatch() == own }
    }

    enum class Run { LOOK, REFRESH }

    data class Progress(val run: Run, val done: Int, val total: Int, val found: Int, val current: String?)

    private const val FOUND_FILE = "jm_motion_elsewhere.json"
    private const val UNLINKED_FILE = "jm_motion_unlinked.json"
    private val unlinkedSerializer = MapSerializer(String.serializer(), ListSerializer(String.serializer()))
    private val _unlinked = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    /**
     * Releases marked "Not this album" on an album's page, by album key: a
     * wrong match (the song isn't on it, or it's another artist's). They no
     * longer count for that album; any other release found later still does.
     */
    val unlinked: StateFlow<Map<String, Set<String>>> = _unlinked.asStateFlow()

    /** How a release is known in [unlinked]: its name and kind, the same in every country's catalogue. */
    fun releaseKey(r: Release): String = r.name.normalizeForMatch() + "|" + r.kind.name
    private fun nameKey(name: String) = name.normalizeForMatch()

    fun isUnlinked(albumKey: String, r: Release): Boolean = releaseKey(r) in _unlinked.value[albumKey].orEmpty()

    /** Marks [r] as not this album's; drops it from what Look in other releases noted. */
    fun unlink(albumKey: String, r: Release) {
        _unlinked.value = _unlinked.value + (albumKey to (_unlinked.value[albumKey].orEmpty() + releaseKey(r)))
        _found.value[albumKey]?.let { e ->
            _found.value = _found.value + (albumKey to e.copy(releases = e.releases.filterNot { nameKey(it) == nameKey(r.name) }))
        }
        save()
    }

    /** Undoes [unlink]: the release counts for the album again (and is noted, when it has motion art). */
    fun relink(albumKey: String, r: Release) {
        val left = _unlinked.value[albumKey].orEmpty() - releaseKey(r)
        _unlinked.value = if (left.isEmpty()) _unlinked.value - albumKey else _unlinked.value + (albumKey to left)
        if (r.motion != null) _found.value[albumKey]?.let { e ->
            if (e.releases.none { nameKey(it) == nameKey(r.name) }) _found.value = _found.value + (albumKey to e.copy(releases = e.releases + r.name))
        }
        save()
    }
    private val foundSerializer = MapSerializer(String.serializer(), Elsewhere.serializer())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var app: Context? = null
    private val _found = MutableStateFlow<Map<String, Elsewhere>>(emptyMap())
    val found: StateFlow<Map<String, Elsewhere>> = _found.asStateFlow()
    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()
    private val _last = MutableStateFlow<Progress?>(null)
    /** How the last run ended, for the card. */
    val last: StateFlow<Progress?> = _last.asStateFlow()

    fun running(): Boolean = job?.isActive == true

    private val edited = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var editJob: Job? = null

    /**
     * A song file's tags were just written. Its library entry is read again (so Library
     * health > Motion art groups it under its new album at once, not after the next full
     * scan), and the album it is now in is checked for motion art straight away, the
     * check a play of the song would make. Edits are gathered for a moment, so tagging a
     * whole album checks it once.
     */
    fun afterTagWrite(path: String) {
        edited += path
        editJob?.cancel()
        editJob = scope.launch {
            kotlinx.coroutines.delay(1500)
            val paths = edited.toSet().also { edited.removeAll(it) }
            JmLibraryScan.reread(paths)
            JmLibraryScan.items.value.orEmpty().filter { it.path in paths }.forEach { JmMotionArt.afterTagWrite(it.song) }
            if (!JmOnline.allowed() || !com.music.bitchord.data.settings.AppSettings.animatedCanvas.value) return@launch
            val items = JmLibraryScan.items.value.orEmpty().filter { it.path in paths }
            JmMotionAlbums.group(items, JmMotionArt.index.value).filter { !it.hasClip }.forEach { a ->
                if (!isActive) return@launch
                val song = a.songs.firstOrNull { it.song.title == a.searchTitle }?.song ?: a.songs.first().song
                runCatching { JmMotionArt.refresh(song, force = true) }
            }
        }
    }

    /** Reads what earlier looks found (once). */
    fun load(context: Context) {
        if (app != null) return
        app = context.applicationContext
        val f = File(context.filesDir, FOUND_FILE)
        _found.value = runCatching { json.decodeFromString(foundSerializer, f.readText()) }.getOrDefault(emptyMap())
        _unlinked.value = runCatching { json.decodeFromString(unlinkedSerializer, File(context.filesDir, UNLINKED_FILE).readText()) }
            .getOrDefault(emptyMap()).mapValues { it.value.toSet() }
    }

    private fun remember(key: String, l: Lookup, saved: Boolean? = null, tidal: Boolean = false) {
        if (!l.reached && !tidal) return
        // The album's own release isn't "elsewhere": it's what the player shows.
        val names = l.withMotion.filterNot { it.tagged || isUnlinked(key, it) }.map { it.name }
        // The key starts with the album's name as matched (see JmMotionArt.albumKey).
        val own = l.tagged?.takeIf { it.motion != null && !key.startsWith("song:") && it.name.normalizeForMatch() == key.substringBefore('|') } != null
        _found.value = _found.value + (key to Elsewhere(names, System.currentTimeMillis(), own = own || tidal, saveFailed = own && saved == false, tidal = tidal))
        save()
    }

    private fun save() {
        val c = app ?: return
        runCatching {
            val f = File(c.filesDir, FOUND_FILE)
            val tmp = File(c.filesDir, "$FOUND_FILE.tmp")
            tmp.writeText(json.encodeToString(foundSerializer, _found.value))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
            val u = File(c.filesDir, UNLINKED_FILE)
            val utmp = File(c.filesDir, "$UNLINKED_FILE.tmp")
            utmp.writeText(json.encodeToString(unlinkedSerializer, _unlinked.value.mapValues { it.value.sorted() }))
            if (!utmp.renameTo(u)) { u.delete(); utmp.renameTo(u) }
        }
    }

    /** Looks every one of [albums] up in Apple Music and notes the releases with motion art. */
    fun lookAll(context: Context, albums: List<JmMotionAlbums.Album>) {
        if (running()) return
        load(context)
        job = scope.launch {
            var hits = 0
            albums.forEachIndexed { i, a ->
                if (!isActive || !JmOnline.allowed()) return@forEachIndexed
                _progress.value = Progress(Run.LOOK, i, albums.size, hits, a.title)
                val l = runCatching { lookup(a.searchTitle, a.artist, a.album, a.isrc) }.getOrNull() ?: return@forEachIndexed
                val saved = saveOwn(a, l)
                // Apple Music has nothing on the album's own release: Tidal may.
                val tidal = saved == null && saveTidal(a) == true
                remember(a.key, l, saved, tidal)
                if (l.withMotion.isNotEmpty() || tidal) hits++
            }
            finish(Progress(Run.LOOK, albums.size, albums.size, hits, null))
        }
    }

    /**
     * Refresh: reads the library and the motion art store again, so changes
     * made to the files show, then checks the tagged release of each album
     * without motion art once more (the player's own check, which keeps a clip
     * in the app's store only). Other releases are left to Look in other releases.
     */
    fun refreshAll(context: Context) {
        if (running()) return
        load(context)
        val c = context.applicationContext
        job = scope.launch {
            _progress.value = Progress(Run.REFRESH, 0, 0, 0, null)
            JmMotionArt.reload(c)
            val items = runCatching { JmLibraryScan.scan(c) }.getOrNull() ?: JmLibraryScan.items.value.orEmpty()
            val albums = JmMotionAlbums.group(items, JmMotionArt.index.value)
            // Notes for albums no longer in the library go.
            val keys = albums.mapTo(HashSet()) { it.key }
            if (_found.value.keys.any { it !in keys }) {
                _found.value = _found.value.filterKeys { it in keys }
                save()
            }
            val todo = albums.filter { !it.hasClip }
            var hits = 0
            if (JmOnline.allowed()) {
                todo.forEachIndexed { i, a ->
                    if (!isActive || !JmOnline.allowed()) return@forEachIndexed
                    _progress.value = Progress(Run.REFRESH, i, todo.size, hits, a.title)
                    val song = a.songs.firstOrNull { it.song.title == a.searchTitle }?.song ?: a.songs.first().song
                    runCatching { JmMotionArt.refresh(song, force = true) }
                    var now = JmMotionAlbums.group(a.songs, JmMotionArt.index.value).firstOrNull()
                    // The look found a clip on the album's own release that the player's search missed: save that one.
                    if (now?.hasClip != true && ownWaiting(a, _found.value[a.key])) {
                        runCatching { lookupFor(a) }
                        now = JmMotionAlbums.group(a.songs, JmMotionArt.index.value).firstOrNull()
                    }
                    if (now?.hasClip == true) hits++
                }
            }
            finish(Progress(Run.REFRESH, todo.size, todo.size, hits, null))
        }
    }

    private fun finish(end: Progress) {
        _last.value = end
        _progress.value = null
    }

    fun stop() {
        job?.cancel()
        _progress.value?.let { _last.value = it.copy(current = null) }
        _progress.value = null
    }
}
