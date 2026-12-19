package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.text.font.FontWeight
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.Chevron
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
import androidx.compose.runtime.key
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
    val text = info.lyrics() ?: return JmHeld.NONE
    return if (JmLrc.timed(text)) JmHeld.TIMED else JmHeld.UNTIMED
}

private fun preview(lrc: String): List<String> = EmbeddedLyrics.linesOf(lrc).orEmpty().map { it.text }.filter { it.isNotBlank() }

/** The Fetched lyrics filter tabs: all, word by word, line by line, untimed. */
internal enum class JmFetchedKind { ALL, WORDS, LINES, UNTIMED }

internal fun JmLyricsStore.Entry.kind(): JmFetchedKind = when {
    wordSynced -> JmFetchedKind.WORDS
    JmLrc.timed(lrc) -> JmFetchedKind.LINES
    else -> JmFetchedKind.UNTIMED
}

@Composable
private fun kindOf(entry: JmLyricsStore.Entry): String = stringResource(
    if (entry.wordSynced) R.string.jm_lyrics_kind_words else R.string.jm_lyrics_kind_lines,
    entry.source.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
)

/**
 * Fetched lyrics not embedded yet: each with what its file holds now. A tap
 * opens the side-by-side comparison ([JmLyricsCompareScreen]); Embed all
 * writes every one after a confirmation that says how many it replaces.
 */
@Composable
internal fun JmLyricsReview(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending by JmLyricsStore.pending.collectAsStateWithLifecycle()
    var confirmAll by remember { mutableStateOf<Int?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var held by remember { mutableStateOf<Map<String, JmHeld>>(emptyMap()) }
    var art by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var match by remember { mutableStateOf<Map<String, Int>>(emptyMap()) } // vs the song's own lyrics, when it has some
    var sync by remember { mutableStateOf<Map<String, JmLyricsCompare.Timing>>(emptyMap()) } // fetched timing vs the song's own
    var filter by remember { mutableStateOf(JmFetchedKind.ALL) }
    var confirmReject by remember { mutableStateOf(false) }
    // 2.0: a song opened from the list, then the next one after each decision, until Back.
    var comparing by remember { mutableStateOf<JmLyricsStore.Entry?>(null) }
    var order by remember { mutableStateOf<List<String>>(emptyList()) }
    // Drops what the songs themselves have caught up with (only a tier up is kept).
    LaunchedEffect(Unit) { JmLyricsStore.prune() }
    val kinds = remember(pending) { pending.associate { it.uri to it.kind() } }
    val shown = remember(pending, filter) { if (filter == JmFetchedKind.ALL) pending else pending.filter { kinds[it.uri] == filter } }
    LaunchedEffect(pending) {
        withContext(Dispatchers.IO) {
            val songs = JmLocalLibrary.songs(context).associateBy { it.localUri }
            art = pending.associate { it.uri to songs[it.uri]?.thumbnailUrl }
            val paths = pending.associate { it.uri to JmLrc.pathOf(context, Uri.parse(it.uri)) }
            held = pending.associate { it.uri to jmHeld(paths[it.uri]) }
            val pairs = pending.mapNotNull { e ->
                val own = JmLyricsCompare.inFile(paths[e.uri])?.takeIf { l -> l.any { it.text.isNotBlank() } } ?: return@mapNotNull null
                Triple(e.uri, own, EmbeddedLyrics.linesOf(e.words.ifEmpty { e.lrc }).orEmpty())
            }
            match = pairs.associate { (uri, own, got) -> uri to JmLyricsCompare.match(own, got).percent }
            sync = pairs.mapNotNull { (uri, own, got) -> JmLyricsCompare.timing(own, got)?.let { uri to it } }.toMap()
        }
    }

    JmPage(stringResource(R.string.jm_review_title), onDone, actions = {
        if (shown.isNotEmpty() && progress == null) {
            TextButton(onClick = { confirmReject = true }) {
                Text(stringResource(R.string.jm_lyrics_reject_all), color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = {
                if (!JmTools.canWrite()) return@TextButton
                confirmAll = shown.count { (held[it.uri] ?: JmHeld.NONE) != JmHeld.NONE }
            }) { Text(stringResource(R.string.jm_lyrics_embed_all), fontWeight = FontWeight.SemiBold) }
        }
    }) {
        progress?.let { (done, total) ->
            item(key = "progress") { LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
        }
        if (pending.isNotEmpty()) {
            item(key = "filter") {
                Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                    JmSegmented(
                        JmFetchedKind.entries.map { k ->
                            val n = if (k == JmFetchedKind.ALL) pending.size else kinds.values.count { it == k }
                            stringResource(
                                when (k) {
                                    JmFetchedKind.ALL -> R.string.jm_review_tab_all
                                    JmFetchedKind.WORDS -> R.string.jm_review_tab_words
                                    JmFetchedKind.LINES -> R.string.jm_review_tab_lines
                                    JmFetchedKind.UNTIMED -> R.string.jm_review_tab_untimed
                                },
                                n,
                            )
                        },
                        filter.ordinal,
                        { filter = JmFetchedKind.entries[it] },
                    )
                }
            }
        }
        if (pending.isNotEmpty() && shown.isEmpty()) {
            item(key = "none-here") {
                Box(Modifier.jmAppear(0)) {
                    JmCard { JmRowShell(SfIcons.Check, JmTint.Gray, stringResource(R.string.jm_review_tab_empty), null) }
                }
            }
        }
        if (pending.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                    JmCard {
                        JmRowShell(SfIcons.Check, JmTint.Green, stringResource(R.string.jm_review_none), stringResource(R.string.jm_review_empty))
                    }
                }
            }
        }
        itemsIndexed(shown, key = { _, it -> it.uri }) { index, entry ->
            Column(Modifier.animateItem().jmAppear(index)) {
                Row(
                    Modifier.fillMaxWidth().clickable { order = shown.map { it.uri }; comparing = entry }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JmArt(art[entry.uri])
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(entry.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            JmPill(kindOf(entry), JmTint.Blue)
                            when (held[entry.uri]) {
                                JmHeld.TIMED -> JmPill(stringResource(R.string.jm_review_in_file_timed), JmTint.Orange)
                                JmHeld.UNTIMED -> JmPill(stringResource(R.string.jm_review_in_file_plain), JmTint.Gray)
                                JmHeld.NONE -> JmPill(stringResource(R.string.jm_review_in_file_none), JmTint.Green)
                                null -> Unit
                            }
                        }
                        // The checks against the song's own lyrics on a row of their own, so none is cut off.
                        val pct = match[entry.uri]
                        val timing = sync[entry.uri]
                        if (pct != null || timing != null) {
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                pct?.let { JmPill(stringResource(R.string.jm_review_match, it), if (it >= 80) JmTint.Green else JmTint.Orange) }
                                timing?.let { t ->
                                    val (label, tint) = JmLyricsCompare.timingLabel(t)
                                    JmPill(label, tint)
                                }
                            }
                        }
                        preview(entry.lrc).take(2).forEach {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    Chevron()
                }
                JmDivider(76.dp)
            }
        }
    }

    if (confirmReject) {
        AlertDialog(
            onDismissRequest = { confirmReject = false },
            title = { Text(stringResource(R.string.jm_lyrics_reject_all)) },
            text = { Text(stringResource(R.string.jm_lyrics_reject_all_body, shown.size)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReject = false
                    val list = shown
                    scope.launch {
                        withContext(Dispatchers.IO) { list.forEach(JmLyricsStore::discard) }
                        Toast.makeText(context, context.getString(R.string.jm_lyrics_rejected, list.size), Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.jm_lyrics_reject), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmReject = false }) { Text(stringResource(R.string.jm_cancel)) } },
        )
    }

    confirmAll?.let { replacing ->
        AlertDialog(
            onDismissRequest = { confirmAll = null },
            title = { Text(stringResource(R.string.jm_lyrics_embed_all)) },
            text = {
                Text(stringResource(R.string.jm_lyrics_embed_all_body, shown.size) +
                    if (replacing > 0) "\n\n" + stringResource(R.string.jm_lyrics_embed_all_replaces, replacing) else "")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmAll = null
                    val list = shown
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
    comparing?.let { e ->
        key(e.uri) {
            JmLyricsCompareScreen(e, onDone = { comparing = null }, onNext = {
                // The next song of the list as it was opened that still waits.
                val waiting = JmLyricsStore.pending.value.associateBy { it.uri }
                val at = order.indexOf(e.uri)
                comparing = order.drop(at + 1).firstNotNullOfOrNull { waiting[it] }
            })
        }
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

/** Where one song is in a bulk embed. */
private enum class LrcState { READY, WORKING, SAVED, LATER, FAILED }

/**
 * Bulk embed: every `.lrc` beside a FLAC, with a preview before anything is
 * written, then a ring and a state on each row while it runs, and a summary
 * that stays on screen at the end.
 */
@Composable
internal fun JmEmbedLrcScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LrcItem>?>(null) }
    var notFlac by remember { mutableStateOf(0) }
    var replaceTimed by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val states = remember { androidx.compose.runtime.mutableStateMapOf<String, LrcState>() }
    var current by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val out = ArrayList<LrcItem>()
            var other = 0
            for (song in JmLocalLibrary.songs(context)) {
                val path = song.localPath ?: continue
                val lrc = JmLrc.sidecarFor(path) ?: continue
                if (!JmFlacTags.taggable(path)) { other++; continue }
                val text = JmLrc.readText(lrc) ?: continue
                out += LrcItem(song, path, text, jmHeld(path))
            }
            notFlac = other
            items = out.sortedBy { it.song.title.lowercase() }
        }
    }
    val chosen = remember(items, replaceTimed, running, finished) {
        if (running || finished) items.orEmpty().filter { it.path in states }
        else items.orEmpty().filter { it.held != JmHeld.TIMED || replaceTimed }
    }
    val done = states.values.count { it != LrcState.READY && it != LrcState.WORKING }
    val saved = states.values.count { it == LrcState.SAVED }
    val later = states.values.count { it == LrcState.LATER }
    val failed = states.values.count { it == LrcState.FAILED }

    JmPage(stringResource(R.string.jm_lrc_bulk), onDone, bottomBar = {
        val list = items
        if (list != null && chosen.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                Button(
                    enabled = !running,
                    onClick = {
                        if (finished) { onDone(); return@Button }
                        if (!JmTools.canWrite()) return@Button
                        states.clear()
                        chosen.forEach { states[it.path] = LrcState.READY }
                        running = true
                        scope.launch {
                            val tally = IntArray(JmTagWriter.Outcome.entries.size)
                            for (item in chosen) {
                                current = item.song.title
                                states[item.path] = LrcState.WORKING
                                val outcome = embedLrc(context, item.path, item.text)
                                tally[outcome.ordinal]++
                                states[item.path] = when (outcome) {
                                    JmTagWriter.Outcome.SAVED -> LrcState.SAVED
                                    JmTagWriter.Outcome.LATER -> LrcState.LATER
                                    else -> LrcState.FAILED
                                }
                            }
                            current = null
                            running = false
                            finished = true
                            report(context, tally)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(
                        when {
                            finished -> stringResource(R.string.done)
                            running -> stringResource(R.string.jm_lrc_running, done, chosen.size)
                            else -> stringResource(R.string.jm_lrc_embed_n, chosen.size)
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }) {
        val list = items
        if (list == null) {
            item(key = "loading") {
                Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.CircularProgressIndicator()
                    Text(stringResource(R.string.jm_lrc_looking), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
                }
            }
            return@JmPage
        }
        item(key = "hero") {
            Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                            val fraction = if (running || finished) done / chosen.size.coerceAtLeast(1).toFloat() else 0f
                            JmRing(fraction, if (failed > 0 && finished) JmTint.Orange else JmTint.Green, Modifier.fillMaxSize())
                            if (finished && failed == 0) {
                                androidx.compose.material3.Icon(SfIcons.Check, null, tint = JmTint.Green, modifier = Modifier.size(30.dp))
                            } else {
                                JmCount(if (running || finished) done else chosen.size, MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    finished -> stringResource(R.string.jm_lrc_finished)
                                    running -> stringResource(R.string.jm_lrc_running, done, chosen.size)
                                    else -> stringResource(R.string.jm_lrc_ready, chosen.size)
                                },
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            )
                            val sub = when {
                                running -> current
                                finished -> stringResource(R.string.jm_lrc_summary, saved, later, failed)
                                else -> stringResource(
                                    R.string.jm_lrc_found, list.size,
                                    list.count { it.held == JmHeld.NONE }, list.count { it.held == JmHeld.UNTIMED }, list.count { it.held == JmHeld.TIMED },
                                )
                            }
                            sub?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                    if (running) {
                        LinearProgressIndicator(
                            progress = { done / chosen.size.coerceAtLeast(1).toFloat() },
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            color = JmTint.Green,
                        )
                    }
                }
            }
        }
        if (!running && !finished) {
            item(key = "options") {
                Column(Modifier.jmAppear(1)) {
                    JmHeader(stringResource(R.string.jm_lrc_options))
                    JmCard {
                        Row(
                            Modifier.fillMaxWidth().clickable { replaceTimed = !replaceTimed }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.jm_lrc_replace_timed), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Switch(checked = replaceTimed, onCheckedChange = { replaceTimed = it })
                        }
                    }
                    if (notFlac > 0) JmFooter(stringResource(R.string.jm_lrc_not_flac, notFlac))
                }
            }
        }
        if (chosen.isNotEmpty()) {
            item(key = "songs-head") { JmHeader(stringResource(R.string.jm_lrc_songs)) }
        }
        itemsIndexed(chosen, key = { _, it -> it.path }) { index, item ->
            Column(Modifier.animateItem().jmAppear(index + 2)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JmArt(item.song.thumbnailUrl, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    when (states[item.path]) {
                        LrcState.WORKING -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        LrcState.SAVED -> JmPill(stringResource(R.string.jm_lrc_state_saved), JmTint.Green, strong = true)
                        LrcState.LATER -> JmPill(stringResource(R.string.jm_lrc_state_later), JmTint.Orange)
                        LrcState.FAILED -> JmPill(stringResource(R.string.jm_lrc_state_failed), JmTint.Red, strong = true)
                        LrcState.READY -> JmPill(stringResource(R.string.jm_lrc_state_waiting), JmTint.Gray)
                        null -> JmPill(
                            stringResource(
                                when (item.held) {
                                    JmHeld.NONE -> R.string.jm_lrc_adds
                                    JmHeld.UNTIMED -> R.string.jm_lrc_replaces_untimed
                                    JmHeld.TIMED -> R.string.jm_lrc_replaces_timed
                                },
                            ),
                            when (item.held) { JmHeld.NONE -> JmTint.Green; JmHeld.UNTIMED -> JmTint.Blue; JmHeld.TIMED -> JmTint.Orange },
                        )
                    }
                }
                JmDivider(72.dp)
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
    val set = JmFlacTags.lyricsFields(if (words) lines.toLrc() else text, if (words) text else null)
    return JmTagWriter.write(context.applicationContext, path, JmFlacTags.Edit(set = set))
}
