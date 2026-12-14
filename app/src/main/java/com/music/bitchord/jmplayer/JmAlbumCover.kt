package com.music.bitchord.jmplayer

import android.graphics.BitmapFactory
import java.io.File

/**
 * When one song of an album gets a new cover in the tag editor, the album's
 * other songs whose cover is missing or smaller get the same picture, so a
 * fix made from Library health's Artwork lists (No cover, Under 500 px,
 * Under 1000 px, All) covers the whole album at once.
 *
 * "The same album": the same album tag, and the same album artist when the
 * songs have one, else the same folder. Songs with an equal or bigger cover
 * are left alone, and only files the tag writer can write (FLAC, MP3).
 */
object JmAlbumCover {
    /** The picture's smaller side in pixels, from its tag fields or, when those are 0, the image itself. */
    fun pixels(pic: JmFlacTags.Picture): Int {
        if (pic.width > 0 && pic.height > 0) return minOf(pic.width, pic.height)
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(pic.data, 0, pic.data.size, b) }
        return if (b.outWidth > 0 && b.outHeight > 0) minOf(b.outWidth, b.outHeight) else 0
    }

    /** The other songs of [path]'s album that a cover [px] pixels across would improve. */
    fun siblings(path: String, px: Int, items: List<JmLibraryScan.Item>): List<String> {
        if (px <= 0) return emptyList()
        val me = items.firstOrNull { it.path == path } ?: return emptyList()
        val album = me.album.trim().lowercase().takeIf { it.isNotEmpty() } ?: return emptyList()
        val albumArtist = me.tag("ALBUMARTIST")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        return items.filter { other ->
            other.path != path &&
                other.album.trim().lowercase() == album &&
                sameAlbum(albumArtist, other.tag("ALBUMARTIST")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }, me.folderPath, other.folderPath) &&
                (other.info?.cover?.let { minOf(it.first, it.second) < px } ?: true) &&
                JmFlacTags.canWrite(File(other.path))
        }.map { it.path }
    }

    internal fun sameAlbum(mine: String?, theirs: String?, myFolder: String, theirFolder: String): Boolean =
        if (mine != null && theirs != null) mine == theirs else myFolder == theirFolder
}
