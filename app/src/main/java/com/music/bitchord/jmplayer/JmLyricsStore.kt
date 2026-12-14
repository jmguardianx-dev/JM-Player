package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import com.music.bitchord.data.lyrics.toEnhancedLrc
import com.music.bitchord.data.lyrics.toLrc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * JM Player's lyrics store (SCOPE.md, Lyrics): lyrics fetched online for songs
 * on the phone, kept in `files/jm_lyrics/` so word-by-word lyrics work offline
 * next time, and so fetched lyrics can be checked and embedded later.
 *
 * Nothing here writes into a song file by itself; [embed] runs only when the
 * listener taps Embed.
 */
object JmLyricsStore {
    data class Entry(
        val uri: String,
        val title: String,
        val artist: String,
        val source: String,
        /** Line-timed (or plain) LRC, for the standard LYRICS field. */
        val lrc: String,
        /** Word-timed LRC, or empty when the source had line timing only. */
        val words: String,
        val fetchedAt: Long,
        val embedded: Boolean,
    ) {
        val wordSynced: Boolean get() = words.isNotEmpty()
    }

    private var dir: File? = null
    private val _pending = MutableStateFlow<List<Entry>>(emptyList())
    /** Fetched lyrics not yet embedded, newest first. */
    val pending: StateFlow<List<Entry>> = _pending.asStateFlow()

    private var app: Context? = null

    fun init(context: Context) {
        app = context.applicationContext
        dir = File(context.filesDir, "jm_lyrics").apply { mkdirs() }
        // Read once, off the main thread; after that every change updates memory too.
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { refreshPending() }
        JmTagWriter.whenSaved { path ->
            // The map is lost if the app closed while the write waited: then the
            // entry is found by its song's path.
            val uri = waiting.remove(path) ?: app?.let { c ->
                all.value.values.firstOrNull { !it.embedded && JmLrc.pathOf(c, Uri.parse(it.uri)) == path }?.uri
            }
            uri?.let(::load)?.let { save(it.copy(embedded = true)) }
        }
    }

    /** Song file path to kept-lyrics URI, for embeds waiting for their song to stop playing. */
    private val waiting = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Word-by-word lyrics fetched before for [localUri], or null. */
    suspend fun wordsFor(localUri: String?): List<LyricLine>? = withContext(Dispatchers.IO) {
        val e = localUri?.let(::load)?.takeIf { it.wordSynced } ?: return@withContext null
        EmbeddedLyrics.linesOf(e.words)
    }

    /** What was fetched for [localUri], from memory (no file read). */
    fun entryFor(localUri: String?): Entry? = localUri?.let { all.value[it] }

    private val all = MutableStateFlow<Map<String, Entry>>(emptyMap())
    /** Every kept entry by song URI, embedded or not. */
    val entries: StateFlow<Map<String, Entry>> = all.asStateFlow()

    /**
     * Keeps what the network found for a song on the phone, but only when it
     * is a tier above what the song already has (word-by-word over
     * line-by-line over untimed, see [JmLyricsOrder.tier]) and above what was
     * kept before. Anything else is dropped without a trace; a kept copy the
     * song itself has caught up with is deleted.
     */
    suspend fun fetched(localUri: String?, title: String, artist: String, result: LyricsRepository.Result?) {
        if (localUri == null || result == null || result.lines.isEmpty()) return
        withContext(Dispatchers.IO) {
            val found = JmLyricsOrder.tier(result.lines)
            val own = ownTier(localUri)
            val old = load(localUri)?.takeIf { !it.embedded }
            if (found <= own) {
                if (old != null && JmLyricsOrder.tier(old) <= own) dropFile(localUri)
                return@withContext
            }
            if (old != null && JmLyricsOrder.tier(old) >= found) return@withContext
            if (found <= rejectedTier(localUri)) return@withContext
            if (settled(localUri)) return@withContext // picked by hand; only another pick replaces it // rejected before; only a better kind comes back
            val words = if (found == JmLyricsOrder.WORDS) runCatching { result.lines.toEnhancedLrc() }.getOrDefault("") else ""
            save(Entry(localUri, title, artist, result.source.name, result.lines.toLrc(), words, System.currentTimeMillis(), embedded = false))
        }
    }

    /**
     * The listener picked [result] by hand in the player's lyrics sources: it
     * becomes the kept copy that Embed writes, whatever its kind and whatever
     * was kept before (a word-by-word copy that doesn't fit the song gives way
     * to the line-by-line one they chose). A rejection on record is lifted.
     */
    suspend fun chosen(localUri: String?, title: String, artist: String, result: LyricsRepository.Result) {
        if (localUri == null || result.lines.isEmpty()) return
        withContext(Dispatchers.IO) {
            val found = JmLyricsOrder.tier(result.lines)
            val words = if (found == JmLyricsOrder.WORDS) runCatching { result.lines.toEnhancedLrc() }.getOrDefault("") else ""
            rejectedFile(localUri)?.delete()
            chosenFile(localUri)?.writeText(result.source.name)
            save(Entry(localUri, title, artist, result.source.name, result.lines.toLrc(), words, System.currentTimeMillis(), embedded = false))
        }
    }

    /** The tier of the lyrics a song already has (in the file, or a sidecar .lrc). */
    private suspend fun ownTier(localUri: String): Int {
        val c = app ?: return JmLyricsOrder.NONE
        return JmLyricsSaved.own(c, localUri)?.let(JmLyricsOrder::tier) ?: JmLyricsOrder.NONE
    }

    /**
     * Deletes waiting entries that are no longer a tier above the song's own
     * lyrics (it was embedded elsewhere, or edited). Run when the review opens.
     */
    suspend fun prune() = withContext(Dispatchers.IO) {
        for (e in _pending.value) {
            if (JmLyricsOrder.tier(e) <= ownTier(e.uri)) dropFile(e.uri)
        }
    }

    private fun dropFile(uri: String) {
        file(uri)?.delete()
        forgetInMemory(uri)
    }

    /**
     * Writes [entry] into its FLAC with the safe write flow: LYRICS gets the
     * line-timed LRC every player reads, BITCHORD_LYRICS the word timings.
     */
    suspend fun embed(context: Context, entry: Entry): JmTagWriter.Outcome {
        val path = withContext(Dispatchers.IO) { JmLrc.pathOf(context, Uri.parse(entry.uri)) } ?: return JmTagWriter.Outcome.NOT_FLAC
        val outcome = JmTagWriter.write(
            context, path,
            JmFlacTags.Edit(set = JmFlacTags.lyricsFields(entry.lrc, entry.words.ifEmpty { null })),
        )
        // Marked embedded only once the words are really in the file: a change that
        // waits for the song to stop is marked when it lands (see init).
        when (outcome) {
            JmTagWriter.Outcome.SAVED -> withContext(Dispatchers.IO) { save(entry.copy(embedded = true)) }
            JmTagWriter.Outcome.LATER -> waiting[path] = entry.uri
            else -> Unit
        }
        return outcome
    }

    /** The song's own lyrics were edited by hand: what was fetched no longer stands in for them. */
    suspend fun forget(localUri: String?) {
        localUri ?: return
        withContext(Dispatchers.IO) { file(localUri)?.delete(); forgetInMemory(localUri) }
    }

    /**
     * Forgets fetched lyrics the listener decided against, and remembers the
     * kind that was turned down so the same kind isn't kept again on the next
     * play; a better kind still is.
     */
    fun discard(entry: Entry) {
        rejectedFile(entry.uri)?.writeText(JmLyricsOrder.tier(entry).toString())
        file(entry.uri)?.delete()
        forgetInMemory(entry.uri)
    }

    private fun chosenFile(uri: String): File? = dir?.let { File(it, sha1(uri) + ".chosen") }

    /**
     * The listener picked this song's lyrics by hand: the player keeps to what
     * the file holds and nothing found online later is kept on its own (Search
     * all again still looks; a source picked by hand again replaces it).
     */
    fun settled(uri: String?): Boolean = uri != null && chosenFile(uri)?.isFile == true

    private fun rejectedFile(uri: String): File? = dir?.let { File(it, sha1(uri) + ".rejected") }

    /** The kind last rejected for [uri], or NONE. */
    private fun rejectedTier(uri: String): Int =
        rejectedFile(uri)?.takeIf { it.isFile }?.let { runCatching { it.readText().trim().toInt() }.getOrNull() } ?: JmLyricsOrder.NONE

    private fun file(uri: String): File? = dir?.let { File(it, sha1(uri) + ".json") }

    internal fun load(uri: String): Entry? = runCatching {
        val f = file(uri)?.takeIf { it.isFile } ?: return null
        decode(JSONObject(f.readText()))
    }.getOrNull()

    private fun save(e: Entry) {
        val f = file(e.uri) ?: return
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(JSONObject()
            .put("uri", e.uri).put("title", e.title).put("artist", e.artist).put("source", e.source)
            .put("lrc", e.lrc).put("words", e.words).put("fetchedAt", e.fetchedAt).put("embedded", e.embedded)
            .toString())
        tmp.renameTo(f)
        update { it + (e.uri to e) }
    }

    private fun forgetInMemory(uri: String) = update { it - uri }

    @Synchronized
    private fun update(change: (Map<String, Entry>) -> Map<String, Entry>) = publish(change(all.value))

    private fun decode(o: JSONObject) = Entry(
        uri = o.getString("uri"), title = o.optString("title"), artist = o.optString("artist"),
        source = o.optString("source"), lrc = o.optString("lrc"), words = o.optString("words"),
        fetchedAt = o.optLong("fetchedAt"), embedded = o.optBoolean("embedded"),
    )

    private fun refreshPending() {
        val all = dir?.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { runCatching { decode(JSONObject(it.readText())) }.getOrNull() }
        publish(all.associateBy { it.uri })
    }

    @Synchronized
    private fun publish(map: Map<String, Entry>) {
        all.value = map
        _pending.value = map.values.filterNot { it.embedded }.sortedByDescending { it.fetchedAt }
    }

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}

/** SCOPE's lyrics order: word-by-word online, then the song's own, then line-timed online. */
object JmLyricsOrder {
    const val NONE = 0
    const val UNTIMED = 1
    const val LINES = 2
    const val WORDS = 3

    /** Word-by-word 3, line-by-line 2, untimed 1, nothing 0. */
    fun tier(lines: List<LyricLine>): Int = when {
        lines.any { it.isWordSynced } -> WORDS
        lines.any { it.timeMs > 0L } -> LINES
        lines.any { it.text.isNotBlank() } -> UNTIMED
        else -> NONE
    }

    fun tier(e: JmLyricsStore.Entry): Int = when {
        e.wordSynced -> WORDS
        JmLrc.timed(e.lrc) -> LINES
        e.lrc.isNotBlank() -> UNTIMED
        else -> NONE
    }

    /** Whether to still ask online for a song whose own lyrics are [own]: yes unless they're word-by-word. */
    fun lookForWords(own: List<LyricLine>): Boolean = own.none { it.isWordSynced }

    /** Whether lyrics found online should replace the song's own [own]. */
    fun beats(found: List<LyricLine>, own: List<LyricLine>?): Boolean = when {
        own == null -> true
        own.any { it.timeMs > 0L } -> found.any { it.isWordSynced }
        else -> found.any { it.timeMs > 0L }
    }
}
