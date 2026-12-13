package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import com.music.bitchord.data.lyrics.toLrc
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What a song file holds already, so a confirmation can say what an embed replaces. */
internal enum class JmHeld { NONE, UNTIMED, TIMED }

internal fun jmHeld(path: String?): JmHeld {
    val info = path?.let { JmFlacTags.info(File(it)) } ?: return JmHeld.NONE
    val text = info.get("LYRICS") ?: info.get("UNSYNCEDLYRICS") ?: info.get(WORD_LYRICS_FIELD) ?: return JmHeld.NONE
    return if (JmLrc.timed(text)) JmHeld.TIMED else JmHeld.UNTIMED
}

private fun preview(lrc: String): List<String> = EmbeddedLyrics.linesOf(lrc).orEmpty().map { it.text }.filter { it.isNotBlank() }

@Composable
private fun kindOf(entry: JmLyricsStore.Entry): String = stringResource(
    if (entry.wordSynced) R.string.jm_lyrics_kind_words else R.string.jm_lyrics_kind_lines,
    entry.source.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
)

/** Embed one song's fetched lyrics, after showing them and what they replace. */
@Composable
internal fun JmEmbedOneDialog(entry: JmLyricsStore.Entry, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var held by remember { mutableStateOf<JmHeld?>(null) }
    LaunchedEffect(entry.uri) {
        held = withContext(Dispatchers.IO) { jmHeld(JmLrc.pathOf(context, Uri.parse(entry.uri))) }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.jm_lyrics_embed_title)) },
        text = {
            Column {
                Text("${entry.title} · ${entry.artist}", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(kindOf(entry), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.heightIn(max = 280.dp).padding(vertical = 8.dp).verticalScroll(rememberScrollState())) {
                    preview(entry.lrc).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
                when (held) {
                    JmHeld.TIMED, JmHeld.UNTIMED -> Text(stringResource(R.string.jm_lyrics_embed_replaces), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    else -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(enabled = held != null, onClick = {
                if (!JmTools.canWrite()) return@TextButton
                onDone()
                scope.launch { JmTools.toast(context, JmLyricsStore.embed(context.applicationContext, entry)) }
            }) { Text(stringResource(R.string.jm_lyrics_embed)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.jm_cancel)) } },
    )
}

/** Fetched lyrics not embedded yet: check them, then Embed, Discard, or Embed all. */
@Composable
internal fun JmLyricsReview(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending by JmLyricsStore.pending.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<String?>(null) }
    var confirmAll by remember { mutableStateOf<Int?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    JmToolScreen(stringResource(R.string.jm_review), onDone, actions = {
        if (pending.isNotEmpty() && progress == null) {
            TextButton(onClick = {
                if (!JmTools.canWrite()) return@TextButton
                scope.launch {
                    confirmAll = withContext(Dispatchers.IO) {
                        pending.count { jmHeld(JmLrc.pathOf(context, Uri.parse(it.uri))) != JmHeld.NONE }
                    }
                }
            }) { Text(stringResource(R.string.jm_lyrics_embed_all)) }
        }
    }) {
        progress?.let { (done, total) ->
            LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
        }
        if (pending.isEmpty()) {
            Text(stringResource(R.string.jm_review_empty), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(pending, key = { it.uri }) { entry ->
                Column(Modifier.fillMaxWidth().clickable { open = if (open == entry.uri) null else entry.uri }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text(entry.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${entry.artist} · ${kindOf(entry)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val lines = preview(entry.lrc)
                    (if (open == entry.uri) lines else lines.take(3)).forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { JmLyricsStore.discard(entry) }) { Text(stringResource(R.string.jm_lyrics_discard)) }
                        TextButton(onClick = { if (JmTools.canWrite()) JmTools.show(JmTools.Tool.EmbedOne(entry)) }) {
                            Text(stringResource(R.string.jm_lyrics_embed))
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }

    confirmAll?.let { replacing ->
        AlertDialog(
            onDismissRequest = { confirmAll = null },
            title = { Text(stringResource(R.string.jm_lyrics_embed_all)) },
            text = {
                Text(stringResource(R.string.jm_lyrics_embed_all_body, pending.size) +
                    if (replacing > 0) "\n\n" + stringResource(R.string.jm_lyrics_embed_all_replaces, replacing) else "")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmAll = null
                    val list = pending
                    scope.launch {
                        val tally = IntArray(JmTagWriter.Outcome.entries.size)
                        list.forEachIndexed { i, entry ->
                            progress = i to list.size
                            tally[JmLyricsStore.embed(context.applicationContext, entry).ordinal]++
                        }
                        progress = null
                        report(context, tally)
                    }
                }) { Text(stringResource(R.string.jm_lyrics_embed)) }
            },
            dismissButton = { TextButton(onClick = { confirmAll = null }) { Text(stringResource(R.string.jm_cancel)) } },
        )
    }
}

internal fun report(context: Context, tally: IntArray) {
    val text = context.getString(
        R.string.jm_tools_report,
        tally[JmTagWriter.Outcome.SAVED.ordinal],
        tally[JmTagWriter.Outcome.LATER.ordinal],
        tally[JmTagWriter.Outcome.FAILED.ordinal] + tally[JmTagWriter.Outcome.NOT_FLAC.ordinal],
    )
    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}

/** One sidecar `.lrc` that can go into its FLAC. */
private class LrcItem(val song: Song, val path: String, val text: String, val held: JmHeld)

/** Bulk embed: every `.lrc` beside a FLAC, with a preview before anything is written. */
@Composable
internal fun JmEmbedLrcScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LrcItem>?>(null) }
    var notFlac by remember { mutableStateOf(0) }
    var replaceTimed by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val out = ArrayList<LrcItem>()
            var other = 0
            for (song in JmLocalLibrary.songs(context)) {
                val path = song.localPath ?: continue
                val lrc = JmLrc.sidecarFor(path) ?: continue
                if (!path.endsWith(".flac", ignoreCase = true)) { other++; continue }
                val text = JmLrc.readText(lrc) ?: continue
                out += LrcItem(song, path, text, jmHeld(path))
            }
            notFlac = other
            items = out.sortedBy { it.song.title.lowercase() }
        }
    }
    val chosen = items.orEmpty().filter { it.held != JmHeld.TIMED || replaceTimed }

    JmToolScreen(stringResource(R.string.jm_lrc_bulk), onDone) {
        val list = items
        if (list == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@JmToolScreen
        }
        progress?.let { (done, total) -> LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth()) }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                stringResource(
                    R.string.jm_lrc_found, list.size,
                    list.count { it.held == JmHeld.NONE }, list.count { it.held == JmHeld.UNTIMED }, list.count { it.held == JmHeld.TIMED },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (notFlac > 0) {
                Text(stringResource(R.string.jm_lrc_not_flac, notFlac), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().clickable { replaceTimed = !replaceTimed }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = replaceTimed, onCheckedChange = { replaceTimed = it })
                Text(stringResource(R.string.jm_lrc_replace_timed), style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                enabled = chosen.isNotEmpty() && progress == null,
                onClick = {
                    if (!JmTools.canWrite()) return@Button
                    scope.launch {
                        val tally = IntArray(JmTagWriter.Outcome.entries.size)
                        chosen.forEachIndexed { i, item ->
                            progress = i to chosen.size
                            tally[embedLrc(context, item.path, item.text).ordinal]++
                        }
                        progress = null
                        report(context, tally)
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) { Text(stringResource(R.string.jm_lrc_embed_n, chosen.size)) }
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(chosen, key = { it.path }) { item ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(item.song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        item.song.artist + " · " + stringResource(
                            when (item.held) {
                                JmHeld.NONE -> R.string.jm_lrc_adds
                                JmHeld.UNTIMED -> R.string.jm_lrc_replaces_untimed
                                JmHeld.TIMED -> R.string.jm_lrc_replaces_timed
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Writes a sidecar's text into its FLAC: LYRICS gets line timing every player
 * reads; word timing, when the `.lrc` has it, goes to BITCHORD_LYRICS.
 */
internal suspend fun embedLrc(context: Context, path: String, text: String): JmTagWriter.Outcome {
    val lines = EmbeddedLyrics.linesOf(text).orEmpty()
    val words = lines.any { it.isWordSynced }
    val set = mapOf(
        "LYRICS" to if (words) lines.toLrc() else text,
        WORD_LYRICS_FIELD to if (words) text else null,
    )
    return JmTagWriter.write(context.applicationContext, path, JmFlacTags.Edit(set = set))
}
