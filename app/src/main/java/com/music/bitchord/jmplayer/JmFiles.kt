package com.music.bitchord.jmplayer

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.media3.session.MediaController
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.playback.toMediaItem
import com.music.bitchord.playback.toSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

/**
 * File actions on songs: rename, move or copy to another music folder, delete,
 * and details. Writes need Android's All files access (Android 11 and newer).
 * Moves and copies go through [JmSafeFile]. After a change the song's rows in
 * the player queue, saved queues and playlists follow the file.
 */
object JmFiles {

    sealed interface Ask {
        val song: Song
        data class Delete(override val song: Song) : Ask
        data class Rename(override val song: Song) : Ask
        data class Move(override val song: Song, val copy: Boolean) : Ask
        data class Details(override val song: Song) : Ask
    }

    /** The dialog asked for from a song menu. */
    val ask = MutableStateFlow<Ask?>(null)

    /** Whether the All files access explanation is showing. */
    val askAccess = MutableStateFlow(false)

    /** Bumped after every change, so open folder pages re-read. */
    val changes = MutableStateFlow(0)

    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun canWrite(): Boolean = supported() && Environment.isExternalStorageManager()

    /** Whether [song] is a file on this phone that the actions can work on. */
    fun isFile(song: Song): Boolean = !song.localPath.isNullOrBlank()

    /** Opens the dialog for [action], or the access prompt first when writing isn't allowed yet. */
    fun request(action: Ask) {
        if (action !is Ask.Details && !canWrite()) {
            askAccess.value = true
            return
        }
        ask.value = action
    }

    fun accessIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))

    /** Shares the song's file through Android's share sheet. */
    fun share(context: Context, song: Song) {
        val uri = song.localUri?.let(Uri::parse) ?: return
        val mime = song.localPath?.substringAfterLast('.', "")?.lowercase()
            ?.let { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) } ?: "audio/*"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, song.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(send, song.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** The same file, whichever of its ids a row kept. */
    fun same(a: Song, b: Song): Boolean =
        (a.localUri != null && a.localUri == b.localUri) ||
            (a.localPath != null && a.localPath == b.localPath) ||
            a.videoId == b.videoId

    /** Folders a song can move or copy to: the music folders and the folders inside them. */
    fun targets(): List<File> {
        val roots = JmMusicFolders.folders.value.mapNotNull { JmMusicFolders.displayPath(it) }.map(::File)
            .ifEmpty { listOf(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)) }
        val out = LinkedHashSet<File>()
        fun walk(dir: File, depth: Int) {
            if (!dir.isDirectory || dir.name.startsWith('.')) return
            out += dir
            if (depth == 0) return
            dir.listFiles { f -> f.isDirectory }?.sortedBy { it.name.lowercase() }?.forEach { walk(it, depth - 1) }
        }
        roots.forEach { walk(it, 3) }
        return out.toList()
    }

    /** Deletes [song]'s file, takes it out of every queue and playlist. The player moves on if it was playing. */
    suspend fun delete(context: Context, controller: MediaController?, song: Song): Boolean {
        val path = song.localPath ?: return false
        val gone = withContext(Dispatchers.IO) {
            val file = File(path)
            val deleted = file.delete() || !file.exists()
            if (deleted) song.localUri?.let { uri -> runCatching { context.contentResolver.delete(Uri.parse(uri), null, null) } }
            deleted
        }
        if (!gone) return false
        scan(context, arrayOf(path))
        controller?.let { c ->
            val timeline = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            timeline.indices.reversed().filter { same(timeline[it], song) }.forEach { c.removeMediaItem(it) }
        }
        JmSavedQueues.replaceSong({ same(it, song) }, null)
        OfflinePlaylists.playlists.value.forEach { OfflinePlaylists.remove(OfflinePlaylists.PREFIX + it.id, song) }
        LocalPlaylistStore.playlists.value.forEach { playlist ->
            while (LocalPlaylistStore.getPlaylist(playlist.browseId)?.songs?.any { same(it, song) } == true) {
                LocalPlaylistStore.removeSong(playlist.browseId, song)
            }
        }
        changes.value++
        return true
    }

    enum class Result { DONE, BUSY, BAD_NAME, FAILED }

    suspend fun rename(context: Context, controller: MediaController?, song: Song, newBase: String): Result {
        if (JmSafeFile.cleanBase(newBase) == null) return Result.BAD_NAME
        if (isPlaying(controller, song)) return Result.BUSY
        val src = File(song.localPath ?: return Result.FAILED)
        val outcome = withContext(Dispatchers.IO) { runCatching { JmSafeFile.rename(src, newBase) } }
        val dest = outcome.getOrElse { e ->
            return if (e.message == "exists" || e.message == "bad name") Result.BAD_NAME else Result.FAILED
        }
        relink(context, controller, song, src, dest)
        return Result.DONE
    }

    suspend fun move(context: Context, controller: MediaController?, song: Song, dir: File, copy: Boolean): Result {
        if (!copy && isPlaying(controller, song)) return Result.BUSY
        val src = File(song.localPath ?: return Result.FAILED)
        val dest = withContext(Dispatchers.IO) {
            JmSafeFile.clearLeftovers(dir)
            runCatching { if (copy) JmSafeFile.copyInto(src, dir) else JmSafeFile.moveInto(src, dir) }.getOrNull()
        } ?: return Result.FAILED
        if (copy) {
            scan(context, arrayOf(dest.path))
            changes.value++
        } else {
            relink(context, controller, song, src, dest)
        }
        return Result.DONE
    }

    private fun isPlaying(controller: MediaController?, song: Song): Boolean =
        controller?.currentMediaItem?.toSong()?.let { same(it, song) } == true

    /** After a rename or move: the rows that pointed at [src] point at [dest]. */
    private suspend fun relink(context: Context, controller: MediaController?, song: Song, src: File, dest: File) {
        if (src.path == dest.path) return
        val uris = scan(context, arrayOf(src.path, dest.path))
        val moved = uris[dest.path]?.let { runCatching { LocalMediaRepository.songFromUri(context, it) }.getOrNull() }
            ?: song.copy(localPath = dest.path, title = song.title)
        controller?.let { c ->
            for (i in 0 until c.mediaItemCount) {
                if (i == c.currentMediaItemIndex) continue
                val old = c.getMediaItemAt(i).toSong()
                if (same(old, song)) c.replaceMediaItem(i, moved.copy(queueEntryId = old.queueEntryId, queueTier = old.queueTier).toMediaItem())
            }
        }
        JmSavedQueues.replaceSong({ same(it, song) }, moved)
        song.localUri?.let { OfflinePlaylists.jmRelink(it, moved) }
        changes.value++
    }

    /** Tells MediaStore about changed paths; the new content URI of each that exists. */
    private suspend fun scan(context: Context, paths: Array<String>): Map<String, Uri> =
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { cont ->
                val found = HashMap<String, Uri>()
                var left = paths.size
                MediaScannerConnection.scanFile(context.applicationContext, paths, null) { path, uri ->
                    synchronized(found) {
                        if (uri != null) found[path] = uri
                        left--
                        if (left == 0 && cont.isActive) cont.resume(HashMap(found))
                    }
                }
            }
        } ?: emptyMap()
}
