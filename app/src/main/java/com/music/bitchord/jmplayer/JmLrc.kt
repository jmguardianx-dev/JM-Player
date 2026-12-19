package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.music.bitchord.data.lyrics.LrcLib
import java.io.File

/**
 * Sidecar `.lrc` files (SCOPE.md, Lyrics): `Song.lrc` next to `Song.flac`.
 *
 * The song's own lyrics are read in this order: timed lyrics inside the file,
 * then a sidecar `.lrc`, then untimed lyrics inside the file.
 */
object JmLrc {
    private const val MAX_BYTES = 1024 * 1024

    /** What the player should read for [uri], given what the file itself holds. */
    fun preferred(context: Context, uri: Uri, embedded: String?): String? {
        if (embedded != null && timed(embedded)) return embedded
        return sidecarFor(pathOf(context, uri))?.let(::readText) ?: embedded
    }

    /**
     * True when the lyrics only say the song is instrumental, as "(Instrumental)",
     * "[Instrumental]" or "♪ Instrumental ♪", timed or not (2.0).
     */
    fun instrumentalOnly(text: String): Boolean {
        val words = text.lineSequence()
            .map { it.replace(LRC_STAMP, "").trim() }
            .filter { it.isNotEmpty() && !LRC_META.matches(it) }
            .joinToString(" ")
            .lowercase()
            .replace(NOT_LETTER, "")
        return words == "instrumental"
    }

    private val LRC_STAMP = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]|<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
    private val LRC_META = Regex("""\[[a-zA-Z#]+:.*]""")
    private val NOT_LETTER = Regex("[^a-z]")

    fun timed(text: String): Boolean = LrcLib.parseLrc(text).any { it.timeMs > 0L && it.text.isNotBlank() }

    /** The `.lrc` beside the song at [path], whatever the case of its extension. */
    fun sidecarFor(path: String?): File? {
        val song = path?.let(::File) ?: return null
        val dir = song.parentFile ?: return null
        val base = song.nameWithoutExtension
        File(dir, "$base.lrc").takeIf { it.isFile }?.let { return it }
        return dir.listFiles()?.firstOrNull { it.isFile && it.extension.equals("lrc", true) && it.nameWithoutExtension == base }
    }

    fun readText(file: File): String? = runCatching {
        if (file.length() !in 1..MAX_BYTES.toLong()) return null
        JmPlaylistIo.decode(file.readBytes()).removePrefix("﻿").takeIf { it.isNotBlank() }
    }.getOrNull()

    fun pathOf(context: Context, uri: Uri): String? = when (uri.scheme) {
        "file" -> uri.path
        "content" -> runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        else -> null
    }
}
