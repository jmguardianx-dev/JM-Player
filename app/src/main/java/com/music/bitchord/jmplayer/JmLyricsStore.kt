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

    /** Keeps what the network found for a song on the phone. */
    suspend fun fetched(localUri: String?, title: String, artist: String, result: LyricsRepository.Result?) {
        if (localUri == null || result == null || result.lines.isEmpty()) return
        withContext(Dispatchers.IO) {
            val words = runCatching { result.lines.toEnhancedLrc() }.getOrDefault("")
            val old = load(localUri)
            // A word-by-word copy already kept isn't replaced by a line-timed one.
            if (old != null && old.wordSynced && words.isEmpty()) return@withContext
            save(Entry(localUri, title, artist, result.source.name, result.lines.toLrc(), words, System.currentTimeMillis(), embedded = false))
        }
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

    /** Forgets fetched lyrics the listener decided against. */
    fun discard(entry: Entry) {
        file(entry.uri)?.delete()
        forgetInMemory(entry.uri)
    }

    private fun file(uri: String): File? = dir?.let { File(it, sha1(uri) + ".json") }

    private fun load(uri: String): Entry? = runCatching {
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
    /** Whether to still ask online for a song whose own lyrics are [own]: yes unless they're word-by-word. */
    fun lookForWords(own: List<LyricLine>): Boolean = own.none { it.isWordSynced }

    /** Whether lyrics found online should replace the song's own [own]. */
    fun beats(found: List<LyricLine>, own: List<LyricLine>?): Boolean = when {
        own == null -> true
        own.any { it.timeMs > 0L } -> found.any { it.isWordSynced }
        else -> found.any { it.timeMs > 0L }
    }
}
