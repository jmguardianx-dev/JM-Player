package com.music.bitchord.jmplayer

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File
import kotlinx.coroutines.launch

/**
 * Songs marked "Lyrics not needed" in Library health (instrumentals and the
 * like): they leave the No lyrics and Untimed lyrics lists and don't count
 * against the score. Kept in `files/jm_no_lyrics.json` by file path, and in
 * the backup with the lyrics, and from 1.4.1 written into FLAC and MP3 files
 * too (INSTRUMENTAL=1, LANGUAGE zxx; see [set]), so the mark survives a
 * reinstall and other players see it.
 */
object JmNoLyrics {
    private var file: File? = null
    private val _paths = MutableStateFlow<Set<String>>(emptySet())
    val paths: StateFlow<Set<String>> = _paths.asStateFlow()

    fun file(context: Context) = File(context.filesDir, "jm_no_lyrics.json")

    @Synchronized
    fun init(context: Context, force: Boolean = false) {
        if (file != null && !force) return
        val f = file(context).also { file = it }
        _paths.value = runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getString(it) }.toSet()
        }.getOrDefault(emptySet())
    }

    fun has(path: String): Boolean = path in _paths.value

    /**
     * Whether the file itself says it is instrumental: INSTRUMENTAL=1, or
     * LANGUAGE zxx ("no linguistic content", what MusicBrainz Picard writes).
     */
    fun tagged(item: JmLibraryScan.Item): Boolean =
        item.tag("INSTRUMENTAL") == "1" || item.tag("LANGUAGE").equals("zxx", ignoreCase = true) ||
            item.instrumentalText // 2.0: lyrics that only say "(Instrumental)"

    /**
     * Once (2.0): songs whose lyrics only say "(Instrumental)" are given the
     * Instrumental switch's tags (INSTRUMENTAL=1, LANGUAGE zxx) and the app's mark.
     */
    fun convertPlaceholders(context: Context, items: List<JmLibraryScan.Item>) {
        val prefs = context.getSharedPreferences("jm_no_lyrics_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_CONVERTED, false) || items.isEmpty()) return
        prefs.edit().putBoolean(KEY_CONVERTED, true).apply()
        val todo = items.filter { it.instrumentalText && !(it.tag("INSTRUMENTAL") == "1" && it.tag("LANGUAGE").equals("zxx", true)) }
        if (todo.isNotEmpty()) set(context, todo, on = true)
    }

    private const val KEY_CONVERTED = "placeholders_converted_v1"

    /** Marked in the app or in the file. */
    fun isMarked(item: JmLibraryScan.Item): Boolean = has(item.path) || tagged(item)

    /** True when [uri] points to a local song marked instrumental (app mark, file tags, or cached scan). */
    fun isInstrumentalUri(context: Context, uri: String?): Boolean {
        if (uri == null) return false
        init(context)
        val path = runCatching { JmLrc.pathOf(context, android.net.Uri.parse(uri)) }.getOrNull() ?: return false
        if (has(path)) return true
        return JmLibraryScan.items.value?.firstOrNull { it.path == path }?.let(::isMarked) == true
    }

    /** True when [lines] only say the song is instrumental. */
    fun isInstrumentalText(lines: List<com.music.bitchord.data.lyrics.LyricLine>): Boolean =
        lines.isNotEmpty() && JmLrc.instrumentalOnly(lines.joinToString("\n") { it.text })

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /**
     * Marks [items] instrumental ([on]) or not, in the app at once and in the
     * files (FLAC and MP3) through the safe write: INSTRUMENTAL=1 and LANGUAGE
     * zxx, so other players and taggers see it. Switching off takes both out
     * (LANGUAGE only when it is zxx). Other files keep the app's mark only.
     */
    fun set(context: Context, items: List<JmLibraryScan.Item>, on: Boolean) {
        val app = context.applicationContext
        mark(app, items.map { it.path }, on)
        scope.launch {
            val written = ArrayList<String>()
            for (item in items) {
                if (item.info == null || !JmFlacTags.taggable(item.path)) continue
                val edit: Map<String, String?> = if (on) mapOf("INSTRUMENTAL" to "1", "LANGUAGE" to "zxx")
                    else buildMap<String, String?> { put("INSTRUMENTAL", null); if (item.tag("LANGUAGE").equals("zxx", true)) put("LANGUAGE", null) }
                if (!on && !tagged(item)) continue
                if (on && item.tag("INSTRUMENTAL") == "1" && item.tag("LANGUAGE").equals("zxx", true)) continue
                JmTagWriter.write(app, item.path, JmFlacTags.Edit(set = edit))
                written += item.path
            }
            if (written.isNotEmpty()) JmLibraryScan.reread(written.toSet())
        }
    }

    /** Marks [paths] as not needing lyrics ([on]) or needing them again. */
    @Synchronized
    fun mark(context: Context, paths: Collection<String>, on: Boolean) {
        init(context)
        _paths.value = if (on) _paths.value + paths else _paths.value - paths.toSet()
        val f = file ?: return
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(JSONArray(_paths.value.sorted()).toString())
            tmp.renameTo(f)
        }
    }
}
