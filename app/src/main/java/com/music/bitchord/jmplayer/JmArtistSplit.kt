package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import java.util.Locale

/**
 * The Artists tab's names: a joint credit ("Kygo & Imagine Dragons") counts for
 * each artist in it rather than as an artist of its own.
 *
 * "feat.", "ft.", "featuring", "x", "vs", ";" and "/" always separate. ",", "&",
 * "and" and "with" are also part of band names ("Mumford & Sons", "Earth, Wind
 * & Fire", "Tyler, the Creator"), so they separate only when at least one of
 * the names they give is an artist the library has on its own.
 */
object JmArtistSplit {
    private val STRONG = Regex("""\s*(?:;|\s/\s|\bfeat\.|\bfeat\b|\bft\.|\bft\b|\bfeaturing\b|\s[x×]\s|\bvs\.?\s)\s*""", RegexOption.IGNORE_CASE)
    private val SOFT = Regex("""\s*(?:,|&|\band\b|\bwith\b)\s*""", RegexOption.IGNORE_CASE)

    private fun key(name: String) = name.trim().lowercase(Locale.ROOT)

    private fun strong(credit: String): List<String> =
        credit.split(STRONG).map { it.trim() }.filter { it.isNotEmpty() }

    /** The artists named in [credit], given the artists the library [known] on their own (lowercased). */
    internal fun names(credit: String, known: Set<String>): List<String> =
        strong(credit).flatMap { part ->
            val soft = part.split(SOFT).map { it.trim() }.filter { it.isNotEmpty() }
            if (soft.size > 1 && soft.any { key(it) in known }) soft else listOf(part)
        }.ifEmpty { listOf(credit) }

    /** The single names [songs] credit (alone or beside a "feat."), lowercased. */
    fun known(songs: List<Song>): Set<String> =
        songs.flatMapTo(HashSet()) { s -> strong(s.artist).filter { !SOFT.containsMatchIn(it) }.map(::key) }

    /** Each artist on the tab with every song that credits them, in a single credit or a joint one. */
    fun groups(songs: List<Song>): List<Pair<String, List<Song>>> {
        val known = known(songs)
        val byKey = LinkedHashMap<String, MutableList<Song>>()
        val spellings = HashMap<String, MutableMap<String, Int>>()
        for (song in songs) {
            for (name in names(song.artist, known).distinctBy(::key)) {
                val k = key(name)
                byKey.getOrPut(k) { mutableListOf() } += song
                spellings.getOrPut(k) { HashMap() }.merge(name, 1, Int::plus)
            }
        }
        return byKey.map { (k, list) -> spellings.getValue(k).maxBy { it.value }.key to list }
    }

    /** Whether [song] counts for the artist [name] on the tab (for that artist's page). */
    fun credits(song: Song, name: String, known: Set<String>): Boolean =
        song.artist == name || names(song.artist, known).any { key(it) == key(name) }
}
