package com.music.bitchord.jmplayer

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File

/**
 * Songs marked "Lyrics not needed" in Library health (instrumentals and the
 * like): they leave the No lyrics and Untimed lyrics lists and don't count
 * against the score. Kept in `files/jm_no_lyrics.json` by file path, and in
 * the backup with the lyrics. Nothing is written into the song files.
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
