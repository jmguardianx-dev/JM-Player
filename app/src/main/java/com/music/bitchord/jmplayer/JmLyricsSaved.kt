package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The player's Saved lyrics row and Search all again (see [JmLyricsHooks]):
 * what the phone has for the playing song (the file, its .lrc, or lyrics
 * fetched earlier and kept), the richer of them.
 */
object JmLyricsSaved {
    private val lines = MutableStateFlow<List<LyricLine>?>(null)
    private var app: Context? = null

    private class Read(val uri: String, val at: Long, val lines: List<LyricLine>?)
    @Volatile private var lastRead: Read? = null

    /**
     * The song's own lyrics (the file, or its .lrc). A song change asks three
     * times within a second or two (the player, the Saved row, the kept-lyrics
     * check), so the last read is reused for a few seconds, and dropped when a
     * tag write lands.
     */
    suspend fun own(context: Context, uri: String): List<LyricLine>? {
        val now = System.currentTimeMillis()
        lastRead?.takeIf { it.uri == uri && now - it.at < REUSE_MS }?.let { return it.lines }
        val lines = runCatching { EmbeddedLyrics.forUri(context, uri) }.getOrNull()
        lastRead = Read(uri, now, lines)
        return lines
    }

    /** A tag write landed: the next read goes to the file. */
    fun forget() { lastRead = null }

    private const val REUSE_MS = 15_000L

    /** The richest lyrics on the phone for [localUri]: the file's own or the kept ones. */
    suspend fun best(localUri: String?): List<LyricLine>? = withContext(Dispatchers.IO) {
        val c = app ?: return@withContext null
        val uri = localUri ?: return@withContext null
        val own = own(c, uri)
        val kept = JmLyricsStore.load(uri)?.let { e -> EmbeddedLyrics.linesOf(e.words.ifBlank { e.lrc }) }
        listOfNotNull(own, kept).maxByOrNull(JmLyricsOrder::tier)
    }

    /** [source] found [lines]: its row says which kind they are. */
    fun found(source: com.music.bitchord.data.lyrics.LyricsSource, lines: List<LyricLine>) {
        val c = app ?: return
        val label = when (JmLyricsOrder.tier(lines)) {
            JmLyricsOrder.WORDS -> R.string.jm_lyrics_found_words
            JmLyricsOrder.LINES -> R.string.jm_lyrics_found_lines
            JmLyricsOrder.UNTIMED -> R.string.jm_lyrics_found_untimed
            else -> return
        }
        JmLyricsHooks.tiers.value = JmLyricsHooks.tiers.value + (source to c.getString(label))
    }

    /** A new song or a new search: no source has found anything yet. */
    fun clearFound() { JmLyricsHooks.tiers.value = emptyMap() }

    /** The song changed: reads what is saved for it, for the row. */
    fun track(scope: CoroutineScope, localUri: String?) {
        lines.value = null
        scope.launch { lines.value = best(localUri) }
    }

    /**
     * Wires the hooks to the view model: [show] puts saved lyrics on screen,
     * [refresh] asks every provider again. Keeps the row's state in step with
     * what is showing ([lyrics] with no [source] is the phone's own).
     */
    fun attach(
        context: Context,
        scope: CoroutineScope,
        lyrics: StateFlow<List<LyricLine>?>,
        source: StateFlow<Any?>,
        show: (List<LyricLine>) -> Unit,
        refresh: () -> Unit,
    ) {
        val c = context.applicationContext
        app = c
        JmTagWriter.whenSaved { forget() }
        JmLyricsHooks.refreshLabel = c.getString(R.string.jm_lyrics_refresh)
        JmLyricsHooks.refreshStatus = c.getString(R.string.jm_lyrics_refresh_sub)
        JmLyricsHooks.refreshingStatus = c.getString(R.string.jm_lyrics_refreshing)
        JmLyricsHooks.onSaved = { lines.value?.let(show) }
        JmLyricsHooks.onRefresh = refresh
        scope.launch {
            combine(lines, lyrics, source) { saved, showing, src ->
                val tier = saved?.let(JmLyricsOrder::tier) ?: JmLyricsOrder.NONE
                JmLyricsHooks.Saved(
                    label = c.getString(R.string.jm_lyrics_saved),
                    status = c.getString(
                        when (tier) {
                            JmLyricsOrder.WORDS -> R.string.jm_lyrics_tier_words
                            JmLyricsOrder.LINES -> R.string.jm_lyrics_tier_lines
                            JmLyricsOrder.UNTIMED -> R.string.jm_lyrics_tier_untimed
                            else -> R.string.jm_lyrics_tier_none
                        },
                    ),
                    available = tier > JmLyricsOrder.NONE,
                    current = tier > JmLyricsOrder.NONE && src == null && !showing.isNullOrEmpty(),
                )
            }.collect { JmLyricsHooks.saved.value = it }
        }
    }
}
