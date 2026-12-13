package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song

/**
 * Re-map after moving files (SCOPE.md, Auto-mapping playlists). Songs moved or
 * renamed inside JM Player are followed as they move ([JmFiles]); this finds
 * the ones moved some other way (a file manager, a PC) and points every
 * playlist entry, and its play count, at the file's new place.
 *
 * Only sure matches are applied, using the same matching as playlist import:
 * path, then file name, then title, artist and length. Songs it can't place
 * stay as they were.
 */
object JmRelink {
    data class Outcome(val relinked: Int, val stillMissing: Int)

    suspend fun run(context: Context): Outcome {
        JmLocalLibrary.invalidate()
        val library = JmLocalLibrary.songs(context)
        if (library.isEmpty()) return Outcome(0, 0)
        val inPlaylists = OfflinePlaylists.playlists.value.flatMap { it.songs }
        val moves = plan(inPlaylists, library)
        if (moves.isNotEmpty()) {
            OfflinePlaylists.jmRelinkAll(moves)
            for ((oldUri, song) in moves) {
                val old = inPlaylists.first { it.localUri == oldUri }
                val from = JmPlayCounts.keyOf(old)
                val to = JmPlayCounts.keyOf(song)
                if (from != null && to != null && from != to) JmPlayCounts.moved(from, to)
            }
        }
        val present = uris(library)
        val gone = inPlaylists.mapNotNullTo(HashSet()) { it.localUri }.count { it !in moves && it !in present }
        return Outcome(moves.size, gone)
    }

    /** Old address to the song now at that place, for each playlist song whose file has gone. */
    internal fun plan(inPlaylists: List<Song>, library: List<Song>): Map<String, Song> {
        val present = uris(library)
        val lost = inPlaylists.filter { it.localUri != null && it.localUri !in present }.distinctBy { it.localUri }
        if (lost.isEmpty()) return emptyMap()
        val entries = lost.map {
            JmM3u.Entry(path = it.localPath.orEmpty(), title = it.title, artist = it.artist, seconds = JmM3u.seconds(it.durationText))
        }
        val out = HashMap<String, Song>()
        JmM3u.match(entries, library).results.forEachIndexed { i, r ->
            if (r is JmM3u.Result.Matched) out[lost[i].localUri!!] = r.song
        }
        return out
    }

    private fun uris(library: List<Song>) = library.mapNotNullTo(HashSet()) { it.localUri }
}
