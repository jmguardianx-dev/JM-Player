package com.music.bitchord.jmplayer

import android.content.Context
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
 * added and Never played. (Until 1.2.1 there was also one per genre; the owner
 * asked for them gone. Old ones are deleted by hand. Most played went in 1.4.0:
 * the owner said Replay already covers it.)
 *
 * They are ordinary phone playlists under fixed ids, rewritten whole when the
 * app starts and when the Library is refreshed. Deleting one turns it off: it
 * isn't made again.
 */
object JmAutoPlaylists {
    const val RECENT = "auto_recent"
    /** Most played, until 1.4.0: deleted once by [rebuild]. */
    const val MOST = "auto_most"
    const val NEVER = "auto_never"
    /** Genre playlists made before 1.2.1. No longer made; old ones stay until deleted by hand. */
    const val GENRE_PREFIX = "auto_genre_"

    private const val PREFS = "jm_auto_playlists"
    private const val KEY_MADE = "made"
    /** 1.4.0: Most played deleted, Never played made again even if it was deleted before. */
    private const val KEY_V140 = "v140"
    private const val LIMIT = 100

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    data class Built(val id: String, val title: String, val songs: List<Song>)

    fun isAuto(id: String): Boolean = id == RECENT || id == NEVER

    private var playsJob: kotlinx.coroutines.Job? = null

    /** A play was counted: Never played is rebuilt shortly after (several plays, one rebuild). */
    fun playsChanged(context: Context) {
        val app = context.applicationContext
        playsJob?.cancel()
        playsJob = scope.launch {
            kotlinx.coroutines.delay(10_000)
            runCatching { rebuild(app) }
        }
    }

    /** Rebuilds them in the background. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { rebuild(app) } }
    }

    private suspend fun rebuild(context: Context): Unit = lock.withLock {
        kotlinx.coroutines.withTimeoutOrNull(10_000) { JmPlayCounts.loaded.await() } // counts first, or Never played lists everything
        val songs = JmLocalLibrary.songs(context)
        if (songs.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_V140, false)) {
            OfflinePlaylists.jmDrop(setOf(MOST))
            val kept = prefs.getStringSet(KEY_MADE, emptySet()).orEmpty() - setOf(MOST, NEVER)
            prefs.edit().putStringSet(KEY_MADE, kept).putBoolean(KEY_V140, true).apply()
        }
        val made = prefs.getStringSet(KEY_MADE, emptySet()).orEmpty()
        val present = OfflinePlaylists.playlists.value.mapTo(HashSet()) { it.id }
        // Made before and gone now: the listener deleted it.
        val dismissed = made.filter { it !in present }.toSet()
        val built = build(
            songs = songs,
            playCount = { JmPlayCounts.of(it)?.count ?: 0 },
            titles = Titles(
                recent = context.getString(R.string.jm_auto_recent),
                never = context.getString(R.string.jm_auto_never),
            ),
        ).filter { it.id !in dismissed }
        for (b in built) OfflinePlaylists.jmPut(b.id, b.title, b.songs)
        val builtIds = built.mapTo(HashSet()) { it.id }
        // Genre playlists from before 1.2.1 are left alone: the owner deletes them by hand
        // (the automatic delete was taken out while 1.2.1's launch crash is looked into).
        prefs.edit().putStringSet(KEY_MADE, (builtIds + dismissed.filterNot { it.startsWith(GENRE_PREFIX) })).apply()
    }

    data class Titles(val recent: String, val never: String)

    internal fun build(
        songs: List<Song>,
        playCount: (Song) -> Int,
        titles: Titles,
    ): List<Built> {
        val out = ArrayList<Built>()
        val recent = songs.filter { it.localDateAddedSeconds != null }
            .sortedByDescending { it.localDateAddedSeconds }.take(LIMIT)
        out += Built(RECENT, titles.recent, recent)
        val counted = songs.map { it to playCount(it) }
        out += Built(NEVER, titles.never, counted.filter { it.second == 0 }.map { it.first }.sortedBy { it.title.lowercase(Locale.ROOT) })
        return out
    }
}
