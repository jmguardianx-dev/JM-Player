package com.music.bitchord.jmplayer

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * File moves for the Folders tab, following SCOPE's safe write flow: a copy is
 * written to a temporary file next to its target, checked byte for byte against
 * the original, then renamed into place; leftovers are deleted. On any failure
 * the original is untouched and no partial file is left behind.
 */
object JmSafeFile {
    private const val TEMP_PREFIX = ".jm-"
    private const val TEMP_SUFFIX = ".tmp"

    class Failure(message: String) : IOException(message)

    /** A file name typed by the user, or null if it can't be one. */
    fun cleanBase(input: String): String? {
        val name = input.trim()
        if (name.isEmpty() || name.length > 200 || name.startsWith('.')) return null
        if (name.any { it in "/\\:*?\"<>|" || it.code < 32 }) return null
        return name
    }

    /** Renames [src] to [newBase] plus its own extension, in the same folder. */
    fun rename(src: File, newBase: String): File {
        val base = cleanBase(newBase) ?: throw Failure("bad name")
        val ext = src.extension.takeIf { it.isNotEmpty() }?.let { ".$it" } ?: ""
        val dest = File(src.parentFile, base + ext)
        if (dest.path == src.path) return src
        if (dest.exists() && !dest.path.equals(src.path, ignoreCase = true)) throw Failure("exists")
        // A rename within a folder is atomic: the file is either renamed or untouched.
        if (!src.renameTo(dest)) throw Failure("rename failed")
        return dest
    }

    /** Copies [src] into [dir] under a free name, verified before it appears. */
    fun copyInto(src: File, dir: File): File {
        if (!src.isFile) throw Failure("missing")
        if (!dir.isDirectory) throw Failure("no folder")
        val dest = freeName(dir, src.name)
        val temp = File(dir, TEMP_PREFIX + dest.name + TEMP_SUFFIX)
        try {
            temp.delete()
            val srcMd = MessageDigest.getInstance("SHA-256")
            FileInputStream(src).use { input ->
                FileOutputStream(temp).use { output ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        srcMd.update(buf, 0, n)
                        output.write(buf, 0, n)
                    }
                    output.flush()
                    output.fd.sync()
                }
            }
            if (temp.length() != src.length() || !digest(temp).contentEquals(srcMd.digest())) throw Failure("verify failed")
            if (!temp.renameTo(dest)) throw Failure("swap failed")
            return dest
        } finally {
            temp.delete()
        }
    }

    /**
     * Moves [src] into [dir]. A plain rename where the folder is on the same
     * storage (atomic); otherwise a verified copy, and the original is deleted
     * only after it. If the original can't be deleted, the copy is taken back.
     */
    fun moveInto(src: File, dir: File): File {
        if (!src.isFile) throw Failure("missing")
        if (!dir.isDirectory) throw Failure("no folder")
        if (src.parentFile?.canonicalPath == dir.canonicalPath) return src
        val dest = freeName(dir, src.name)
        if (src.renameTo(dest)) return dest
        val copy = copyInto(src, dir)
        if (!src.delete()) {
            copy.delete()
            throw Failure("delete failed")
        }
        return copy
    }

    /** [name] in [dir], or "name (2).ext" and so on when it's taken. */
    fun freeName(dir: File, name: String): File {
        var file = File(dir, name)
        if (!file.exists()) return file
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var n = 2
        while (file.exists()) file = File(dir, "$base ($n)$ext").also { n++ }
        return file
    }

    /** Leftover temporary copies in [dir] from an interrupted run. */
    fun clearLeftovers(dir: File) {
        dir.listFiles { f -> f.name.startsWith(TEMP_PREFIX) && f.name.endsWith(TEMP_SUFFIX) }?.forEach { it.delete() }
    }

    private fun digest(file: File): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest()
    }
}
