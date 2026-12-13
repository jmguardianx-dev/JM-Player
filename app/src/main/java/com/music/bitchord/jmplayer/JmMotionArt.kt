package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.music.bitchord.data.Http
import com.music.bitchord.data.canvas.AppleMusicCanvas
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.canvas.CommunityCanvas
import com.music.bitchord.data.canvas.TidalCanvas
import com.music.bitchord.data.canvas.normalizeForMatch
import com.music.bitchord.data.canvas.splitArtists
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * JM Player's permanent motion art store (SCOPE, Online features).
 *
 * Clips live in `JM Player/Cache/Motion art` on phone storage, one file per
 * album, named by album. A song gets its own file only when its source has a
 * clip for that song alone. Identical clips are found by SHA-256 and kept
 * once. The index (`files/jm_motion_art.json`, also in the backup) links
 * albums and songs to their files, so a clip plays offline from then on.
 *
 * An album is checked again when one of its songs plays and the last check
 * was over 7 days ago, and by a background job on Wi-Fi while charging.
 * Albums with no clip yet are checked again too. A newer clip replaces the
 * old file only after it has fully downloaded. Spotify Canvas isn't asked.
 */
object JmMotionArt {
    @Serializable
    data class Clip(
        val file: String? = null,
        val url: String? = null,
        val hash: String? = null,
        val source: String? = null,
        val checked: Long = 0,
        /** The release the clip came from, when it isn't the one the tag names. */
        val release: String? = null,
        /** Set by the Motion art tools: the automatic check leaves this clip alone. */
        val pinned: Boolean = false,
        /** Chosen by hand (rather than found by "Look in other releases"). */
        val picked: Boolean = false,
        /** When the other releases were last looked through and none had motion art. */
        val lookedOthers: Long = 0,
    )

    @Serializable
    data class Index(val albums: Map<String, Clip> = emptyMap(), val songs: Map<String, Clip> = emptyMap())

    const val RECHECK_MS = 7L * 24 * 60 * 60 * 1000
    private const val MAX_BYTES = 80L * 1024 * 1024
    private const val WORK = "jm_motion_art_check"
    const val INDEX_FILE = "jm_motion_art.json"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var app: Context? = null

    private val _index = MutableStateFlow(Index())
    val index: StateFlow<Index> = _index.asStateFlow()

    fun init(context: Context) {
        app = context.applicationContext
        _index.value = runCatching { json.decodeFromString(Index.serializer(), indexFile(context).readText()) }.getOrDefault(Index())
        if (JmOnline.enabled.value) scheduleBackground(context)
    }

    /** Reads the index again (after a backup is restored). */
    fun reload(context: Context) = init(context)

    fun indexFile(context: Context) = File(context.filesDir, INDEX_FILE)

    // ---- Keys ----

    internal fun albumKey(album: String?, artist: String): String? {
        val a = album?.takeUnless { JmLibraryScan.unknown(it) }?.normalizeForMatch()?.takeIf { it.isNotBlank() } ?: return null
        return a + "|" + firstArtist(artist)
    }

    internal fun songKey(title: String, artist: String, album: String?): String =
        title.normalizeForMatch() + "|" + firstArtist(artist) + "|" + (album?.normalizeForMatch() ?: "")

    private fun firstArtist(artist: String) = splitArtists(artist).firstOrNull() ?: artist.normalizeForMatch()

    private fun isLocal(song: Song) = song.localUri != null || !song.localPath.isNullOrBlank()

    // ---- Where clips are ----

    /** `JM Player/Cache/Motion art` when JM Player has All files access, else its own folder on the phone. */
    fun folder(context: Context): File =
        if (JmFiles.canWrite()) File(Environment.getExternalStorageDirectory(), "JM Player/Cache/Motion art")
        else File(context.getExternalFilesDir(null) ?: context.filesDir, "Motion art")

    private fun folders(context: Context): List<File> = listOf(
        File(Environment.getExternalStorageDirectory(), "JM Player/Cache/Motion art"),
        File(context.getExternalFilesDir(null) ?: context.filesDir, "Motion art"),
    )

    private fun fileOf(name: String?): File? {
        val c = app ?: return null
        name ?: return null
        return folders(c).map { File(it, name) }.firstOrNull { runCatching { it.isFile }.getOrDefault(false) }
    }

    /** How many clip files the index points at, and their size in bytes. */
    fun usage(): Pair<Int, Long> {
        val idx = _index.value
        val files = (idx.albums.values + idx.songs.values).mapNotNull { it.file }.toSet().mapNotNull(::fileOf)
        return files.size to files.sumOf { it.length() }
    }

    // ---- Looking up ----

    private fun art(clip: Clip?, song: Song): CanvasArtwork? {
        val file = fileOf(clip?.file) ?: return null
        return CanvasArtwork(
            url = Uri.fromFile(file).toString(),
            title = song.title,
            artist = song.artist,
            album = song.albumName,
            source = if (clip?.source == CanvasSource.APPLE.name) CanvasSource.APPLE else CanvasSource.OTHER,
        )
    }

    /** The saved clip for [song]: its own, else its album's. Never goes online. */
    fun local(song: Song): CanvasArtwork? {
        if (!isLocal(song)) return null
        val idx = _index.value
        val album = song.albumName
        return art(idx.songs[songKey(song.title, song.artist, album)], song)
            ?: albumKey(album, song.artist)?.let { art(idx.albums[it], song) }
    }

    /** The saved clip for an album page. */
    fun localAlbum(album: String, artist: String): CanvasArtwork? {
        val key = albumKey(album, artist) ?: return null
        val file = fileOf(_index.value.albums[key]?.file) ?: return null
        return CanvasArtwork(url = Uri.fromFile(file).toString(), title = album, artist = artist, album = album)
    }

    private fun old(clip: Clip?, now: Long) = clip == null || now - clip.checked > RECHECK_MS

    fun needsCheck(song: Song, now: Long = System.currentTimeMillis()): Boolean {
        val idx = _index.value
        val a = albumKey(song.albumName, song.artist)
        return (a != null && old(idx.albums[a], now)) || old(idx.songs[songKey(song.title, song.artist, song.albumName)], now)
    }

    /**
     * For the player (CanvasRepository hook): the saved clip at once; a check
     * runs in the background when it's due, or is waited for when nothing is
     * saved yet and JM Player may go online.
     */
    suspend fun canvasFor(song: Song): CanvasArtwork? {
        val have = local(song)
        if (!JmOnline.allowed() || !needsCheck(song)) return have
        if (have != null) {
            scope.launch { refresh(song) }
            return have
        }
        refresh(song)
        return local(song)
    }

    /** For an album page: the saved clip, fetched first when due and allowed. */
    suspend fun canvasForAlbum(album: String, artist: String): CanvasArtwork? {
        localAlbum(album, artist)?.let { return it }
        if (!JmOnline.allowed()) return null
        val key = albumKey(album, artist) ?: return null
        if (!old(_index.value.albums[key], System.currentTimeMillis())) return null
        refreshAlbum(album, artist)
        return localAlbum(album, artist)
    }

    // ---- Motion art tools (Library health) ----

    /** Whether [clip]'s file is on the phone. */
    fun hasFile(clip: Clip?): Boolean = fileOf(clip?.file) != null

    /**
     * Saves [release]'s clip for the album (or, with no album tag, the song)
     * and pins it, so the automatic check never replaces it. False when the
     * clip couldn't be downloaded.
     */
    suspend fun use(context: Context, album: String?, artist: String, title: String, release: JmMotionFinder.Release, picked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val found = release.motion ?: return@withContext false
            val c = context.applicationContext
            lock.withLock {
                val aKey = albumKey(album, artist)
                val sKey = songKey(title, artist, album)
                val prior = if (aKey != null) _index.value.albums[aKey] else _index.value.songs[sKey]
                val name = listOfNotNull(album ?: title, artist).joinToString(" - ")
                val stored = store(c, prior?.copy(url = null), found, name)
                if (fileOf(stored.file) == null || stored.url != found.url) return@withLock false
                // The tagged release found by the automatic look is simply the album's own clip.
                val clip = stored.copy(release = release.name.takeUnless { release.tagged && !picked }, pinned = true, picked = picked)
                if (aKey != null) put(albums = mapOf(aKey to clip)) else put(songs = mapOf(sKey to clip))
                if (prior?.file != clip.file) dropIfUnused(prior?.file)
                save(c)
                true
            }
        }

    /** Notes that the other releases were looked through (found nothing, or were unreachable). */
    suspend fun markLooked(context: Context, album: String?, artist: String, title: String, reached: Boolean) = withContext(Dispatchers.IO) {
        if (!reached) return@withContext
        lock.withLock {
            val aKey = albumKey(album, artist)
            val sKey = songKey(title, artist, album)
            val prior = (if (aKey != null) _index.value.albums[aKey] else _index.value.songs[sKey]) ?: Clip()
            if (fileOf(prior.file) != null) return@withLock
            val now = System.currentTimeMillis()
            val clip = prior.copy(lookedOthers = now, checked = maxOf(prior.checked, now))
            if (aKey != null) put(albums = mapOf(aKey to clip)) else put(songs = mapOf(sKey to clip))
            save(context.applicationContext)
        }
    }

    /** Drops a picked clip; the automatic check looks for the tagged release again next time. */
    suspend fun unpin(context: Context, album: String?, artist: String, title: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val aKey = albumKey(album, artist)
            val sKey = songKey(title, artist, album)
            val prior = if (aKey != null) _index.value.albums[aKey] else _index.value.songs[sKey]
            if (aKey != null) put(albums = mapOf(aKey to Clip())) else put(songs = mapOf(sKey to Clip()))
            dropIfUnused(prior?.file)
            save(context.applicationContext)
        }
    }

    // ---- Checking the sources ----

    private fun firstHit(vararg sources: () -> CanvasArtwork?, accept: (CanvasArtwork) -> Boolean): CanvasArtwork? {
        for (source in sources) {
            val found = runCatching { source() }.getOrNull() ?: continue
            if (accept(found)) return found
        }
        return null
    }

    private fun searchAlbum(album: String, artist: String): CanvasArtwork? = firstHit(
        { AppleMusicCanvas.searchAlbum(album, artist) },
        { TidalCanvas.searchAlbum(album, artist) },
        { CommunityCanvas.searchAlbum(album, artist) },
    ) { it.matches(album, artist, album) }

    private fun searchSong(title: String, artist: String, album: String?): CanvasArtwork? = firstHit(
        { AppleMusicCanvas.search(title, artist, album) },
        { TidalCanvas.search(title, artist, album) },
        { CommunityCanvas.search(title, artist, album) },
    ) { it.matches(title, artist, album) }

    suspend fun refreshAlbum(album: String, artist: String, force: Boolean = false) = withContext(Dispatchers.IO) {
        val c = app ?: return@withContext
        lock.withLock {
            val key = albumKey(album, artist) ?: return@withLock
            val prior = _index.value.albums[key]
            if (prior?.pinned == true) return@withLock
            if (!force && !old(prior, System.currentTimeMillis())) return@withLock
            val clip = store(c, prior, searchAlbum(album, artist), "$album - $artist")
            put(albums = mapOf(key to clip))
            dropIfUnused(prior?.file)
            save(c)
        }
    }

    /** Checks [song]'s album and the song itself when due (or always with [force]). */
    suspend fun refresh(song: Song, force: Boolean = false) = withContext(Dispatchers.IO) {
        val c = app ?: return@withContext
        if (!isLocal(song)) return@withContext
        lock.withLock {
            val now = System.currentTimeMillis()
            val title = song.title
            val artist = song.artist
            val album = song.albumName?.takeUnless { JmLibraryScan.unknown(it) }
            val aKey = albumKey(album, artist)
            var albumClip = aKey?.let { _index.value.albums[it] }
            // A clip picked in the Motion art tools stays as it is.
            if (albumClip?.pinned == true || _index.value.songs[songKey(title, artist, album)]?.pinned == true) return@withLock
            if (aKey != null && album != null && (force || old(albumClip, now))) {
                val prior = albumClip
                albumClip = store(c, prior, searchAlbum(album, artist), "$album - $artist")
                put(albums = mapOf(aKey to albumClip))
                dropIfUnused(prior?.file)
            }
            val sKey = songKey(title, artist, album)
            val priorSong = _index.value.songs[sKey]
            if (force || old(priorSong, now)) {
                val found = searchSong(title, artist, album)
                val sameAsAlbum = found != null && albumClip?.url != null &&
                    (found.url == albumClip.url || found.fallbackUrl == albumClip.url)
                var clip = if (found == null || sameAsAlbum) {
                    (priorSong ?: Clip()).copy(checked = now)
                } else {
                    store(c, priorSong, found, listOfNotNull(album, artist, title).joinToString(" - "))
                }
                // The same bytes as the album's clip: the song keeps no file of its own.
                if (clip.hash != null && clip.hash == albumClip?.hash && clip.file != albumClip?.file) {
                    val own = clip.file
                    clip = Clip(checked = now)
                    put(songs = mapOf(sKey to clip))
                    dropIfUnused(own)
                } else {
                    put(songs = mapOf(sKey to clip))
                }
                dropIfUnused(priorSong?.file)
            }
            save(c)
        }
    }

    /**
     * The entry after a check that found [found] (or nothing). A new clip is
     * downloaded in full before it replaces anything; one whose bytes are
     * already saved reuses that file.
     */
    private fun store(context: Context, prior: Clip?, found: CanvasArtwork?, name: String): Clip {
        val now = System.currentTimeMillis()
        val base = (prior ?: Clip()).copy(checked = now)
        found ?: return base
        if (prior?.url == found.url && fileOf(prior.file) != null) return base
        val (temp, ext) = download(context, found) ?: return base
        val hash = sha256(temp)
        if (hash == prior?.hash && fileOf(prior.file) != null) {
            temp.delete()
            return base.copy(url = found.url)
        }
        val idx = _index.value
        val twin = (idx.albums.values + idx.songs.values).firstOrNull { it.hash == hash && fileOf(it.file) != null }
        val fileName = if (twin != null) {
            temp.delete()
            twin.file!!
        } else {
            val target = unique(temp.parentFile!!, safe(name), ext)
            if (!temp.renameTo(target)) {
                temp.delete()
                return base
            }
            target.name
        }
        return Clip(file = fileName, url = found.url, hash = hash, source = found.source.name, checked = now)
    }

    private fun put(albums: Map<String, Clip> = emptyMap(), songs: Map<String, Clip> = emptyMap()) {
        val idx = _index.value
        _index.value = idx.copy(albums = idx.albums + albums, songs = idx.songs + songs)
    }

    /** Deletes [name] when no album or song points at it any more. */
    private fun dropIfUnused(name: String?) {
        name ?: return
        val idx = _index.value
        if ((idx.albums.values + idx.songs.values).any { it.file == name }) return
        fileOf(name)?.delete()
    }

    private fun save(context: Context) {
        runCatching {
            val f = indexFile(context)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(Index.serializer(), _index.value))
            tmp.renameTo(f)
        }
    }

    internal fun safe(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").replace(Regex("\\s+"), " ").trim().take(100).ifBlank { "clip" }

    private fun unique(dir: File, stem: String, ext: String): File {
        var f = File(dir, "$stem.$ext")
        var n = 2
        while (f.exists()) f = File(dir, "$stem ($n).$ext").also { n++ }
        return f
    }

    // ---- Downloading ----

    /** The clip saved to a temporary file in the store folder, with its extension, or null. */
    private fun download(context: Context, found: CanvasArtwork): Pair<File, String>? {
        val dir = folder(context).apply { mkdirs() }
        for (url in listOfNotNull(found.url, found.fallbackUrl)) {
            val temp = File(dir, ".part-" + System.nanoTime())
            val ext = runCatching { fetchInto(url, temp) }.getOrNull()
            if (ext != null && temp.length() > 0) return temp to ext
            temp.delete()
        }
        return null
    }

    private fun text(url: String): String? = Http.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
        if (!r.isSuccessful) null else r.body?.string()
    }

    /** Fetches [url] into [out]: a single video, or an HLS rendition joined into one file. Returns the extension. */
    private fun fetchInto(url: String, out: File): String? {
        val path = url.substringBefore('?').lowercase()
        if (!path.endsWith(".m3u8")) {
            FileOutputStream(out).use { append(url, it) ?: return null }
            return "mp4"
        }
        var playlist = text(url) ?: return null
        var base = url
        if (!JmHls.isPlaylist(playlist)) return null
        if (JmHls.isMaster(playlist)) {
            val v = JmHls.pick(JmHls.variants(playlist, url)) ?: return null
            playlist = text(v.uri) ?: return null
            base = v.uri
        }
        val media = JmHls.media(playlist, base)
        if (media.encrypted || media.parts.isEmpty()) return null
        var total = 0L
        FileOutputStream(out).use { sink ->
            for (part in media.parts) {
                total += append(part, sink) ?: return null
                if (total > MAX_BYTES) return null
            }
            sink.fd.sync()
        }
        return if (media.parts.last().substringBefore('?').endsWith(".ts", ignoreCase = true)) "ts" else "mp4"
    }

    private fun append(url: String, sink: FileOutputStream): Long? =
        Http.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return null
            val body = r.body ?: return null
            var n = 0L
            body.byteStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    sink.write(buf, 0, read)
                    n += read
                    if (n > MAX_BYTES) return null
                }
            }
            n
        }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    // ---- Background check ----

    /** Once a day at most, on Wi-Fi while charging, checks every album that is due. */
    fun scheduleBackground(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresCharging(true)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<Check>(1, TimeUnit.DAYS).setConstraints(constraints).build(),
        )
    }

    /** One pass over the library: the first song of each album whose check is due. */
    suspend fun checkLibrary(context: Context, stop: () -> Boolean = { false }) {
        val songs = JmLocalLibrary.songs(context).filter { isLocal(it) }
        val now = System.currentTimeMillis()
        val firsts = songs.groupBy { albumKey(it.albumName, it.artist) ?: songKey(it.title, it.artist, null) }.values.map { it.first() }
        for (song in firsts) {
            if (stop() || !JmOnline.enabled.value || !JmOnline.onWifi()) return
            if (needsCheck(song, now)) refresh(song)
        }
    }

    class Check(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            if (!JmOnline.enabled.value || !AppSettings.animatedCanvas.value) return Result.success()
            checkLibrary(applicationContext) { isStopped }
            return Result.success()
        }
    }
}
