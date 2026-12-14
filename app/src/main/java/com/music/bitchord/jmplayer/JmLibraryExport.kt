package com.music.bitchord.jmplayer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Export library for AI: every song on the phone as one text file, with the
 * instructions an AI app needs at the top, so it can pick songs (looking things
 * up online where the tags fall short) and answer with an .m3u8 that
 * Library > Playlists > Import reads. Nothing leaves the phone unless the
 * listener shares the file.
 */
object JmLibraryExport {
    const val FILE_NAME = "JM Player library.txt"

    data class Row(
        val path: String,
        val title: String,
        val artist: String,
        val album: String = "",
        val albumArtist: String = "",
        val year: String = "",
        val genre: String = "",
        val seconds: Int? = null,
        val bpm: String = "",
        val language: String = "",
    )

    private val COLUMNS = listOf("path", "title", "artist", "album", "album_artist", "year", "genre", "seconds", "bpm", "language")

    /** The file's text: instructions, a header line, then one tab-separated line per song. */
    internal fun text(rows: List<Row>): String = buildString {
        append("# JM Player library: ").append(rows.size).append(" songs on my phone.\n")
        append("# Each line after the header is one song, columns separated by tabs. Empty means the tag is missing.\n")
        append("# genre can hold several, separated by \"; \". seconds is the length.\n")
        append("#\n")
        append("# What I want from you: I'll describe a playlist. Pick songs ONLY from this list. Where the tags don't say\n")
        append("# enough (year, genre, mood, language), look the song up online. Never add a song that isn't in this list.\n")
        append("# Answer with an .m3u8 playlist file named after the playlist, in exactly this form:\n")
        append("#   #EXTM3U\n")
        append("#   #EXTINF:<seconds>,<artist> - <title>\n")
        append("#   <path, copied character for character from the path column>\n")
        append("# (the #EXTINF line and the path line repeat for each song, in the order you want them played).\n")
        append("# I'll import that file in JM Player (Library > Playlists > Import).\n")
        append("#\n")
        append(COLUMNS.joinToString("\t")).append('\n')
        for (r in rows) {
            listOf(r.path, r.title, r.artist, r.album, r.albumArtist, r.year, r.genre, r.seconds?.toString().orEmpty(), r.bpm, r.language)
                .joinTo(this, "\t") { it.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim() }
            append('\n')
        }
    }

    /** [songs] with what their files' tags add (from the Library health scan when the file is unchanged). */
    private fun rows(context: Context, songs: List<Song>): List<Row> {
        val kept = runCatching { JmScanCache.load(context) }.getOrDefault(emptyMap())
        return songs.mapNotNull { song ->
            val path = song.localPath ?: return@mapNotNull null
            val file = File(path)
            val k = kept[path]
            val info = when {
                !JmFlacTags.taggable(path) -> null
                k?.info != null && k.size == file.length() && k.modified == file.lastModified() -> k.info
                else -> runCatching { JmFlacTags.info(file) }.getOrNull()
            }
            fun tag(key: String) = info?.all(key)?.joinToString("; ").orEmpty()
            Row(
                path = path,
                title = song.title,
                artist = song.artist,
                album = song.albumName.orEmpty().ifBlank { tag("ALBUM") },
                albumArtist = tag("ALBUMARTIST"),
                year = tag("DATE").take(4).ifBlank { tag("YEAR").take(4) },
                genre = tag("GENRE"),
                seconds = JmM3u.seconds(song.durationText),
                bpm = JmRulePlaylists.bpmOf(tag("BPM"))?.let { String.format(Locale.ROOT, "%.0f", it) }.orEmpty(),
                language = tag("LANGUAGE"),
            )
        }.sortedWith(compareBy({ it.artist.lowercase(Locale.ROOT) }, { it.album.lowercase(Locale.ROOT) }, { it.title.lowercase(Locale.ROOT) }))
    }

    /** Writes the file for sharing and returns its address and the song count, or null when it fails. */
    suspend fun write(context: Context): Pair<Uri, Int>? = withContext(Dispatchers.IO) {
        runCatching {
            val rows = rows(context, JmLocalLibrary.songs(context))
            val folder = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(folder, FILE_NAME)
            file.writeText(text(rows))
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file) to rows.size
        }.getOrNull()
    }

    /** Opens the share sheet for the file, so it can go straight to an AI app (or be saved). */
    fun share(context: Context, uri: Uri, title: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, FILE_NAME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
