package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * JM Player's music folders (SCOPE.md, Library and browsing): only songs
 * inside these folders are scanned, shown and played from the library. With
 * none chosen, every audio folder on the phone counts, as in BitChord.
 *
 * Folders are stored as the tree URIs the system folder picker returns, in
 * JM Player's own preferences file.
 */
object JmMusicFolders {
    private const val PREFS = "jm_music_folders"
    private const val KEY = "folders"

    private val _folders = MutableStateFlow<List<String>>(emptyList())
    val folders: StateFlow<List<String>> = _folders.asStateFlow()

    /** The chosen folders as lowercase absolute paths, for the scan. */
    @Volatile private var paths: List<String> = emptyList()

    fun init(context: Context) {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            .orEmpty()
        publish(stored)
    }

    fun add(context: Context, treeUri: String) {
        if (treeUri.isBlank() || treeUri in _folders.value) return
        save(context, _folders.value + treeUri)
    }

    fun remove(context: Context, treeUri: String) {
        save(context, _folders.value - treeUri)
    }

    /** Whether a file at [path] (MediaStore's DATA column) belongs to the library. */
    fun allows(path: String?): Boolean = isInside(path, paths)

    /** [path] is inside one of [folders] (normalized paths); no folders means everything. */
    internal fun isInside(path: String?, folders: List<String>): Boolean {
        if (folders.isEmpty()) return true
        val candidate = path?.let(::normalize) ?: return false
        return folders.any { candidate == it || candidate.startsWith("$it/") }
    }

    /** "Music/Malayalam" style label for a folder row. */
    fun label(treeUri: String): String = folderOf(treeUri)?.second ?: treeUri

    /** The folder's absolute path, for a row's subtitle. */
    fun displayPath(treeUri: String): String? = folderOf(treeUri)?.first

    private fun save(context: Context, list: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, list.joinToString("\n")).apply()
        publish(list)
    }

    private fun publish(list: List<String>) {
        paths = list.mapNotNull { folderOf(it)?.first?.let(::normalize) }
        _folders.value = list
    }

    /** (absolute path, label) for a picker tree URI; same mapping BitChord uses for its one folder. */
    private fun folderOf(treeUri: String): Pair<String, String>? = runCatching {
        folderOfDocumentId(DocumentsContract.getTreeDocumentId(Uri.parse(treeUri)))
    }.getOrNull()

    internal fun folderOfDocumentId(documentId: String): Pair<String, String> {
        if (documentId.startsWith("raw:")) {
            val path = documentId.removePrefix("raw:").trimEnd('/')
            return path to path.substringAfterLast('/')
        }
        val volume = documentId.substringBefore(':')
        val relative = documentId.substringAfter(':', "").trim('/')
        val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
        return listOf(root, relative).filter { it.isNotBlank() }.joinToString("/") to relative.ifBlank { volume }
    }

    internal fun normalize(path: String): String = path.replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)
}
