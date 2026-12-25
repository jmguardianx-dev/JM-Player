package com.music.bitchord.jmplayer

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings

/**
 * The lyrics the lock screen player shows, found in the same order as Now
 * Playing: the song file's own (or its .lrc), the ones fetched before and kept
 * on the phone, and only then online, when online lyrics are on.
 */
object JmLockLyrics {

    /** [lines] found so far, and whether the lookup has finished. */
    class State(val lines: List<LyricLine>?, val checked: Boolean)

    /** Whether the song's [own] lyrics end the search, so nothing is asked online. */
    internal fun ownIsEnough(own: List<LyricLine>?, settled: Boolean): Boolean =
        own != null && EmbeddedLyrics.isSynced(own) && (!JmLyricsOrder.lookForWords(own) || settled)

    @Composable
    fun rememberLyrics(song: Song, durationMs: Long): State {
        val context = LocalContext.current.applicationContext
        var state by remember(song.videoId) { mutableStateOf(State(null, false)) }
        // The length arrives a beat after the song; an online match needs it.
        LaunchedEffect(song.videoId, durationMs > 0L) {
            find(context, song, durationMs) { state = it }
        }
        return state
    }

    private suspend fun find(context: Context, song: Song, durationMs: Long, show: (State) -> Unit) {
        val sources = AppSettings.lyricsSources.value
        if (!AppSettings.syncedLyrics.value || sources.isEmpty()) return show(State(null, true))
        val uri = song.localUri
        val own = uri?.let { JmLyricsSaved.own(context, it) }
        if (own == null || JmLyricsOrder.lookForWords(own)) {
            JmLyricsStore.wordsFor(uri)?.let { return show(State(it, true)) }
        }
        if (ownIsEnough(own, JmLyricsStore.settled(uri))) return show(State(own, true))
        if (own != null) show(State(own, true))
        if (JmOnline.blocked() ||
            JmNoLyrics.isInstrumentalUri(context, uri) ||
            own != null && JmNoLyrics.isInstrumentalText(own)
        ) return show(State(own, true))
        if (durationMs <= 0L) return
        val found = LyricsRepository.lyrics(
            videoId = song.videoId,
            title = song.title,
            artist = song.artist,
            durationMs = durationMs,
            album = song.albumName,
            sources = sources,
            order = AppSettings.lyricsSourceOrder.value,
            prioritizeSyllableSync = AppSettings.prioritizeSyllableSync.value,
        )
        show(State(found?.lines?.takeIf { JmLyricsOrder.beats(it, own) } ?: own, true))
        JmLyricsStore.fetched(uri, song.title, song.artist, found)
    }
}
