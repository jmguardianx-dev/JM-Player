package com.music.bitchord.jmplayer

import com.music.bitchord.data.lyrics.EmbeddedLyrics

/**
 * Lyrics other taggers put in a FLAC under another name (Mp3tag's
 * UNSYNCEDLYRICS, SYNCEDLYRICS). The player read only LYRICS, so a song with
 * word-by-word lyrics in one of these looked like it had none and went online.
 */
object JmLyricFields {
    val OTHER = setOf("UNSYNCEDLYRICS", "SYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCED LYRICS")

    /** The richer of two lyric texts (word-by-word over line-timed over untimed); [current] on a tie. */
    fun better(current: String?, candidate: String): String {
        if (current == null) return candidate
        val a = EmbeddedLyrics.linesOf(current)?.let(JmLyricsOrder::tier) ?: JmLyricsOrder.NONE
        val b = EmbeddedLyrics.linesOf(candidate)?.let(JmLyricsOrder::tier) ?: JmLyricsOrder.NONE
        return if (b > a) candidate else current
    }
}
