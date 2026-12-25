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
import kotlinx.coroutines.async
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
        // release, pinned and picked were set by 1.3.0's Motion art tools; kept only
        // so old index files load and those clips can be removed (dropBorrowed).
        val release: String? = null,
        val pinned: Boolean = false,
        val picked: Boolean = false,
        // Set by 1.3.0's Motion art tools; no longer used.
        val lookedOthers: Long = 0,
        /** Picked by hand in the motion art tools (2.0): the weekly check leaves it alone. */
        val chosen: Boolean = false,
    )

    @Serializable
    data class Index(
        val albums: Map<String, Clip> = emptyMap(),
        val songs: Map<String, Clip> = emptyMap(),
        /** Clips picked by hand, by song file: "a:" and an [albums] key, or "s:" and a [songs] key. A file's pick plays whatever name a queue knows the song by. */
        val picks: Map<String, String> = emptyMap(),
    )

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

    private const val SAVE_PREFS = "jm_motion_save"
    private val _saveClips = MutableStateFlow(true)

    /**
     * Whether clips found for songs are saved on the phone (Settings > Online
     * and artwork). Off: the player streams them and nothing is stored; clips
     * picked by hand in Library health are still saved.
     */
    val saveClips: StateFlow<Boolean> = _saveClips.asStateFlow()

    fun setSaveClips(context: Context, on: Boolean) {
        _saveClips.value = on
        context.getSharedPreferences(SAVE_PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    fun init(context: Context) {
        app = context.applicationContext
        _index.value = runCatching { json.decodeFromString(Index.serializer(), indexFile(context).readText()) }.getOrDefault(Index())
        initSaveClips(context)
        dropBorrowed(context)
        if (JmOnline.enabled.value) scheduleBackground(context)
        scope.launch { runCatching { remuxSaved(context.applicationContext) } }
    }

    /**
     * The first start with this setting decides it once: on when clips are
     * already saved (an update over a phone that keeps them), off when there
     * are none (a new install, or a store emptied). After that it is the
     * listener's choice and updates leave it alone.
     */
    private fun initSaveClips(context: Context) {
        val prefs = context.getSharedPreferences(SAVE_PREFS, Context.MODE_PRIVATE)
        if (prefs.contains("on")) { _saveClips.value = prefs.getBoolean("on", true); return }
        val idx = _index.value
        val have = (idx.albums.values + idx.songs.values).any { it.file != null } ||
            folders(context).any { dir -> runCatching { dir.listFiles()?.any { it.isFile && !it.name.startsWith(".") } }.getOrNull() == true }
        setSaveClips(context, have)
    }

    /**
     * Clips saved before 1.4.0 are the stream's pieces joined, slow to start
     * and sometimes not starting at all; each is rewritten once as a plain MP4
     * (see [JmMotionRemux]) and the index pointed at it.
     */
    private suspend fun remuxSaved(context: Context) = lock.withLock {
        val names = (_index.value.albums.values + _index.value.songs.values).mapNotNull { it.file }.toSet()
        var changed = false
        val prefs = context.getSharedPreferences("jm_motion_remux", Context.MODE_PRIVATE)
        val failed = prefs.getStringSet("failed", emptySet()).orEmpty()
        for (name in names) {
            if (name in failed) continue // tried before and couldn't be read; plays as it is
            val file = fileOf(name) ?: continue
            if (!JmMotionRemux.needs(file)) continue
            val temp = File(file.parentFile, ".remux-" + System.nanoTime() + ".mp4")
            if (!JmMotionRemux.remux(file, temp)) {
                prefs.edit().putStringSet("failed", prefs.getStringSet("failed", emptySet()).orEmpty() + name).apply()
                continue
            }
            val target = if (file.extension.equals("mp4", ignoreCase = true)) file else unique(file.parentFile!!, file.nameWithoutExtension, "mp4")
            if (target == file) file.delete()
            if (!temp.renameTo(target)) { temp.delete(); continue }
            if (target != file) {
                file.delete()
                val idx = _index.value
                _index.value = idx.copy(
                    albums = idx.albums.mapValues { (_, c) -> if (c.file == name) c.copy(file = target.name) else c },
                    songs = idx.songs.mapValues { (_, c) -> if (c.file == name) c.copy(file = target.name) else c },
                )
                known.remove(name)
            }
            changed = true
        }
        if (changed) save(context)
    }

    /**
     * Since 1.3.1 the Motion art tools only search and show. Clips that 1.3.0
     * took from another release or that were picked by hand are removed, with
     * their files; the automatic check looks for the tagged release again.
     */
    private fun dropBorrowed(context: Context) {
        val idx = _index.value
        fun borrowed(c: Clip) = c.pinned || c.picked || c.release != null || c.lookedOthers != 0L
        if ((idx.albums.values + idx.songs.values).none(::borrowed)) return
        val gone = (idx.albums.values + idx.songs.values).filter { it.pinned || it.picked || it.release != null }.mapNotNull { it.file }.toSet()
        _index.value = idx.copy(
            albums = idx.albums.mapValues { (_, c) -> if (borrowed(c)) clean(c) else c },
            songs = idx.songs.mapValues { (_, c) -> if (borrowed(c)) clean(c) else c },
        )
        gone.forEach(::dropIfUnused)
        save(context)
    }

    /** A clip from another release goes; the tagged release's own clip stays, without the old marks. */
    private fun clean(c: Clip): Clip =
        if (c.pinned || c.picked || c.release != null) Clip() else c.copy(lookedOthers = 0)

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

    /** Clip files already found on this run, so painting a saved clip doesn't ask the storage again each time. */
    private val known = java.util.concurrent.ConcurrentHashMap<String, File>()

    /**
     * Names looked for and not found, with when, so painting doesn't ask the
     * storage again on every frame. A miss is only trusted for [MISS_MS]: a
     * clip saved under that name later (download, Use this clip, a restore,
     * storage access granted) must play without restarting the app. In 2.1.0
     * a miss was kept for the whole run, so such clips never played.
     */
    private val missed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val MISS_MS = 30_000L

    private fun fileOf(name: String?): File? {
        val c = app ?: return null
        name ?: return null
        known[name]?.let { return it }
        val now = System.currentTimeMillis()
        missed[name]?.let { if (now - it < MISS_MS) return null }
        val found = folders(c).map { File(it, name) }.firstOrNull { runCatching { it.isFile }.getOrDefault(false) }
        if (found != null) { known[name] = found; missed.remove(name) } else missed[name] = now
        return found
    }

    /** How many clip files the index points at, and their size in bytes. */
    fun usage(): Pair<Int, Long> {
        val idx = _index.value
        val files = (idx.albums.values + idx.songs.values).mapNotNull { it.file }.toSet().mapNotNull(::fileOf)
        return files.size to files.sumOf { it.length() }
    }

    // ---- Looking up ----

    internal fun art(clip: Clip?, song: Song): CanvasArtwork? {
        val file = fileOf(clip?.file) ?: return null
        return CanvasArtwork(
            url = Uri.fromFile(file).toString(),
            title = song.title,
            artist = song.artist,
            album = song.albumName,
            source = if (clip?.source == CanvasSource.APPLE.name) CanvasSource.APPLE else CanvasSource.OTHER,
        )
    }

    /** The saved clip a song plays, and whether it is its album's (else its own). */
    class Playing(val clip: Clip, val ofAlbum: Boolean)

    /** The index's name for [song]; an album MediaStore doesn't know counts as none, as when it's saved. */
    internal fun keyOf(song: Song): String =
        songKey(song.title, song.artist, song.albumName?.takeUnless { JmLibraryScan.unknown(it) })

    /** What [song] plays from the store: its own clip, else its album's. */
    internal fun playing(song: Song, index: Index = _index.value, onPhone: (Clip?) -> Boolean = ::hasFile): Playing? =
        picked(song, index)?.takeIf { onPhone(it.clip) }
            ?: index.songs[keyOf(song)]?.takeIf(onPhone)?.let { Playing(it, false) }
            ?: albumKey(song.albumName, song.artist)?.let { index.albums[it] }?.takeIf(onPhone)?.let { Playing(it, true) }

    private fun picked(song: Song, index: Index): Playing? {
        val pick = song.localPath?.let { index.picks[it] } ?: return null
        val key = pick.drop(2)
        return if (pick.startsWith("a:")) index.albums[key]?.let { Playing(it, true) } else index.songs[key]?.let { Playing(it, false) }
    }

    /** After a tag write: names are read again, and a file moved to another album lets go of its old album's pick. */
    internal fun afterTagWrite(song: Song) {
        val path = song.localPath ?: return
        byTags.remove(path)
        val c = app ?: return
        scope.launch {
            lock.withLock {
                val idx = _index.value
                val pick = idx.picks[path] ?: return@withLock
                if (!pick.startsWith("a:") || pick.drop(2) == albumKey(song.albumName, song.artist)) return@withLock
                _index.value = idx.copy(picks = idx.picks - path)
                save(c)
                JmClips.changed()
            }
        }
    }

    /**
     * Songs as their files' tags name them, by path. A saved queue or a
     * playlist keeps the names a song had when it was added, and MediaStore
     * reads an edited file only later, while Library health saves clips under
     * the file's own tags: without this the player looked under the old name
     * and found nothing.
     */
    private val byTags = java.util.concurrent.ConcurrentHashMap<String, Song>()

    private fun tagged(song: Song): Song? = song.localPath?.let { byTags[it] }

    /** Reads [song]'s names from its file; the song itself when it has no readable tags. */
    private suspend fun readTags(song: Song): Song = withContext(Dispatchers.IO) {
        val path = song.localPath?.takeIf { it.isNotBlank() } ?: return@withContext song
        val info = runCatching { File(path).takeIf { it.isFile && JmFlacTags.taggable(path) }?.let(JmFlacTags::info) }.getOrNull()
            ?: return@withContext song
        song.copy(
            title = info.get("TITLE")?.takeIf { it.isNotBlank() } ?: song.title,
            artist = info.get("ARTIST")?.takeIf { it.isNotBlank() } ?: song.artist,
            albumName = info.get("ALBUM")?.takeIf { it.isNotBlank() } ?: song.albumName,
        ).also { byTags[path] = it }
    }

    /** The saved clip for [song]: its own, else its album's. Never goes online. */
    fun local(song: Song): CanvasArtwork? {
        if (!isLocal(song)) return null
        return (playing(song) ?: tagged(song)?.let { playing(it) })?.let { art(it.clip, song) }
    }

    /**
     * A clip found for [song] but not saved (saving is off): streamed from
     * where it was found, while JM Player may go online.
     */
    private fun remote(song: Song): CanvasArtwork? {
        if (!isLocal(song) || !JmOnline.allowed()) return null
        val idx = _index.value
        val clip = idx.songs[keyOf(song)]?.takeIf { it.url != null }
            ?: albumKey(song.albumName, song.artist)?.let { idx.albums[it] }?.takeIf { it.url != null }
            ?: return null
        return CanvasArtwork(
            url = clip.url!!,
            title = song.title,
            artist = song.artist,
            album = song.albumName,
            source = if (clip.source == CanvasSource.APPLE.name) CanvasSource.APPLE else CanvasSource.OTHER,
        )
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
        return (a != null && old(idx.albums[a], now)) || old(idx.songs[keyOf(song)], now)
    }

    /** Clips found online on this run for songs whose clip isn't saved yet: played from the internet meanwhile. */
    private val streaming = java.util.concurrent.ConcurrentHashMap<String, CanvasArtwork>()

    /** For the player's "paint at once" (CanvasRepository.cached hook): the saved clip, else one being streamed. */
    fun cached(song: Song): CanvasArtwork? {
        val key = songKey(song.title, song.artist, song.albumName)
        if (isLocal(song)) JmMotionTiming.asked(key, song.title)
        val have = local(song)
        have?.let { JmMotionTiming.found(key, it.url, saved = true) }
        return have ?: (streaming[key] ?: remote(song) ?: tagged(song)?.let(::remote))?.also { JmMotionTiming.found(key, it.url, saved = false) }
    }

    /**
     * For the player (CanvasRepository hook): the saved clip at once, with a
     * check in the background when it's due. With nothing saved yet (and
     * JM Player allowed online) the clip is looked up (song and album at
     * once) and handed over to stream straight away, while it downloads into
     * the store in the background. Before, the player waited for the whole
     * download, which was the slow first showing.
     */
    suspend fun canvasFor(asked: Song): CanvasArtwork? {
        val key = songKey(asked.title, asked.artist, asked.albumName)
        JmMotionTiming.asked(key, asked.title)
        // Nothing under the names the player has: look, and search, under the ones in the file.
        val first = local(asked)
        val song = if (first == null && isLocal(asked)) readTags(asked) else asked
        val have = first ?: local(song)
        have?.let { JmMotionTiming.found(key, it.url, saved = true) }
        if (!JmOnline.allowed() || !needsCheck(song)) return have ?: streaming[key] ?: remote(song)
        if (have != null) {
            scope.launch { refresh(song) }
            return have
        }
        val album = song.albumName?.takeUnless { JmLibraryScan.unknown(it) }
        val found = withContext(Dispatchers.IO) {
            kotlinx.coroutines.coroutineScope {
                val own = async { searchSong(song.title, song.artist, album) }
                val albums = async { album?.let { searchAlbum(it, song.artist) } }
                own.await() ?: albums.await()
            }
        }
        scope.launch {
            refresh(song)
            if (local(song) != null) streaming.remove(key)
        }
        found?.let {
            streaming[key] = it
            JmMotionTiming.found(key, it.url, saved = false)
        }
        return found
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

    // ---- Checking the sources ----

    private fun firstHit(vararg sources: () -> CanvasArtwork?, accept: (CanvasArtwork) -> Boolean): CanvasArtwork? {
        for (source in sources) {
            val found = runCatching { source() }.getOrNull() ?: continue
            if (accept(found)) return found
        }
        return null
    }

    /**
     * Lookups from the last half hour, so the player's quick look and the
     * download after it ask the sources once between them.
     */
    private val looked = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, CanvasArtwork?>>()
    private const val LOOK_MS = 30L * 60 * 1000

    private fun remembered(key: String, fresh: Boolean, find: () -> CanvasArtwork?): CanvasArtwork? {
        val now = System.currentTimeMillis()
        if (!fresh) looked[key]?.takeIf { now - it.first < LOOK_MS }?.let { return it.second }
        return find().also { looked[key] = now to it }
    }

    private fun searchAlbum(album: String, artist: String, fresh: Boolean = false): CanvasArtwork? =
        remembered("a|$album|$artist", fresh) {
            firstHit(
                { AppleMusicCanvas.searchAlbum(album, artist) },
                { TidalCanvas.searchAlbum(album, artist) },
                { CommunityCanvas.searchAlbum(album, artist) },
            ) { it.matches(album, artist, album) }
        }

    private fun searchSong(title: String, artist: String, album: String?, fresh: Boolean = false): CanvasArtwork? =
        remembered("s|$title|$artist|$album", fresh) {
            firstHit(
                { AppleMusicCanvas.search(title, artist, album) },
                { TidalCanvas.search(title, artist, album) },
                { CommunityCanvas.search(title, artist, album) },
            ) { it.matches(title, artist, album) }
        }

    suspend fun refreshAlbum(album: String, artist: String, force: Boolean = false, save: Boolean = force || saveClips.value) = withContext(Dispatchers.IO) {
        val c = app ?: return@withContext
        lock.withLock {
            val key = albumKey(album, artist) ?: return@withLock
            val prior = _index.value.albums[key]
            if (!force && !old(prior, System.currentTimeMillis())) return@withLock
            val clip = store(c, prior, searchAlbum(album, artist, force), "$album - $artist", save)
            put(albums = mapOf(key to clip))
            dropIfUnused(prior?.file)
            save(c)
        }
    }

    /**
     * Saves [found] as [album]'s clip: the finder's look found it on the
     * album's own release (the one its tag names), where the player's search
     * hadn't. True when the clip is on the phone afterwards.
     */
    suspend fun saveAlbum(album: String, artist: String, found: CanvasArtwork): Boolean = withContext(Dispatchers.IO) {
        val c = app ?: return@withContext false
        lock.withLock {
            val key = albumKey(album, artist) ?: return@withLock false
            val prior = _index.value.albums[key]
            if (hasFile(prior)) return@withLock true
            val clip = store(c, prior, found, "$album - $artist")
            put(albums = mapOf(key to clip))
            if (prior?.file != clip.file) dropIfUnused(prior?.file)
            save(c)
            hasFile(clip)
        }
    }

    /**
     * Makes [found] the clip for an album ([album] set) or one song, chosen by
     * hand: downloaded in full, then it replaces what was saved, the old file is
     * deleted when nothing else uses it, and for an album the clips its songs
     * had of their own go too, so the album plays one clip and keeps one file.
     * [songKeys] are the album's songs and [paths] the files it is picked for; [songAlbum] is a single song's album tag. True when the new clip is on the phone.
     */
    suspend fun useClip(album: String?, artist: String, title: String, found: CanvasArtwork, songKeys: List<String>, songAlbum: String? = null, paths: List<String> = emptyList()): Boolean =
        withContext(Dispatchers.IO) {
            val c = app ?: return@withContext false
            lock.withLock {
                val aKey = album?.let { albumKey(it, artist) }
                val sKey = songKey(title, artist, songAlbum)
                val prior = if (aKey != null) _index.value.albums[aKey] else _index.value.songs[sKey]
                // A fresh download even when the url matches: a hand pick always ends with this clip.
                val clip = store(c, prior?.copy(url = null), found, listOfNotNull(album, artist, title.takeIf { album == null }).joinToString(" - "))
                    .copy(chosen = true)
                if (!hasFile(clip)) return@withLock false
                if (aKey != null) {
                    put(albums = mapOf(aKey to clip))
                    val idx = _index.value
                    val gone = songKeys.mapNotNull { k -> idx.songs[k]?.file }
                    _index.value = idx.copy(songs = idx.songs.mapValues { (k, v) -> if (k in songKeys) Clip(checked = v.checked, chosen = true) else v })
                    gone.forEach(::dropIfUnused)
                } else {
                    put(songs = mapOf(sKey to clip))
                }
                val pick = if (aKey != null) "a:$aKey" else "s:$sKey"
                _index.value = _index.value.let { it.copy(picks = it.picks + paths.associateWith { pick }) }
                if (prior?.file != clip.file) dropIfUnused(prior?.file)
                save(c)
                JmClips.changed(picked = true)
                true
            }
        }

    enum class Source { APPLE, TIDAL, COMMUNITY, UNKNOWN }

    /** Where a saved clip came from, read from the address it was downloaded from. */
    fun sourceOf(clip: Clip?): Source {
        val url = clip?.url ?: return Source.UNKNOWN
        return when {
            clip.source == CanvasSource.APPLE.name || "mzstatic.com" in url || "apple.com" in url -> Source.APPLE
            "tidal.com" in url -> Source.TIDAL
            "workers.dev" in url || "vivimusicanvas" in url -> Source.COMMUNITY
            else -> Source.UNKNOWN
        }
    }

    /** Checks [song]'s album and the song itself when due (or always with [force]). */
    suspend fun refresh(song: Song, force: Boolean = false, save: Boolean = force || saveClips.value) = withContext(Dispatchers.IO) {
        val c = app ?: return@withContext
        if (!isLocal(song)) return@withContext
        lock.withLock {
            val now = System.currentTimeMillis()
            val title = song.title
            val artist = song.artist
            val album = song.albumName?.takeUnless { JmLibraryScan.unknown(it) }
            val aKey = albumKey(album, artist)
            var albumClip = aKey?.let { _index.value.albums[it] }
            if (aKey != null && album != null && albumClip?.chosen != true && (force || old(albumClip, now))) {
                val prior = albumClip
                albumClip = store(c, prior, searchAlbum(album, artist, force), "$album - $artist", save)
                put(albums = mapOf(aKey to albumClip))
                dropIfUnused(prior?.file)
            }
            val sKey = songKey(title, artist, album)
            val priorSong = _index.value.songs[sKey]
            if (priorSong?.chosen != true && (force || old(priorSong, now))) {
                val found = searchSong(title, artist, album, force)
                val sameAsAlbum = found != null && albumClip?.url != null &&
                    (found.url == albumClip.url || found.fallbackUrl == albumClip.url)
                var clip = if (found == null || sameAsAlbum) {
                    (priorSong ?: Clip()).copy(checked = now)
                } else {
                    store(c, priorSong, found, listOfNotNull(album, artist, title).joinToString(" - "), save)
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
    private fun store(context: Context, prior: Clip?, found: CanvasArtwork?, name: String, save: Boolean = true): Clip {
        val now = System.currentTimeMillis()
        val base = (prior ?: Clip()).copy(checked = now)
        found ?: return base
        if (prior?.url == found.url && fileOf(prior.file) != null) return base
        // Saving is off: keep where the clip is, so the player can stream it; nothing is downloaded.
        if (!save) return base.copy(url = found.url, source = found.source.name)
        var (temp, ext) = download(context, found) ?: return base
        val hash = sha256(temp) // of the download, so an unchanged clip is still recognised next check
        if (JmMotionRemux.needs(temp)) {
            val plain = File(temp.parentFile, temp.name + ".mp4")
            if (JmMotionRemux.remux(temp, plain)) {
                temp.delete()
                temp = plain
                ext = "mp4"
            }
        }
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
        missed.clear() // a clip just saved may carry a name looked for before
        val idx = _index.value
        _index.value = idx.copy(albums = idx.albums + albums, songs = idx.songs + songs)
        JmClips.changed()
    }

    /** Deletes [name] when no album or song points at it any more. */
    private fun dropIfUnused(name: String?) {
        name ?: return
        val idx = _index.value
        if ((idx.albums.values + idx.songs.values).any { it.file == name }) return
        fileOf(name)?.delete()
        known.remove(name)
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
