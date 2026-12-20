package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import java.io.File
import java.text.Normalizer
import java.util.Locale

/**
 * One read of every song file for the library health check and the duplicate
 * finder: tags, cover size, lyrics and format, without loading cover images.
 * Kept in memory until refreshed.
 */
object JmLibraryScan {
    enum class Lyrics { NONE, UNTIMED, TIMED }

    data class Item(
        val song: Song,
        val path: String,
        val size: Long,
        val durationS: Int?,
        /** Null for files that aren't FLAC: only what MediaStore says is known about them. */
        val info: JmFlacTags.Info?,
        val lyrics: Lyrics,
        /** The file's date, so a kept sound quality result can be matched to it. */
        val modified: Long = 0L,
        /** Its lyrics only say "(Instrumental)" (2.0): counted as an instrumental. */
        val instrumentalText: Boolean = false,
    ) {
        val name: String get() = path.substringAfterLast('/')
        val folder: String get() = path.substringBeforeLast('/', "").substringAfterLast('/')
        val folderPath: String get() = path.substringBeforeLast('/', "")
        val format: String get() = path.substringAfterLast('.', "").uppercase(Locale.ROOT)
        val lossless: Boolean get() = format in LOSSLESS_FORMATS

        fun tag(key: String): String? = info?.get(key)
        val artist: String get() = tag("ARTIST") ?: song.artist.takeUnless(::unknown).orEmpty()
        val album: String get() = tag("ALBUM") ?: song.albumName?.takeUnless(::unknown).orEmpty()
        val genre: String get() = tag("GENRE").orEmpty()
        val title: String get() = tag("TITLE") ?: song.title
    }

    private val LOSSLESS_FORMATS = setOf("FLAC", "WAV", "ALAC", "AIFF", "AIF", "APE", "WV")

    val items = MutableStateFlow<List<Item>?>(null)
    val progress = MutableStateFlow<Pair<Int, Int>?>(null)

    suspend fun scan(context: Context): List<Item> = withContext(Dispatchers.IO) {
        JmLocalLibrary.invalidate()
        val songs = JmLocalLibrary.songs(context).filter { !it.localPath.isNullOrBlank() }
        // A file whose size and date are unchanged keeps the tags read last time
        // (kept on disk too, so a fresh start doesn't read every file again),
        // and four files are read at once: a rescan is mostly a check of dates.
        val before: Map<String, Kept> = items.value?.associate { it.path to Kept(it.size, it.modified, it.info) }
            ?: JmScanCache.load(context)
        val sidecars = Sidecars()
        val done = java.util.concurrent.atomic.AtomicInteger()
        val out = kotlinx.coroutines.coroutineScope {
            songs.chunked(((songs.size + 3) / 4).coerceAtLeast(1)).map { part ->
                async {
                    part.mapNotNull { song ->
                        val n = done.incrementAndGet()
                        if (n % 25 == 0) progress.value = n to songs.size
                        read(song, before[song.localPath], sidecars)
                    }
                }
            }.awaitAll().flatten()
        }
        progress.value = null
        items.value = out
        JmScanCache.save(context, out)
        out
    }

    /** Reads [songs] again after an edit, in place in the kept list. */
    suspend fun reread(paths: Set<String>) = withContext(Dispatchers.IO) {
        val list = items.value ?: return@withContext
        items.value = list.map { if (it.path in paths) read(it.song)?.let(::withTags) ?: it else it }
        JmScanCache.saveLater()
    }

    /**
     * The song as its file's tags now say, ahead of MediaStore, which reads an edited
     * file again only later: motion art and grouping follow the corrected tags at once.
     */
    private fun withTags(item: Item): Item {
        val info = item.info ?: return item
        val s = item.song
        val song = s.copy(
            title = info.get("TITLE")?.takeIf { it.isNotBlank() } ?: s.title,
            artist = info.get("ARTIST")?.takeIf { it.isNotBlank() } ?: s.artist,
            albumName = info.get("ALBUM")?.takeIf { it.isNotBlank() } ?: s.albumName,
        )
        return if (song == s) item else item.copy(song = song)
    }

    /** What an earlier read of a file found: its size and date, and its tags. */
    class Kept(val size: Long, val modified: Long, val info: JmFlacTags.Info?)

    /**
     * The .lrc files of each folder, listed once per scan. Looking each song's
     * sidecar up on its own listed the whole folder for every song without one.
     */
    class Sidecars {
        private val byFolder = java.util.concurrent.ConcurrentHashMap<String, Map<String, File>>()
        fun of(path: String): File? {
            val song = File(path)
            val dir = song.parentFile ?: return null
            val lrcs = byFolder.computeIfAbsent(dir.path) {
                val files = dir.listFiles()
                // Leftovers of a tag write the app was killed in the middle of.
                if (files?.any { it.name.startsWith(".jm-") } == true) runCatching { JmFlacTags.sweepLeftovers(dir, files) }
                files?.filter { it.isFile && it.extension.equals("lrc", true) }
                    ?.associateBy { it.nameWithoutExtension }.orEmpty()
            }
            return lrcs[song.nameWithoutExtension]
        }
    }

    fun read(song: Song, before: Item? = null): Item? =
        read(song, before?.let { Kept(it.size, it.modified, it.info) }, null)

    private fun read(song: Song, before: Kept?, sidecars: Sidecars?): Item? {
        val path = song.localPath ?: return null
        val file = File(path)
        if (!file.isFile) return null
        val size = file.length()
        val modified = file.lastModified()
        val info = if (before != null && before.size == size && before.modified == modified) before.info
            else if (JmFlacTags.taggable(path)) JmFlacTags.info(file) else null
        val own = info?.lyrics()
        val side = (if (sidecars != null) sidecars.of(path) else JmLrc.sidecarFor(path))?.let(JmLrc::readText)
        val lyrics = when {
            (own != null && JmLrc.timed(own)) || (side != null && JmLrc.timed(side)) -> Lyrics.TIMED
            own != null || side != null -> Lyrics.UNTIMED
            else -> Lyrics.NONE
        }
        val placeholder = own?.let(JmLrc::instrumentalOnly) == true || side?.let(JmLrc::instrumentalOnly) == true
        return Item(song, path, size, seconds(song.durationText), info, lyrics, modified, placeholder)
    }

    internal fun unknown(s: String?): Boolean = s.isNullOrBlank() || s.equals("<unknown>", true) || s.equals("unknown artist", true)

    /** "3:45" or "1:02:03" in seconds. */
    internal fun seconds(text: String?): Int? {
        val parts = text?.split(':')?.map { it.trim().toIntOrNull() ?: return null } ?: return null
        return parts.fold(0) { acc, p -> acc * 60 + p }.takeIf { parts.isNotEmpty() }
    }
}

/**
 * The duplicate finder's matching (SCOPE.md, Duplicate finder): the same
 * title and lead artist once brackets, "feat." credits, punctuation and case
 * are set aside, and lengths within a few seconds of each other. File names
 * that match too are a hint shown on the group.
 */
object JmDupes {
    private const val GAP_S = 3

    data class Group<T>(val members: List<T>, val sameFileName: Boolean)

    fun titleKey(title: String): String = clean(
        title.replace(Regex("""\s*[(\[{][^)\]}]*[)\]}]"""), " ")
            .replace(Regex("""\s+(feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE), ""),
    )

    fun artistKey(artist: String): String = clean(
        artist.split(Regex("""\s*(,|&|;|/|\bfeat\.?|\bft\.?|\bfeaturing|\bx\b|\band\b)\s*""", RegexOption.IGNORE_CASE))
            .firstOrNull { it.isNotBlank() }.orEmpty(),
    )

    /** A file name without its extension, folder, copy marks ("(1)", "- Copy") and track number. */
    fun fileKey(name: String): String = clean(
        name.substringAfterLast('/').substringBeforeLast('.')
            .replace(Regex("""\s*(\(\d+\)|-\s*copy(\s*\(\d+\))?|copy\s*\d*|_\d)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d{1,3}\s*[-._ ]\s*"""), ""),
    )

    fun looksLikeCopy(name: String): Boolean =
        Regex("""(\(\d+\)|-\s*copy(\s*\(\d+\))?|copy\s*\d*)$""", RegexOption.IGNORE_CASE).containsMatchIn(name.substringBeforeLast('.'))

    private fun clean(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("""[^\p{L}\p{N}]+"""), "")

    fun <T> groups(
        items: List<T>,
        title: (T) -> String,
        artist: (T) -> String,
        seconds: (T) -> Int?,
        fileName: (T) -> String,
    ): List<Group<T>> {
        val out = ArrayList<Group<T>>()
        items.groupBy { titleKey(title(it)) + "|" + artistKey(artist(it)) }
            .filterKeys { !it.startsWith("|") }
            .values
            .filter { it.size > 1 }
            .forEach { same ->
                // Within one title and artist, lengths a few seconds apart are one song; a live
                // version or an extended mix is not.
                val timed = same.sortedBy { seconds(it) ?: Int.MAX_VALUE }
                var cluster = ArrayList<T>()
                var start: Int? = null
                for (t in timed) {
                    val s = seconds(t)
                    if (cluster.isNotEmpty() && s != null && start != null && s - start > GAP_S) {
                        if (cluster.size > 1) out += Group(cluster, cluster.map { fileKey(fileName(it)) }.distinct().size == 1)
                        cluster = ArrayList()
                        start = null
                    }
                    if (start == null) start = s
                    cluster += t
                }
                if (cluster.size > 1) out += Group(cluster, cluster.map { fileKey(fileName(it)) }.distinct().size == 1)
            }
        return out
    }

    /** The copy to keep first: lossless, then more bits, a higher rate, a bigger file. */
    fun best(items: List<JmLibraryScan.Item>): JmLibraryScan.Item? = items.maxWithOrNull(
        compareBy<JmLibraryScan.Item>(
            { it.lossless },
            // A FLAC made from an MP3 is no better than the MP3.
            { JmQuality.resultFor(it)?.verdict.let { v -> v != JmQualityMath.Verdict.LOSSY && v != JmQualityMath.Verdict.UPSAMPLED } },
            { it.info?.bits ?: 0 }, { it.info?.rate ?: 0 }, { !looksLikeCopy(it.name) }, { it.size },
        ),
    )
}

/** The library health check's checks (SCOPE.md, Library health check). */
object JmHealth {
    enum class Issue {
        LOSSY_SOURCE, MAYBE_LOSSY, UPSAMPLED, PADDED_BITS, WRONG_BITRATE, DAMAGED,
        NO_LYRICS, UNTIMED_LYRICS, LYRICS_NOT_NEEDED, NO_COVER, SMALL_COVER, NO_ARTIST, NO_ALBUM, NO_GENRE, NO_YEAR, NO_TRACK, NO_REPLAYGAIN, DUPLICATE,
    }

    /** The sound quality issues, from [JmQuality]'s check. */
    val QUALITY = setOf(Issue.LOSSY_SOURCE, Issue.MAYBE_LOSSY, Issue.UPSAMPLED, Issue.PADDED_BITS, Issue.WRONG_BITRATE, Issue.DAMAGED)

    /** What a sound quality result says is wrong. */
    fun qualityIssues(r: JmQuality.Result?): Set<Issue> {
        r ?: return emptySet()
        val out = HashSet<Issue>()
        when (r.verdict) {
            JmQualityMath.Verdict.LOSSY -> out += Issue.LOSSY_SOURCE
            JmQualityMath.Verdict.MAYBE_LOSSY -> out += Issue.MAYBE_LOSSY
            JmQualityMath.Verdict.UPSAMPLED -> out += Issue.UPSAMPLED
            JmQualityMath.Verdict.WRONG_BITRATE -> out += Issue.WRONG_BITRATE
            else -> Unit
        }
        if (r.padded == true) out += Issue.PADDED_BITS
        if (r.damaged) out += Issue.DAMAGED
        return out
    }

    enum class Narrow { FOLDER, ARTIST, ALBUM, GENRE }

    /** What is wrong with [item]. Files that aren't FLAC are only checked for what MediaStore says. */
    fun issues(item: JmLibraryScan.Item, coverMin: Int, duplicate: Boolean, quality: JmQuality.Result? = null): Set<Issue> {
        val out = HashSet<Issue>(qualityIssues(quality))
        val info = item.info
        if (JmLibraryScan.unknown(item.artist)) out += Issue.NO_ARTIST
        if (JmLibraryScan.unknown(item.album)) out += Issue.NO_ALBUM
        if (duplicate) out += Issue.DUPLICATE
        if (info == null) {
            if (item.song.trackNumber == null) out += Issue.NO_TRACK
            return out
        }
        if (JmNoLyrics.isMarked(item)) {
            out += Issue.LYRICS_NOT_NEEDED
        } else when (item.lyrics) {
            JmLibraryScan.Lyrics.NONE -> out += Issue.NO_LYRICS
            JmLibraryScan.Lyrics.UNTIMED -> out += Issue.UNTIMED_LYRICS
            JmLibraryScan.Lyrics.TIMED -> Unit
        }
        val cover = info.cover
        if (cover == null) out += Issue.NO_COVER
        else if (minOf(cover.first, cover.second) < coverMin) out += Issue.SMALL_COVER
        if (info.get("GENRE") == null) out += Issue.NO_GENRE
        if (info.get("DATE") == null && info.get("YEAR") == null) out += Issue.NO_YEAR
        if (info.get("TRACKNUMBER") == null) out += Issue.NO_TRACK
        if (info.get("REPLAYGAIN_TRACK_GAIN") == null && info.get("R128_TRACK_GAIN") == null) out += Issue.NO_REPLAYGAIN
        return out
    }

    /** Whether [item]'s title, artist, album, genre or folder contains [text]. */
    fun search(item: JmLibraryScan.Item, text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return true
        return listOf(item.title, item.artist, item.album, item.genre, item.folderPath).any { it.contains(t, ignoreCase = true) }
    }

    /** Whether [item] has the chosen issues ([all]: every one; otherwise any), within [narrow] matching [text]. */
    fun matches(item: JmLibraryScan.Item, issues: Set<Issue>, chosen: Set<Issue>, all: Boolean, narrow: Narrow, text: String): Boolean {
        val t = text.trim()
        if (t.isNotEmpty()) {
            val field = when (narrow) {
                Narrow.FOLDER -> item.folderPath
                Narrow.ARTIST -> item.artist
                Narrow.ALBUM -> item.album
                Narrow.GENRE -> item.genre
            }
            if (!field.contains(t, ignoreCase = true)) return false
        }
        if (chosen.isEmpty()) return issues.isNotEmpty()
        return if (all) issues.containsAll(chosen) else issues.any { it in chosen }
    }
}
