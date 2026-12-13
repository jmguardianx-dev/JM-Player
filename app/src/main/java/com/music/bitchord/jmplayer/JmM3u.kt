package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song
import java.util.Locale
import kotlin.math.abs

/**
 * M3U and M3U8 playlists (SCOPE.md, Playlists): reading a file made on a PC or
 * in another app, matching each entry to a song on the phone, and writing a
 * playlist back out.
 *
 * Matching tries the strongest evidence first: the file's path (allowing for a
 * different storage root, as on another phone or a PC), then its file name,
 * then title, artist and length. What it can't settle goes in the report as
 * unsure (to confirm) or missing.
 */
object JmM3u {
    /** One line of a playlist, with what its `#EXTINF` said about it. */
    data class Entry(val path: String, val title: String? = null, val artist: String? = null, val seconds: Int? = null)

    enum class How { PATH, FILE_NAME, TAGS }

    sealed interface Result {
        val entry: Entry
        data class Matched(override val entry: Entry, val song: Song, val how: How) : Result
        /** A likely file, held back for the listener to confirm. */
        data class Unsure(override val entry: Entry, val song: Song, val why: String) : Result
        data class Missing(override val entry: Entry) : Result
    }

    data class Report(val results: List<Result>) {
        val matched get() = results.filterIsInstance<Result.Matched>()
        val unsure get() = results.filterIsInstance<Result.Unsure>()
        val missing get() = results.filterIsInstance<Result.Missing>()
    }

    private const val MAX_LENGTH_GAP_S = 4
    private val EXTINF = Regex("""^#EXTINF:\s*(-?\d+)[^,]*,(.*)$""", RegexOption.IGNORE_CASE)
    private val AUDIO_EXT = Regex("""\.(flac|mp3|m4a|aac|ogg|opus|wav|alac|aiff?|dsf|dff|wma|ape|wv)$""", RegexOption.IGNORE_CASE)

    /** The entries of an M3U or M3U8 document, in order. */
    fun parse(text: String): List<Entry> {
        val out = ArrayList<Entry>()
        var pending: Triple<String?, String?, Int?>? = null
        for (raw in text.removePrefix("﻿").lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                EXTINF.find(line)?.let { m ->
                    val secs = m.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
                    val (artist, title) = splitCredit(m.groupValues[2].trim())
                    pending = Triple(title, artist, secs)
                }
                continue
            }
            val path = decodePath(line)
            val (fromNameArtist, fromNameTitle) = splitCredit(baseName(path))
            val p = pending
            out += Entry(
                path = path,
                title = p?.first ?: fromNameTitle,
                artist = p?.second ?: fromNameArtist,
                seconds = p?.third,
            )
            pending = null
        }
        return out
    }

    /**
     * An M3U8 of [songs]. Paths under [relativeTo] (the folder the playlist is
     * saved in) are written relative to it, so the playlist and its music can
     * move together; the rest are written in full.
     */
    fun write(songs: List<Song>, relativeTo: String? = null): String = buildString {
        append("#EXTM3U\n")
        for (song in songs) {
            val path = song.localPath ?: continue
            val secs = seconds(song.durationText) ?: -1
            val credit = if (song.artist.isBlank()) song.title else "${song.artist} - ${song.title}"
            append("#EXTINF:").append(secs).append(',').append(credit.replace('\n', ' ')).append('\n')
            append(relativePath(path, relativeTo)).append('\n')
        }
    }

    /** Matches every entry to a song in [library]. */
    fun match(entries: List<Entry>, library: List<Song>): Report {
        val withPath = library.filter { it.localPath != null }
        val byTail = HashMap<String, MutableList<Song>>()
        val byName = HashMap<String, MutableList<Song>>()
        for (song in withPath) {
            val path = song.localPath!!
            byTail.getOrPut(tail(path)) { ArrayList() } += song
            byName.getOrPut(baseFile(path).lowercase(Locale.ROOT)) { ArrayList() } += song
        }
        val byTitle = library.groupBy { JmLocalMatch.titleKey(it.title) }
        return Report(entries.map { entry -> matchOne(entry, byTail, byName, byTitle) })
    }

    private fun matchOne(
        entry: Entry,
        byTail: Map<String, List<Song>>,
        byName: Map<String, List<Song>>,
        byTitle: Map<String, List<Song>>,
    ): Result {
        // 1. The same file under a different storage root.
        byTail[tail(entry.path)]?.singleOrNull()?.let { return Result.Matched(entry, it, How.PATH) }
        // 2. The file name, once; several with that name are settled by their folder.
        val named = byName[baseFile(entry.path).lowercase(Locale.ROOT)].orEmpty()
        if (named.size == 1) return Result.Matched(entry, named[0], How.FILE_NAME)
        if (named.size > 1) {
            val folder = parentName(entry.path)
            named.filter { parentName(it.localPath!!) == folder }.singleOrNull()
                ?.let { return Result.Matched(entry, it, How.FILE_NAME) }
        }
        // 3. Title, artist and length.
        val title = entry.title ?: return named.firstOrNull()?.let { Result.Unsure(entry, it, "same file name, several folders") } ?: Result.Missing(entry)
        val candidates = byTitle[JmLocalMatch.titleKey(title)].orEmpty()
        if (candidates.isEmpty()) {
            return named.firstOrNull()?.let { Result.Unsure(entry, it, "same file name, several folders") } ?: Result.Missing(entry)
        }
        val credits = entry.artist?.let { JmLocalLinks.credits(it) }.orEmpty()
        fun artistOk(s: Song) = credits.isEmpty().not() && JmLocalLinks.credits(s.artist).any { it in credits }
        fun lengthOk(s: Song): Boolean? {
            val have = seconds(s.durationText) ?: return null
            val want = entry.seconds ?: return null
            return abs(have - want) <= MAX_LENGTH_GAP_S
        }
        val sure = candidates.filter { artistOk(it) && lengthOk(it) != false }
        if (sure.size == 1) return Result.Matched(entry, sure[0], How.TAGS)
        if (sure.size > 1) {
            val best = sure.minBy { s -> val h = seconds(s.durationText); val w = entry.seconds; if (h == null || w == null) Int.MAX_VALUE else abs(h - w) }
            return if (entry.seconds != null && seconds(best.durationText) != null) Result.Matched(entry, best, How.TAGS)
            else Result.Unsure(entry, best, "several songs with this title and artist")
        }
        val loose = candidates.firstOrNull { lengthOk(it) != false } ?: candidates.first()
        return Result.Unsure(entry, loose, if (credits.isEmpty()) "title only" else "same title, different artist")
    }

    /** "Artist - Title" split into its two halves; a plain title has no artist. */
    internal fun splitCredit(text: String): Pair<String?, String?> {
        val i = text.indexOf(" - ")
        if (i <= 0) return null to text.ifBlank { null }
        return text.substring(0, i).trim().ifBlank { null } to text.substring(i + 3).trim().ifBlank { null }
    }

    private fun decodePath(line: String): String {
        var p = line.replace('\\', '/')
        if (p.startsWith("file://", ignoreCase = true)) {
            p = p.substring(7)
            p = runCatching { java.net.URLDecoder.decode(p.replace("+", "%2B"), "UTF-8") }.getOrDefault(p)
        }
        return p
    }

    private fun baseFile(path: String) = path.substringAfterLast('/')
    private fun baseName(path: String) = baseFile(path).replace(AUDIO_EXT, "")
    private fun parentName(path: String) = path.substringBeforeLast('/', "").substringAfterLast('/').lowercase(Locale.ROOT)

    /**
     * The last two folders and the file name, lower-cased: the part of a path
     * that survives a move between phones, SD cards and PCs.
     */
    internal fun tail(path: String): String =
        path.trimEnd('/').split('/').filter { it.isNotEmpty() }.takeLast(3).joinToString("/").lowercase(Locale.ROOT)

    internal fun relativePath(path: String, base: String?): String {
        val dir = base?.trimEnd('/') ?: return path
        return if (path.startsWith("$dir/")) path.removePrefix("$dir/") else path
    }

    internal fun seconds(durationText: String?): Int? {
        val parts = durationText?.split(':')?.map { it.trim().toIntOrNull() ?: return null } ?: return null
        return parts.fold(0) { acc, n -> acc * 60 + n }.takeIf { it > 0 }
    }
}
