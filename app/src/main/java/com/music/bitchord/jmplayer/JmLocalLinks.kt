package com.music.bitchord.jmplayer

import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import java.util.Locale

/**
 * Artist and album links open your own files, never YouTube's.
 *
 * BitChord opens an artist or album tapped in the player (or in a song menu,
 * or "Playing from") as YouTube's page, whose songs then stream from YouTube
 * at YouTube's quality even when the same song is on the phone. In JM Player
 * those links open the Library's own artist or album page instead, so every
 * song on it is a file on the phone.
 */
object JmLocalLinks {
    /** The Library page to open in place of YouTube's [browseId], or null to open it as asked. */
    fun local(browseId: String, title: String, type: BrowseType): String? {
        if (!JmOffline.ENABLED || browseId.startsWith("local:")) return null
        val name = title.trim().takeIf { it.isNotEmpty() } ?: return null
        return when {
            type == BrowseType.ARTIST || browseId.startsWith("UC") -> LocalGroups.artistPageId(JmHome.ROOT_ID, name)
            type == BrowseType.ALBUM || browseId.startsWith("MPRE") -> LocalGroups.albumPageId(JmHome.ROOT_ID, name)
            else -> null
        }
    }

    /**
     * An artist page's songs: those credited to [name] alone, and those where
     * [name] is one of several credited artists ("A & B", "A, B", "A feat. B").
     */
    fun byArtist(name: String, songs: List<Song>): List<Song> {
        val key = name.trim().lowercase(Locale.ROOT)
        return songs.filter { it.artist == name || key in credits(it.artist) }
    }

    private val SPLIT = Regex("""\s*(?:,|&|/|;|\bfeat\.?|\bft\.?|\bfeaturing\b|\bwith\b|\bx\b|\band\b)\s*""", RegexOption.IGNORE_CASE)

    /** The artists named in a credit, lowercased. */
    internal fun credits(artist: String): Set<String> =
        artist.split(SPLIT).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
}
