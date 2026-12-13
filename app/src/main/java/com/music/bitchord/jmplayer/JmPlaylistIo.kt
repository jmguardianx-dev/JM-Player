package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.OfflinePlaylists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * M3U import and export for the phone's playlists (SCOPE.md, Playlists). The
 * file work is here; the matching is [JmM3u]; the rows and the report are
 * [JmPlaylistRows].
 */
object JmPlaylistIo {
    /** A playlist file read and matched, waiting for the listener to confirm. */
    data class Import(val title: String, val report: JmM3u.Report)

    /** Reads the playlist at [uri] and matches it to the phone's songs. */
    suspend fun read(context: Context, uri: Uri): Import = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val entries = JmM3u.parse(decode(bytes))
        val library = JmLocalLibrary.songs(context)
        Import(titleOf(context, uri), JmM3u.match(entries, library))
    }

    /** Saves an import as a new playlist, in the file's order, with the confirmed unsure picks. */
    fun save(import: Import, title: String, confirmed: Set<Int>): OfflinePlaylist {
        val songs = import.report.results.mapIndexedNotNull { i, r ->
            when (r) {
                is JmM3u.Result.Matched -> r.song
                is JmM3u.Result.Unsure -> r.song.takeIf { i in confirmed }
                is JmM3u.Result.Missing -> null
            }
        }
        return OfflinePlaylists.create(title.ifBlank { import.title }, songs)
    }

    /**
     * Writes the playlists [ids] (all when null) that have songs in them into the folder [treeUri] as
     * `<title>.m3u8`, replacing a file of the same name. Paths under that
     * folder are written relative to it. Returns how many were written.
     */
    suspend fun exportAll(context: Context, treeUri: Uri, ids: Set<String>? = null): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val base = JmMusicFolders.folderOfDocumentId(treeId).first
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        val existing = children(context, treeUri, treeId)
        var written = 0
        for (playlist in OfflinePlaylists.playlists.value) {
            if (ids != null && playlist.id !in ids) continue
            if (playlist.songs.none { it.localPath != null }) continue
            val name = fileName(playlist.title)
            val target = existing[name.lowercase()]
                ?: DocumentsContract.createDocument(resolver, parent, "audio/x-mpegurl", name)
                ?: continue
            val text = JmM3u.write(playlist.songs, relativeTo = base)
            val ok = runCatching {
                resolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
            }.getOrDefault(false)
            if (ok) written++
        }
        written
    }

    /** "My Mix / 2024?" as a file name that every file system takes. */
    internal fun fileName(title: String): String {
        val clean = title.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_").trim().trim('.').ifBlank { "Playlist" }
        return "${clean.take(120)}.m3u8"
    }

    /** UTF-8 when the bytes are valid UTF-8 (M3U8, most M3U), else Windows-1252 (older M3U). */
    internal fun decode(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        String(bytes, charset("windows-1252"))
    }

    private fun titleOf(context: Context, uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Playlist"
        return name.replace(Regex("""\.m3u8?$""", RegexOption.IGNORE_CASE), "")
    }

    /** The folder's files by lower-cased name. */
    private fun children(context: Context, treeUri: Uri, treeId: String): Map<String, Uri> {
        val listing = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        val out = HashMap<String, Uri>()
        runCatching {
            context.contentResolver.query(
                listing,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    out[c.getString(1).lowercase()] = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0))
                }
            }
        }
        return out
    }
}
