package com.music.bitchord.jmplayer

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.size.Dimension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Full-resolution covers for device files.
 *
 * BitChord reads a song's cover through MediaStore (`…/audio/media/<id>/albumart`),
 * and Android answers with its own thumbnail: scaled down (often to about
 * 512px) and re-saved as JPEG. Fine for a list row, soft in the full player.
 *
 * For large requests (the player, page headers) this hands Coil the picture
 * embedded in the file itself, byte for byte, or a cover image in the song's
 * folder. The extracted copy is kept on disk, keyed by the file's id and
 * modification time, so it is read from the file once. Small requests (rows,
 * cards) keep Android's thumbnail: it is quick and sharp enough at that size.
 */
class JmFullArt(context: Context) : Interceptor {
    private val app = context.applicationContext
    private val dir by lazy { File(app.cacheDir, "jm_full_art").apply { mkdirs() } }
    /** Files known to have no cover of their own, so they aren't opened again. */
    private val none: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        if (!JmOffline.ENABLED) return chain.proceed()
        val data = chain.request.data.toString()
        val base = mediaUri(data) ?: return chain.proceed()
        if (!isLarge(chain.size.width) && !isLarge(chain.size.height)) return chain.proceed()
        val full = withContext(Dispatchers.IO) { runCatching { fullCover(base) }.getOrNull() }
            ?: return chain.proceed()
        return chain.withRequest(chain.request.newBuilder().data(full).build()).proceed()
    }

    /** A file:// path to the full cover for the MediaStore row [base], or null. */
    private fun fullCover(base: Uri): String? {
        val row = app.contentResolver.query(
            base,
            arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.SIZE),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) Triple(c.getString(0), c.getLong(1), c.getLong(2)) else null } ?: return null
        val (path, modified, size) = row
        val key = "${base.lastPathSegment}-$modified-$size"
        if (key in none) return null
        File(dir, "$key.img").takeIf { it.length() > 0 }?.let { return "file://${it.absolutePath}" }
        val picture = embedded(base) ?: folderCover(path)
        if (picture == null) {
            none += key
            return null
        }
        // Older copies of this file's cover go; one per file.
        dir.listFiles { f -> f.name.startsWith("${base.lastPathSegment}-") }?.forEach { it.delete() }
        val out = File(dir, "$key.img")
        val tmp = File(dir, "$key.tmp")
        tmp.writeBytes(picture)
        if (!tmp.renameTo(out)) { tmp.delete(); return null }
        return "file://${out.absolutePath}"
    }

    private fun embedded(uri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(app, uri)
            retriever.embeddedPicture?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** cover.jpg, folder.png and the like beside the song, largest first among equals. */
    private fun folderCover(path: String?): ByteArray? {
        val folder = path?.let { File(it).parentFile } ?: return null
        val images = folder.listFiles { f ->
            f.isFile && f.extension.lowercase() in IMAGE_TYPES && f.nameWithoutExtension.lowercase() in COVER_NAMES
        } ?: return null
        val best = images.minWithOrNull(compareBy<File> { COVER_NAMES.indexOf(it.nameWithoutExtension.lowercase()) }.thenByDescending { it.length() })
        return best?.readBytes()
    }

    internal companion object {
        /** Requests at least this many pixels across get the full cover. */
        const val LARGE_PX = 600
        private val IMAGE_TYPES = setOf("jpg", "jpeg", "png", "webp")
        private val COVER_NAMES = listOf("cover", "folder", "front", "album", "albumart", "artwork")

        /** The MediaStore audio row behind a `…/audio/media/<id>/albumart` cover, or null. */
        fun mediaUri(data: String): Uri? = if (isMediaArt(data)) Uri.parse(data.removeSuffix("/albumart")) else null

        /** Whether [data] is MediaStore's cover for one audio file. */
        fun isMediaArt(data: String): Boolean =
            data.startsWith("content://media/") && data.endsWith("/albumart") && data.contains("/audio/media/")

        fun isLarge(dimension: Dimension): Boolean =
            dimension !is Dimension.Pixels || dimension.px >= LARGE_PX
    }
}
