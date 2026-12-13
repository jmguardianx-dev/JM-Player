package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import java.util.Locale

/**
 * Which songs on the phone belong to an artist: the Library's artist pages and
 * the "On this phone" section of a YouTube artist page both ask this.
 */
object JmLocalLinks {
    /**
     * An artist page's songs: those credited to [name] alone, and those where
     * [name] is one of several credited artists ("A & B", "A, B", "A feat. B").
     */
    fun byArtist(name: String, songs: List<Song>): List<Song> {
        // The same split as the Artists tab, so a page holds what its row counted.
        val known = JmArtistSplit.known(songs)
        return songs.filter { it.artist.equals(name, ignoreCase = true) || JmArtistSplit.credits(it, name, known) }
    }

    // The loose split below stays for playlist import (JmM3u), where a credit is matched, not shown.

    private val SPLIT = Regex("""\s*(?:,|&|/|;|\bfeat\.?|\bft\.?|\bfeaturing\b|\bwith\b|\bx\b|\band\b)\s*""", RegexOption.IGNORE_CASE)

    /** The artists named in a credit, lowercased. */
    internal fun credits(artist: String): Set<String> =
        artist.split(SPLIT).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
}
