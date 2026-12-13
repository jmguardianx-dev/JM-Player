package com.music.bitchord.jmplayer

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

/**
 * Auto playlists (SCOPE.md, Playlists), kept up to date on their own: Recently
 * added, Most played, Never played, and one per genre from the files' tags.
 *
 * They are ordinary phone playlists under fixed ids, rewritten whole when the
 * app starts and when the Library is refreshed. Deleting one turns it off: it
 * isn't made again.
 */
object JmAutoPlaylists {
    const val RECENT = "auto_recent"
    const val MOST = "auto_most"
    const val NEVER = "auto_never"
    const val GENRE_PREFIX = "auto_genre_"

    private const val PREFS = "jm_auto_playlists"
    private const val KEY_MADE = "made"
    private const val LIMIT = 100
    /** A genre needs this many songs to get a playlist. */
    private const val MIN_GENRE = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    data class Built(val id: String, val title: String, val songs: List<Song>)

    fun isAuto(id: String): Boolean = id == RECENT || id == MOST || id == NEVER || id.startsWith(GENRE_PREFIX)

    /** Rebuilds them in the background. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { rebuild(app) } }
    }

    private suspend fun rebuild(context: Context) = lock.withLock {
        val songs = JmLocalLibrary.songs(context)
        if (songs.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val made = prefs.getStringSet(KEY_MADE, emptySet()).orEmpty()
        val present = OfflinePlaylists.playlists.value.mapTo(HashSet()) { it.id }
        // Made before and gone now: the listener deleted it.
        val dismissed = made.filter { it !in present }.toSet()
        val built = build(
            songs = songs,
            playCount = { JmPlayCounts.of(it)?.count ?: 0 },
            genres = genres(context),
            titles = Titles(
                recent = context.getString(R.string.jm_auto_recent),
                most = context.getString(R.string.jm_auto_most),
                never = context.getString(R.string.jm_auto_never),
                genre = { context.getString(R.string.jm_auto_genre, it) },
            ),
        ).filter { it.id !in dismissed }
        for (b in built) OfflinePlaylists.jmPut(b.id, b.title, b.songs)
        val builtIds = built.mapTo(HashSet()) { it.id }
        // Genres that no longer have enough songs.
        OfflinePlaylists.jmDrop(present.filter { it.startsWith(GENRE_PREFIX) && it !in builtIds }.toSet())
        prefs.edit().putStringSet(KEY_MADE, (builtIds + dismissed)).apply()
    }

    data class Titles(val recent: String, val most: String, val never: String, val genre: (String) -> String)

    internal fun build(
        songs: List<Song>,
        playCount: (Song) -> Int,
        genres: Map<String, String>,
        titles: Titles,
    ): List<Built> {
        val out = ArrayList<Built>()
        val recent = songs.filter { it.localDateAddedSeconds != null }
            .sortedByDescending { it.localDateAddedSeconds }.take(LIMIT)
        out += Built(RECENT, titles.recent, recent)
        val counted = songs.map { it to playCount(it) }
        out += Built(MOST, titles.most, counted.filter { it.second > 0 }.sortedByDescending { it.second }.take(LIMIT).map { it.first })
        out += Built(NEVER, titles.never, counted.filter { it.second == 0 }.map { it.first }.sortedBy { it.title.lowercase(Locale.ROOT) })
        if (genres.isNotEmpty()) {
            val byGenre = HashMap<String, MutableList<Song>>()
            val names = HashMap<String, String>()
            for (song in songs) {
                val raw = genres[song.localPath ?: continue] ?: continue
                for (g in raw.split(';', '/', ',').map { it.trim() }.filter { it.isNotEmpty() }) {
                    val key = g.lowercase(Locale.ROOT)
                    names.putIfAbsent(key, g)
                    byGenre.getOrPut(key) { ArrayList() } += song
                }
            }
            byGenre.filterValues { it.size >= MIN_GENRE }.toSortedMap().forEach { (key, list) ->
                out += Built(GENRE_PREFIX + key.replace(Regex("[^a-z0-9]+"), "_"), titles.genre(names.getValue(key)), list.sortedBy { it.title.lowercase(Locale.ROOT) })
            }
        }
        return out
    }

    /** File path to genre tag, from Android's media library (Android 11 and later). */
    private fun genres(context: Context): Map<String, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyMap()
        val out = HashMap<String, String>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.GENRE),
                "${MediaStore.Audio.Media.GENRE} IS NOT NULL", null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    val genre = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    out[path] = genre
                }
            }
        }
        return out
    }
}
