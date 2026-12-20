package com.music.bitchord.jmplayer

import android.content.Context
import android.media.MediaScannerConnection
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Every write into a song file from the lyrics and tag tools goes through here
 * ([JmFlacTags.write] does the safe write itself).
 *
 * The song that is playing is read from its file as it plays. An edit that
 * fits in the file's tag area changes nothing under the player and is written
 * at once; one that needs the whole file rewritten (a bigger cover, long
 * lyrics in a file with little room) waits until that song stops playing, and
 * is kept on the phone until then so closing the app doesn't lose it.
 */
object JmTagWriter {
    enum class Outcome { SAVED, LATER, NOT_FLAC, FAILED }

    /** Path of the song the player has loaded, kept up to date by the tools host. */
    @Volatile var playingPath: String? = null
        private set

    private val lock = Mutex()

    /** A waiting change that could not go into its file, for the tools host to show. */
    val notices = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    private val warned = java.util.Collections.synchronizedSet(HashSet<String>())
    private val savedListeners = java.util.concurrent.CopyOnWriteArrayList<(String) -> Unit>()

    /** [listener] hears the path of every waiting change that went into its file. */
    fun whenSaved(listener: (String) -> Unit) { savedListeners += listener }

    /** Why the last write of [path] failed, kept for the notice. */
    private val reasons = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var dir: File? = null

    fun init(context: Context) {
        dir = File(context.filesDir, "jm_pending_tags").apply { mkdirs() }
        refreshWaiting()
    }

    private val _waiting = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** How many song files have a change waiting for their song to stop playing. */
    val waiting: kotlinx.coroutines.flow.StateFlow<Int> = _waiting

    private fun refreshWaiting() {
        _waiting.value = dir?.listFiles { f -> f.name.endsWith(".json") }?.size ?: 0
    }

    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * Called by the playback service whenever the song changes, and with null
     * when playback ends, so waiting changes go into their files even while
     * the app isn't open (before, only the open app's screen did this, and a
     * change could wait for good).
     */
    fun onTrack(context: Context, item: androidx.media3.common.MediaItem?) {
        val app = context.applicationContext
        JmPerf.checkpoint() // the Performance page's day log, at each song change and when the player closes
        serviceScope.launch {
            val path = item?.let(::pathOfItem) ?: item?.mediaMetadata?.extras
                ?.getString(com.music.bitchord.playback.EXTRA_LOCAL_URI)?.let { JmLrc.pathOf(app, android.net.Uri.parse(it)) }
            playing(app, path)
        }
    }

    private fun pathOfItem(item: androidx.media3.common.MediaItem): String? =
        item.localConfiguration?.uri?.takeIf { it.scheme == "file" }?.path
            ?: item.mediaMetadata.extras?.getString(com.music.bitchord.playback.EXTRA_LOCAL_PATH)?.takeIf { it.isNotBlank() }

    fun pathOf(song: Song): String? = song.localPath?.takeIf { it.isNotBlank() }

    suspend fun write(context: Context, song: Song, edit: JmFlacTags.Edit): Outcome =
        pathOf(song)?.let { write(context, it, edit) } ?: Outcome.NOT_FLAC

    suspend fun write(context: Context, path: String, edit: JmFlacTags.Edit, rescanNow: Boolean = true): Outcome = withContext(Dispatchers.IO) {
        lock.withLock {
            val file = File(path)
            if (!JmFlacTags.canWrite(file)) return@withLock Outcome.NOT_FLAC // FLAC or MP3
            if (path == playingPath && !JmFlacTags.fitsInPlace(file, edit)) {
                hold(path, edit)
                return@withLock Outcome.LATER
            }
            val result = runCatching { JmFlacTags.write(file, edit) }
            result.exceptionOrNull()?.let { reasons[path] = it.message ?: it.javaClass.simpleName }
            val ok = result.isSuccess
            if (ok) {
                pendingFile(path)?.let { it.delete(); coverFile(path)?.delete() }
                // Only the tags changed: sound quality results and loudness measurements still hold.
                JmQuality.restamp(path)
                JmLoudness.restamp(path)
                if (edit.set.keys.any { it.startsWith("REPLAYGAIN_", ignoreCase = true) }) JmReplayGain.forgetAll()
                JmLyricsSaved.forget() // the lyrics read for the player may have just changed
                if (rescanNow) rescan(context, listOf(path))
                JmMotionFinder.afterTagWrite(path) // motion art follows a fixed album tag at once
            }
            if (ok) Outcome.SAVED else Outcome.FAILED
        }.also { refreshWaiting() }
    }

    /** The player moved on: writes what was waiting for songs that aren't playing now. */
    suspend fun playing(context: Context, path: String?) {
        playingPath = path
        val waiting = withContext(Dispatchers.IO) { dir?.listFiles { f -> f.name.endsWith(".json") }.orEmpty().toList() }
        for (f in waiting) {
            val (target, edit) = withContext(Dispatchers.IO) { runCatching { load(f) }.getOrNull() } ?: continue
            if (target == path) continue
            when (write(context, target, edit)) {
                Outcome.SAVED -> savedListeners.forEach { runCatching { it(target) } }
                // Kept and tried again at the next song change, and said once, rather
                // than dropped without a word (which left lyrics marked embedded that
                // never reached the file).
                Outcome.FAILED -> if (warned.add(target)) {
                    val onCard = !target.startsWith("/storage/emulated/")
                    notices.value = context.getString(
                        if (onCard) com.music.bitchord.R.string.jm_tag_waiting_failed_card else com.music.bitchord.R.string.jm_tag_waiting_failed,
                        target.substringAfterLast('/'), reasons[target].orEmpty(),
                    )
                }
                Outcome.LATER -> Unit
                Outcome.NOT_FLAC -> withContext(Dispatchers.IO) { f.delete(); coverFile(target)?.delete() }
            }
        }
        refreshWaiting()
    }

    fun rescan(context: Context, paths: List<String>) {
        if (paths.isEmpty()) return
        MediaScannerConnection.scanFile(context.applicationContext, paths.toTypedArray(), null, null)
        JmLocalLibrary.invalidate()
        JmFiles.changes.value++
    }

    private fun hold(path: String, edit: JmFlacTags.Edit) {
        // Two edits waiting for one song are merged, the newer winning.
        val prior = pendingFile(path)?.takeIf { it.isFile }?.let { runCatching { load(it) }.getOrNull()?.second }
        val merged = if (prior == null) edit else JmFlacTags.Edit(
            set = prior.set + edit.set,
            cover = edit.cover ?: prior.cover.takeUnless { edit.removeCover },
            removeCover = edit.removeCover || (prior.removeCover && edit.cover == null),
        )
        val set = JSONObject()
        merged.set.forEach { (k, v) -> set.put(k, v ?: JSONObject.NULL) }
        val o = JSONObject().put("path", path).put("removeCover", merged.removeCover).put("set", set)
        val cover = coverFile(path)
        val picture = merged.cover
        if (picture != null) {
            cover?.writeBytes(picture.data)
            o.put("cover", JSONObject().put("mime", picture.mime).put("w", picture.width).put("h", picture.height).put("depth", picture.depth))
        } else {
            cover?.delete()
        }
        pendingFile(path)?.writeText(o.toString())
    }

    private fun load(f: File): Pair<String, JmFlacTags.Edit> {
        val o = JSONObject(f.readText())
        val path = o.getString("path")
        val setObj = o.getJSONObject("set")
        val set = setObj.keys().asSequence().associateWith { k -> if (setObj.isNull(k)) null else setObj.getString(k) }
        val cover = o.optJSONObject("cover")?.let { c ->
            val bytes = coverFile(path)?.takeIf { it.isFile }?.readBytes() ?: return@let null
            JmFlacTags.Picture(3, c.optString("mime", "image/jpeg"), "", c.optInt("w"), c.optInt("h"), c.optInt("depth", 24), 0, bytes)
        }
        return path to JmFlacTags.Edit(set = set, cover = cover, removeCover = o.optBoolean("removeCover"))
    }

    private fun pendingFile(path: String): File? = dir?.let { File(it, sha1(path) + ".json") }
    private fun coverFile(path: String): File? = dir?.let { File(it, sha1(path) + ".img") }
    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
