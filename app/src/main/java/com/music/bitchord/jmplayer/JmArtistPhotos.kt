package com.music.bitchord.jmplayer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.AppleArtistPhotos
import com.music.bitchord.data.AppleCatalogue
import com.music.bitchord.data.Http
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/**
 * Artist photos for the Library's Artists tab and artist pages: a current
 * portrait of the artist, never an album cover.
 *
 * Apple Music first: its artist portrait, taken only when that Apple artist
 * shares a song or album title with the artist's songs on the phone
 * ([AppleArtistPhotos]), so a namesake's face is never used. YouTube Music's
 * artist picture next, when its name is exactly the artist's. The picture is
 * saved on the phone (`files/jm_artists/`), so it shows offline; a miss is
 * tried again after [RETRY_MS].
 *
 * Fetched only with Online on (see [JmNet]), when the Artists tab is opened,
 * for artists without a photo yet.
 */
object JmArtistPhotos {
    @Serializable
    private data class Kept(val file: String = "", val source: String = "", val checked: Long = 0L)

    private const val RETRY_MS = 30L * 24 * 60 * 60 * 1000
    private const val SIZE = 800
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dir: File? = null
    private var index: File? = null
    @Volatile private var kept: Map<String, Kept> = emptyMap()
    private var job: Job? = null

    private val _version = MutableStateFlow(0)
    /** Bumps when a photo arrives, so lists showing artists rebuild. */
    val version: StateFlow<Int> = _version.asStateFlow()

    fun init(context: Context) {
        if (dir != null) return
        val d = File(context.filesDir, "jm_artists").apply { mkdirs() }
        dir = d
        index = File(d, "index.json")
        kept = runCatching { json.decodeFromString<Map<String, Kept>>(index!!.readText()) }.getOrDefault(emptyMap())
    }

    private fun key(name: String) = AppleCatalogue.matchKey(name)

    /** The saved photo of [artist] as a file URI, or null. */
    fun photo(artist: String): String? {
        val k = kept[key(artist)] ?: return null
        if (k.file.isEmpty()) return null
        val f = File(dir ?: return null, k.file)
        return if (f.isFile) "file://" + f.absolutePath else null
    }

    /**
     * Looks up photos for the artists in [songs] that have none yet (or whose
     * last miss is old), two at a time, in the background. [force] looks every
     * artist up again.
     */
    fun fetchMissing(context: Context, songs: List<Song>, force: Boolean = false) {
        init(context.applicationContext)
        if (job?.isActive == true || !JmOnline.allowed()) return
        // The names the Artists tab shows: a joint credit is looked up per artist, not as one name.
        val byArtist = JmArtistSplit.groups(songs.filter { it.artist.isNotBlank() && !JmLibraryScan.unknown(it.artist) }).toMap()
        val now = System.currentTimeMillis()
        val todo = byArtist.filter { (name, _) ->
            val k = kept[key(name)]
            force || k == null || (k.file.isEmpty() && now - k.checked > RETRY_MS) ||
                (k.file.isNotEmpty() && !File(dir!!, k.file).isFile)
        }
        if (todo.isEmpty()) return
        job = scope.launch {
            val gate = Semaphore(2)
            todo.entries.chunked(8).forEach { chunk ->
                if (!isActive || !JmOnline.allowed()) return@launch
                chunk.map { (name, list) -> async { gate.withPermit { name to find(name, list) } } }
                    .awaitAll()
                    .forEach { (name, found) ->
                        kept = kept + (key(name) to (found ?: Kept(checked = System.currentTimeMillis())))
                    }
                save()
                _version.value++
            }
        }
    }

    /** Apple, then YouTube; the picture saved on the phone. Null when neither has one. */
    private suspend fun find(name: String, songs: List<Song>): Kept? {
        val titles = (songs.map { it.title } + songs.mapNotNull { it.albumName }).distinct()
        val apple = runCatching { AppleArtistPhotos.photoFor(name) { titles } }.getOrNull()
            ?.let(::appleAt)
        apple?.let { url -> download(name, url)?.let { return Kept(it, "Apple Music", System.currentTimeMillis()) } }
        val youtube = runCatching {
            YtMusicRepository.search(name, SearchFilter.ARTISTS).getOrNull().orEmpty()
                .filterIsInstance<SearchResult.Browse>()
                .map { it.item }
                .firstOrNull { it.type == BrowseType.ARTIST && key(it.title) == key(name) && it.thumbnailUrl != null }
                ?.thumbnailUrl?.artworkAt(SIZE)
        }.getOrNull()
        youtube?.let { url -> download(name, url)?.let { return Kept(it, "YouTube Music", System.currentTimeMillis()) } }
        return null
    }

    /** Apple's photo template at [SIZE], cropped square. */
    internal fun appleAt(url: String): String {
        val cut = url.lastIndexOf('/')
        return if (cut < 0) url else url.substring(0, cut + 1) + "${SIZE}x${SIZE}cc.jpg"
    }

    private fun download(name: String, url: String): String? = runCatching {
        val d = dir ?: return null
        val bytes = Http.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) null else r.body?.bytes()
        } ?: return null
        if (bytes.size < 1024) return null
        val file = sha1(key(name)) + ".jpg"
        val tmp = File(d, "$file.tmp")
        tmp.writeBytes(bytes)
        val out = File(d, file)
        if (!tmp.renameTo(out)) { out.delete(); tmp.renameTo(out) }
        file
    }.getOrNull()

    private fun save() {
        val f = index ?: return
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(kept))
            tmp.renameTo(f)
        }
    }

    /** How many artists have a saved photo. */
    fun count(): Int = kept.values.count { it.file.isNotEmpty() }

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}

/**
 * For the Library's groups: on the Artists tab, looks up photos still missing
 * (with Online on), and returns the photo store's version, so the list
 * rebuilds as they arrive.
 */
@androidx.compose.runtime.Composable
fun JmArtistPhotosHook(tab: com.music.bitchord.ui.screens.LocalFolderTab, songs: List<Song>): Int {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version by JmArtistPhotos.version.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(tab, songs.size) {
        if (tab == com.music.bitchord.ui.screens.LocalFolderTab.ARTISTS) JmArtistPhotos.fetchMissing(context, songs)
    }
    return version
}
