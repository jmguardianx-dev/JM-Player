package com.music.bitchord.jmplayer

import android.content.Context
import android.media.MediaScannerConnection
import android.provider.MediaStore
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * The Library's refresh button.
 *
 * The app lists what Android's media library says, and Android only re-reads a
 * file's tags when its scanner gets round to it, which after a tag edit in
 * another app can take a long while. This asks the scanner to re-read, now,
 * every file that changed since it last looked: files edited after their
 * library row, new files in the music folders, and rows whose file is gone.
 * The page is then listed afresh.
 */
object JmRescan {
    /** True while a refresh runs, for the button's spinner. */
    val running = MutableStateFlow(false)

    private const val SCAN_TIMEOUT_MS = 120_000L
    private const val MAX_DEPTH = 12

    private val AUDIO = setOf("mp3", "m4a", "flac", "wav", "ogg", "opus", "aac", "webm", "3gp", "alac", "aiff", "aif", "wma", "ape", "dsf", "dff", "mka")

    /** Rescans what changed and returns how many files Android was asked to re-read. */
    suspend fun run(context: Context): Int {
        if (running.value) return 0
        running.value = true
        try {
            val app = context.applicationContext
            val stale = withContext(Dispatchers.IO) { staleFiles(app) }
            if (stale.isNotEmpty()) scan(app, stale)
            JmLocalLibrary.invalidate()
            JmAutoPlaylists.refresh(app)
            JmRulePlaylists.refresh(app)
            // Songs moved outside the app: point their playlist entries at the new place.
            runCatching { JmRelink.run(app) }
            // A changed cover keeps the same address; drop the copies held in memory.
            runCatching { SingletonImageLoader.get(app).memoryCache?.clear() }
            return stale.size
        } finally {
            running.value = false
        }
    }

    private class Row(val modifiedSec: Long, val size: Long)

    private fun staleFiles(context: Context): List<String> {
        val known = HashMap<String, Row>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.SIZE),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    known[path] = Row(c.getLong(1), c.getLong(2))
                }
            }
        }
        val onDisk = LinkedHashSet<String>()
        // The chosen music folders, all the way down, so new files and new subfolders are found.
        JmMusicFolders.folders.value.mapNotNull(JmMusicFolders::displayPath).forEach { walk(File(it), 0, onDisk) }
        // And every folder a known song is in, for libraries with no folders chosen.
        known.keys.mapNotNullTo(HashSet()) { File(it).parentFile }.forEach { dir ->
            dir.listFiles()?.forEach { if (it.isFile && it.isAudio()) onDisk += it.path }
        }
        return changed(known.mapValues { it.value.modifiedSec to it.value.size }, onDisk) { path ->
            val f = File(path)
            if (f.exists()) f.lastModified() / 1000 to f.length() else null
        }
    }

    /**
     * The paths to rescan: files on disk with no library row, or edited after
     * it, or a different size; and rows whose file is gone. [stat] gives a
     * file's modified time (seconds) and size, or null when it is gone.
     */
    internal fun changed(
        known: Map<String, Pair<Long, Long>>,
        onDisk: Set<String>,
        stat: (String) -> Pair<Long, Long>?,
    ): List<String> {
        val out = LinkedHashSet<String>()
        for (path in onDisk) {
            val now = stat(path) ?: continue
            val row = known[path]
            if (row == null || now.first > row.first || now.second != row.second) out += path
        }
        for (path in known.keys) if (path !in onDisk && stat(path) == null) out += path
        return out.toList()
    }

    private fun walk(dir: File, depth: Int, into: MutableSet<String>) {
        if (depth > MAX_DEPTH || dir.name.startsWith(".")) return
        val children = dir.listFiles() ?: return
        // Android's own rule: a folder holding .nomedia is left out of the library.
        if (children.any { it.name == ".nomedia" }) return
        for (child in children) {
            if (child.isDirectory) walk(child, depth + 1, into)
            else if (child.isAudio()) into += child.path
        }
    }

    private fun File.isAudio(): Boolean = extension.lowercase(Locale.ROOT) in AUDIO

    private suspend fun scan(context: Context, paths: List<String>) {
        withTimeoutOrNull(SCAN_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val left = AtomicInteger(paths.size)
                MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, _ ->
                    if (left.decrementAndGet() == 0 && cont.isActive) cont.resume(Unit)
                }
            }
        }
    }
}
