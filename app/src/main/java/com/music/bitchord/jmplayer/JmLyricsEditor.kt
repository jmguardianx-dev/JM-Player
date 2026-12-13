package com.music.bitchord.jmplayer

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.toSong
import com.music.bitchord.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Builds and reads the lyrics editor's LRC (SCOPE.md, Lyrics editor). */
internal object JmLrcText {
    data class Line(val text: String, val timeMs: Long?)

    fun stamp(ms: Long): String {
        val cs = (ms.coerceAtLeast(0) + 5) / 10
        return String.format(Locale.ROOT, "[%02d:%02d.%02d]", cs / 6000, cs / 100 % 60, cs % 100)
    }

    /**
     * LRC for [lines]. Untimed when no line has a time; otherwise a line still
     * without one takes the time of the line before it, so none is lost.
     */
    fun build(lines: List<Line>): String {
        val kept = lines.filter { it.text.isNotBlank() }
        if (kept.none { it.timeMs != null }) return kept.joinToString("\n") { it.text.trim() }
        var last = 0L
        return kept.joinToString("\n") { line ->
            val t = line.timeMs ?: last
            last = t
            stamp(t) + line.text.trim()
        }
    }

    /** Lines of [lrc] for editing: times kept where it is timed, word timing dropped. */
    fun parse(lrc: String?): List<Line> {
        if (lrc.isNullOrBlank()) return emptyList()
        if (!JmLrc.timed(lrc)) return plain(lrc)
        return EmbeddedLyrics.linesOf(lrc).orEmpty().filter { it.text.isNotBlank() }.map { Line(it.text.trim(), it.timeMs) }
    }

    fun plain(text: String): List<Line> =
        text.lines().map { it.replace(Regex("""^(\[[^\]]*])+"""), "").trim() }.filter { it.isNotBlank() }.map { Line(it, null) }

    /** New text from the text box, keeping each line's time while the line is unchanged. */
    fun retext(old: List<Line>, text: String): List<Line> =
        plain(text).mapIndexed { i, line -> old.getOrNull(i)?.takeIf { it.text == line.text } ?: line }

    fun toLyricLines(lines: List<Line>): List<LyricLine> = build(lines).let { lrc ->
        if (lines.any { it.timeMs != null }) EmbeddedLyrics.linesOf(lrc).orEmpty()
        else lines.map { LyricLine(0L, it.text) }
    }
}

/**
 * The lyrics editor: paste or type the words, then play the song and tap
 * along to time each line, and save into the FLAC (never into an app-only
 * store).
 */
@Composable
internal fun JmLyricsEditor(song: Song, controller: MediaController?, viewModel: MainViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = remember { mutableStateListOf<JmLrcText.Line>() }
    var loaded by remember { mutableStateOf(false) }
    var timing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var isCurrent by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(song) {
        val found = withContext(Dispatchers.IO) {
            val path = song.localPath ?: song.localUri?.let { JmLrc.pathOf(context, Uri.parse(it)) }
            val info = path?.let { JmFlacTags.info(File(it)) }
            val own = info?.get("LYRICS") ?: info?.get("UNSYNCEDLYRICS") ?: info?.get(WORD_LYRICS_FIELD)
            own?.takeIf { JmLrc.timed(it) }
                ?: JmLrc.sidecarFor(path)?.let(JmLrc::readText)
                ?: own
                ?: JmLyricsStore.entryFor(song.localUri)?.lrc
        }
        lines.addAll(JmLrcText.parse(found))
        text = lines.joinToString("\n") { it.text }
        target = lines.indexOfFirst { it.timeMs == null }.coerceAtLeast(0)
        loaded = true
    }
    // Where the song is, while it is the one playing.
    LaunchedEffect(controller, song) {
        while (true) {
            val c = controller
            isCurrent = c?.currentMediaItem?.toSong()?.let { JmFiles.same(it, song) } == true
            isPlaying = isCurrent && c?.isPlaying == true
            if (isCurrent && c != null) position = c.currentPosition
            delay(100)
        }
    }
    LaunchedEffect(target, timing) { if (timing && lines.isNotEmpty()) listState.animateScrollToItem((target - 2).coerceAtLeast(0)) }

    fun save() {
        if (!JmTools.canWrite()) return
        saving = true
        val snapshot = lines.toList()
        scope.launch {
            val lrc = JmLrcText.build(snapshot)
            val outcome = JmTagWriter.write(
                context.applicationContext, song,
                JmFlacTags.Edit(set = mapOf("LYRICS" to lrc.ifBlank { null }, WORD_LYRICS_FIELD to null)),
            )
            saving = false
            JmTools.toast(context, outcome)
            if (outcome == JmTagWriter.Outcome.SAVED || outcome == JmTagWriter.Outcome.LATER) {
                JmLyricsStore.forget(song.localUri)
                if (isCurrent) viewModel.jmShowLyrics(JmLrcText.toLyricLines(snapshot))
                onDone()
            }
        }
    }

    JmToolScreen(stringResource(R.string.jm_lyrics_edit), onDone, actions = {
        TextButton(enabled = loaded && !saving, onClick = {
            if (!timing) {
                val next = JmLrcText.retext(lines.toList(), text)
                lines.clear(); lines.addAll(next)
            }
            if (lines.any { it.timeMs != null } && lines.any { it.timeMs == null }) confirmSave = true else save()
        }) { Text(stringResource(R.string.jm_tools_save)) }
    }) {
        if (!loaded || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            "${song.title} · ${song.artist}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
            maxLines = 1,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val words = stringResource(R.string.jm_lyrics_words)
            val time = stringResource(R.string.jm_lyrics_time)
            if (timing) OutlinedButton(onClick = { text = lines.joinToString("\n") { it.text }; timing = false }) { Text(words) }
            else Button(onClick = {}) { Text(words) }
            if (!timing) OutlinedButton(enabled = loaded, onClick = {
                val next = JmLrcText.retext(lines.toList(), text)
                lines.clear(); lines.addAll(next)
                target = lines.indexOfFirst { it.timeMs == null }.coerceAtLeast(0)
                timing = true
            }) { Text(time) }
            else Button(onClick = {}) { Text(time) }
        }

        if (!timing) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
                placeholder = { Text(stringResource(R.string.jm_lyrics_paste_hint)) },
            )
            Text(
                stringResource(R.string.jm_lyrics_words_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            return@JmToolScreen
        }

        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState) {
            itemsIndexed(lines) { i, line ->
                val selected = i == target
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background)
                        .clickable {
                            target = i
                            line.timeMs?.let { t -> if (isCurrent) controller?.seekTo(t) }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        line.timeMs?.let { JmLrcText.stamp(it).trim('[', ']') } ?: "--:--.--",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(76.dp),
                    )
                    Text(line.text, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (!isCurrent) {
                Text(stringResource(R.string.jm_lyrics_play_first), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { JmSearchPlay.play(controller, listOf(song), 0) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.jm_lyrics_play_now))
                }
                return@Column
            }
            Text(JmLrcText.stamp(position).trim('[', ']'), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { controller?.seekTo((position - 3000).coerceAtLeast(0)) }) { Text(stringResource(R.string.jm_lyrics_back3)) }
                OutlinedButton(onClick = { controller?.let { if (it.isPlaying) it.pause() else it.play() } }) {
                    Text(stringResource(if (isPlaying) R.string.jm_lyrics_pause else R.string.jm_lyrics_play))
                }
                OutlinedButton(enabled = target > 0, onClick = {
                    target -= 1
                    lines[target] = lines[target].copy(timeMs = null)
                }) { Text(stringResource(R.string.jm_lyrics_undo)) }
            }
            Button(
                enabled = target < lines.size,
                onClick = {
                    lines[target] = lines[target].copy(timeMs = controller?.currentPosition ?: position)
                    target += 1
                },
                modifier = Modifier.fillMaxWidth().height(64.dp),
            ) {
                Text(
                    if (target < lines.size) stringResource(R.string.jm_lyrics_tap) else stringResource(R.string.jm_lyrics_all_timed),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text(stringResource(R.string.jm_lyrics_untimed_title)) },
            text = { Text(stringResource(R.string.jm_lyrics_untimed_body, lines.count { it.timeMs == null })) },
            confirmButton = { TextButton(onClick = { confirmSave = false; save() }) { Text(stringResource(R.string.jm_tools_save)) } },
            dismissButton = { TextButton(onClick = { confirmSave = false }) { Text(stringResource(R.string.jm_cancel)) } },
        )
    }
}
