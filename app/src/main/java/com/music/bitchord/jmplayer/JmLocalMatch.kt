package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * The phone's songs, listed once and kept for a short while, for the pages
 * that look songs up in them (YouTube artist pages, see [JmLocalMatch]).
 * The Library's refresh button drops the copy.
 */
object JmLocalLibrary {
    private const val KEEP_MS = 120_000L
    private val lock = Mutex()
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var cached: List<Song>? = null
    @Volatile private var at = 0L
    @Volatile private var refreshing = false

    /**
     * The phone's songs. Only the first call waits on MediaStore: after that an
     * old copy is answered at once and re-read in the background, so a tap on
     * a YouTube page never waits on a scan of the whole library.
     */
    suspend fun songs(context: Context): List<Song> {
        val now = System.currentTimeMillis()
        cached?.let { copy ->
            if (now - at >= KEEP_MS && !refreshing) {
                refreshing = true
                val app = context.applicationContext
                refreshScope.launch { try { read(app) } finally { refreshing = false } }
            }
            return copy
        }
        return read(context.applicationContext)
    }

    private suspend fun read(context: Context): List<Song> = lock.withLock {
        cached?.takeIf { System.currentTimeMillis() - at < KEEP_MS }?.let { return it }
        val fresh = if (LocalMediaRepository.hasStoragePermission(context)) {
            runCatching { LocalMediaRepository.getLocalMusic(context) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        cached = fresh
        at = System.currentTimeMillis()
        fresh
    }

    fun invalidate() {
        cached = null
        at = 0L
    }
}

/**
 * YouTube's songs swapped for the copies on the phone.
 *
 * A song tapped on a YouTube page (an artist's top songs, an album) plays the
 * file on the phone when there is one, and YouTube's stream only when there is
 * not. A file counts as the same song when its title matches once brackets,
 * punctuation and case are set aside, it shares an artist with YouTube's
 * credit, and the two lengths are within a few seconds (when both are known).
 */
object JmLocalMatch {
    private const val MAX_LENGTH_GAP_S = 4

    private val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * [songs] with every one that has a copy on the phone replaced by that copy,
     * in place. When the tapped song ([selected]) stays a YouTube one, its
     * stream is asked for at once, while the queue is still being built, so
     * the player finds the address already in hand.
     */
    suspend fun preferLocal(context: Context, songs: List<Song>, selected: Int): List<Song> {
        if (!JmOffline.ENABLED || songs.all { it.localUri != null }) return songs
        val library = JmLocalLibrary.songs(context)
        val index = library.groupBy { titleKey(it.title) }
        val matched = if (library.isEmpty()) songs else songs.map { song -> if (song.localUri != null) song else find(song, index) ?: song }
        matched.getOrNull(selected)?.takeIf { it.localUri == null && it.videoId.isNotBlank() }?.let { song ->
            warmScope.launch { runCatching { StreamResolver.resolve(song.videoId) } }
        }
        return matched
    }

    /** The phone's copy of [song] among [library], or null. */
    internal fun find(song: Song, library: List<Song>): Song? = find(song, library.groupBy { titleKey(it.title) })

    private fun find(song: Song, index: Map<String, List<Song>>): Song? {
        val candidates = index[titleKey(song.title)].orEmpty()
        if (candidates.isEmpty()) return null
        val credits = buildSet {
            addAll(JmLocalLinks.credits(song.artist))
            song.artists.forEach { addAll(JmLocalLinks.credits(it.name)) }
        }
        val wanted = seconds(song.durationText)
        return candidates
            .filter { local ->
                val localCredits = JmLocalLinks.credits(local.artist) - "unknown artist" // an untagged file
                val sameArtist = credits.isEmpty() || localCredits.isEmpty() || credits.any { it in localCredits }
                val have = seconds(local.durationText)
                val sameLength = wanted == null || have == null || abs(wanted - have) <= MAX_LENGTH_GAP_S
                sameArtist && sameLength
            }
            .minByOrNull { local ->
                val have = seconds(local.durationText)
                if (wanted == null || have == null) Int.MAX_VALUE else abs(wanted - have)
            }
    }

    private val BRACKETS = Regex("""[(\[{][^)\]}]*[)\]}]""")
    private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")

    /** "Hukum (From \"Jailer\") [Official Audio]" and "hukum" give the same key. */
    internal fun titleKey(title: String): String {
        val plain = Normalizer.normalize(title, Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "")
        return plain.lowercase(Locale.ROOT).replace(BRACKETS, " ").replace(NOT_WORD, " ").trim()
    }

    /** "3:45" or "1:02:03" in seconds, or null. */
    internal fun seconds(text: String?): Int? {
        val parts = text?.trim()?.split(':')?.map { it.toIntOrNull() ?: return null } ?: return null
        if (parts.isEmpty() || parts.size > 3) return null
        return parts.fold(0) { total, part -> total * 60 + part }
    }
}
