package com.music.bitchord.jmplayer

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.ACTION_HEIGHT
import com.music.bitchord.ui.components.ALERT_CORNER
import com.music.bitchord.ui.components.ALERT_WIDTH
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Song info for a song on the phone. BitChord's dialog asks YouTube for album,
 * date and view counts, which a local song never has, so it showed "Not
 * available" everywhere. This one reads the file itself, the same tags the
 * tag editor shows, plus what the file is (format, rate, size) and what the
 * library tools found about it.
 */
object JmSongInfo {
    private val SYNCED = Regex("""\[\d{1,3}:\d{2}""")

    fun isLocal(song: Song): Boolean = !song.localPath.isNullOrBlank() || !song.localUri.isNullOrBlank()

    fun pathOf(context: Context, song: Song): String? =
        song.localPath?.takeIf { it.isNotBlank() }
            ?: song.localUri?.let { JmLrc.pathOf(context, Uri.parse(it)) }

    /** Label resource and value, in the order shown; empty values are left out. */
    suspend fun rows(context: Context, song: Song): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        val path = pathOf(context, song)
        val file = path?.let(::File)?.takeIf { it.isFile }
            ?: return@withContext listOfNotNull(song.albumName?.let { R.string.song_info_album to it })
        val flac = JmFlacTags.info(file)
        val tags = LinkedHashMap<Int, String?>()
        var rate = 0
        var bits = 0
        var kbps: Int? = null
        var lengthMs: Long? = null
        if (flac != null) {
            tags[R.string.jm_tag_album] = flac.get("ALBUM")
            tags[R.string.jm_tag_album_artist] = flac.get("ALBUMARTIST") ?: flac.get("ALBUM ARTIST")
            tags[R.string.jm_tag_genre] = flac.get("GENRE")
            tags[R.string.jm_tag_year] = flac.get("DATE") ?: flac.get("YEAR")
            tags[R.string.jm_tag_track] = flac.get("TRACKNUMBER")?.let { n -> flac.get("TRACKTOTAL")?.let { "$n of $it" } ?: n }
            tags[R.string.jm_info_disc] = flac.get("DISCNUMBER")?.let { n -> flac.get("DISCTOTAL")?.let { "$n of $it" } ?: n }
            tags[R.string.jm_info_composer] = flac.get("COMPOSER")
            rate = flac.rate
            bits = flac.bits
        }
        // Length and bitrate (and every tag of a file that isn't FLAC) come from Android's reader.
        runCatching {
            MediaMetadataRetriever().apply { setDataSource(file.path) }.let { r ->
                try {
                    fun m(key: Int) = r.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
                    if (flac == null) {
                        tags[R.string.jm_tag_album] = m(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        tags[R.string.jm_tag_album_artist] = m(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        tags[R.string.jm_tag_genre] = m(MediaMetadataRetriever.METADATA_KEY_GENRE)
                        tags[R.string.jm_tag_year] = m(MediaMetadataRetriever.METADATA_KEY_YEAR)
                        tags[R.string.jm_tag_track] = m(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                        tags[R.string.jm_info_disc] = m(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                        tags[R.string.jm_info_composer] = m(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                        if (Build.VERSION.SDK_INT >= 31) {
                            rate = m(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
                            bits = m(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0
                        }
                    }
                    lengthMs = m(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    kbps = m(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let { it / 1000 }
                } finally {
                    r.release()
                }
            }
        }
        val ms = lengthMs
        if (kbps == null && ms != null && ms > 0) kbps = (file.length() * 8 / ms).toInt()

        val out = ArrayList<Pair<Int, String>>()
        tags.forEach { (label, value) -> if (!value.isNullOrBlank()) out += label to value }
        if (out.none { it.first == R.string.jm_tag_album }) song.albumName?.takeIf { it.isNotBlank() }?.let { out.add(0, R.string.jm_tag_album to it) }

        val format = file.extension.uppercase(Locale.ROOT)
        out += R.string.jm_quality_format to listOfNotNull(
            format,
            bits.takeIf { it > 0 }?.let { "$it-bit" },
            rate.takeIf { it > 0 }?.let { "%.1f kHz".format(Locale.ROOT, it / 1000f).replace(".0 ", " ") },
        ).joinToString(" · ")
        kbps?.takeIf { it > 0 }?.let { out += R.string.jm_quality_bitrate to "$it kbps" }
        ms?.takeIf { it > 0 }?.let { out += R.string.jm_info_length to "%d:%02d".format(it / 60000, it / 1000 % 60) }
        out += R.string.jm_info_size to Formatter.formatShortFileSize(context, file.length())

        JmQuality.ready(context)
        JmQuality.results.value[file.path]?.takeIf { it.stamp == JmQuality.stamp(file) }?.let { r ->
            out += R.string.jm_info_quality to context.getString(verdictLabel(r.verdict))
        }
        if (flac != null) {
            val lyrics = flac.get(WORD_LYRICS_FIELD)?.let { R.string.jm_info_lyrics_words }
                ?: (flac.get("LYRICS") ?: flac.get("UNSYNCEDLYRICS"))?.let {
                    if (SYNCED.containsMatchIn(it)) R.string.jm_info_lyrics_synced else R.string.jm_info_lyrics_plain
                }
                ?: R.string.jm_info_lyrics_none
            out += R.string.jm_info_lyrics to context.getString(lyrics)
            out += R.string.jm_info_cover to (flac.cover?.let { (w, h) -> "$w × $h" } ?: context.getString(R.string.jm_info_lyrics_none))
        }
        out += R.string.jm_info_folder to file.parent.orEmpty().removePrefix("/storage/emulated/0/")
        out
    }

    fun verdictLabel(v: JmQualityMath.Verdict): Int = when (v) {
        JmQualityMath.Verdict.GENUINE -> R.string.jm_quality_verdict_genuine
        JmQualityMath.Verdict.LOSSY -> R.string.jm_quality_verdict_lossy
        JmQualityMath.Verdict.MAYBE_LOSSY -> R.string.jm_quality_verdict_maybe
        JmQualityMath.Verdict.UPSAMPLED -> R.string.jm_quality_verdict_upsampled
        JmQualityMath.Verdict.WRONG_BITRATE -> R.string.jm_quality_verdict_bitrate
        JmQualityMath.Verdict.UNKNOWN -> R.string.jm_quality_verdict_unknown
    }
}

/** Drawn as the same alert card as BitChord's Song info, so it looks the same. */
@Composable
internal fun JmSongInfoDialog(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val rows by produceState<List<Pair<Int, String>>?>(null, song.localPath, song.localUri) {
        value = runCatching { JmSongInfo.rows(context.applicationContext, song) }.getOrDefault(emptyList())
    }
    val onSurface = MaterialTheme.colorScheme.onSurface
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(ALERT_WIDTH + 30.dp)
                .clip(RoundedCornerShape(ALERT_CORNER))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 19.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.song_info),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                    color = onSurface, textAlign = TextAlign.Center,
                )
                Text(
                    song.title, Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (song.artist.isNotBlank()) {
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = onSurface.copy(alpha = 0.6f), textAlign = TextAlign.Center,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AlertRule()
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val list = rows
                if (list == null) {
                    Box(Modifier.fillMaxWidth().height(ACTION_HEIGHT * 2), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = onSurface.copy(alpha = 0.5f), strokeWidth = 2.dp)
                    }
                } else {
                    list.forEachIndexed { i, (label, value) ->
                        if (i > 0) AlertRule(Modifier.padding(start = 16.dp))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = ACTION_HEIGHT).padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(label),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                color = onSurface.copy(alpha = 0.6f),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                value, Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                color = onSurface, textAlign = TextAlign.End,
                            )
                        }
                    }
                }
            }
            AlertRule()
            AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = onDismiss)
        }
    }
}
