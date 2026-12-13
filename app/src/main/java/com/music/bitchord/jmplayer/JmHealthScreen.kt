package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.launch

private val issueLabels = mapOf(
    JmHealth.Issue.NO_LYRICS to R.string.jm_health_no_lyrics,
    JmHealth.Issue.UNTIMED_LYRICS to R.string.jm_health_untimed,
    JmHealth.Issue.NO_COVER to R.string.jm_health_no_cover,
    JmHealth.Issue.SMALL_COVER to R.string.jm_health_small_cover,
    JmHealth.Issue.NO_ARTIST to R.string.jm_health_no_artist,
    JmHealth.Issue.NO_ALBUM to R.string.jm_health_no_album,
    JmHealth.Issue.NO_GENRE to R.string.jm_health_no_genre,
    JmHealth.Issue.NO_YEAR to R.string.jm_health_no_year,
    JmHealth.Issue.NO_TRACK to R.string.jm_health_no_track,
    JmHealth.Issue.NO_REPLAYGAIN to R.string.jm_health_no_rg,
    JmHealth.Issue.DUPLICATE to R.string.jm_health_dupe,
)

private val narrowLabels = mapOf(
    JmHealth.Narrow.FOLDER to R.string.jm_health_folder,
    JmHealth.Narrow.ARTIST to R.string.jm_tag_artist,
    JmHealth.Narrow.ALBUM to R.string.jm_tag_album,
    JmHealth.Narrow.GENRE to R.string.jm_tag_genre,
)

private val coverSizes = listOf(300, 500, 1000)

/**
 * Library health check: the library against the checks the listener switches
 * on, narrowed by folder, artist, album or genre; from the results, the tag
 * editor, fetched lyrics or covers, for one song or many.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JmHealthScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by JmLibraryScan.items.collectAsStateWithLifecycle()
    val scanning by JmLibraryScan.progress.collectAsStateWithLifecycle()
    val changes by JmFiles.changes.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(setOf<JmHealth.Issue>()) }
    var matchAll by remember { mutableStateOf(false) }
    var coverMin by remember { mutableStateOf(500) }
    var narrow by remember { mutableStateOf(JmHealth.Narrow.FOLDER) }
    var narrowText by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var working by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var covers by remember { mutableStateOf<List<Pair<JmLibraryScan.Item, JmFlacTags.Picture>>?>(null) }
    var startChanges by remember { mutableStateOf(changes) }

    LaunchedEffect(Unit) { if (JmLibraryScan.items.value == null) JmLibraryScan.scan(context.applicationContext) }

    val list = items.orEmpty()
    val dupes = remember(list) {
        JmDupes.groups(list, { it.title }, { it.artist }, { it.durationS }, { it.name }).flatMap { g -> g.members.map { it.path } }.toSet()
    }
    val issues = remember(list, coverMin, dupes) { list.associate { it.path to JmHealth.issues(it, coverMin, it.path in dupes) } }
    val results = remember(issues, chosen, matchAll, narrow, narrowText) {
        list.filter { JmHealth.matches(it, issues[it.path].orEmpty(), chosen, matchAll, narrow, narrowText) }
            .sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.title.lowercase() }))
    }
    // After an edit from here, the songs shown are read again.
    LaunchedEffect(changes) {
        if (changes != startChanges) {
            startChanges = changes
            JmLibraryScan.reread(results.map { it.path }.toSet())
        }
    }
    val picked = results.filter { it.path in selected }

    covers?.let { found ->
        JmCoverReview(found, onDone = { covers = null })
        return
    }

    JmToolScreen(stringResource(R.string.jm_health), onDone, actions = {
        TextButton(enabled = scanning == null && working == null, onClick = { scope.launch { JmLibraryScan.scan(context.applicationContext) } }) {
            Text(stringResource(R.string.jm_health_rescan))
        }
    }) {
        scanning?.let { (done, total) ->
            LinearProgressIndicator(progress = { if (total == 0) 0f else done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.jm_health_reading, done, total), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall)
        }
        working?.let { (done, total) -> LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth()) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        JmHealth.Issue.entries.forEach { issue ->
                            val label = if (issue == JmHealth.Issue.SMALL_COVER) stringResource(R.string.jm_health_small_cover_n, coverMin)
                            else stringResource(issueLabels.getValue(issue))
                            FilterChip(
                                selected = issue in chosen,
                                onClick = { chosen = if (issue in chosen) chosen - issue else chosen + issue },
                                label = { Text(label) },
                            )
                        }
                    }
                    if (JmHealth.Issue.SMALL_COVER in chosen) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            coverSizes.forEach { px ->
                                FilterChip(selected = coverMin == px, onClick = { coverMin = px }, label = { Text(stringResource(R.string.jm_health_px, px)) })
                            }
                        }
                    }
                    if (chosen.size > 1) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = !matchAll, onClick = { matchAll = false }, label = { Text(stringResource(R.string.jm_health_any)) })
                            FilterChip(selected = matchAll, onClick = { matchAll = true }, label = { Text(stringResource(R.string.jm_health_all)) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        JmHealth.Narrow.entries.forEach { n ->
                            FilterChip(selected = narrow == n, onClick = { narrow = n }, label = { Text(stringResource(narrowLabels.getValue(n))) })
                        }
                    }
                    OutlinedTextField(
                        value = narrowText,
                        onValueChange = { narrowText = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.jm_health_narrow, stringResource(narrowLabels.getValue(narrow)))) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.jm_health_count, results.size, list.size),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            selected = if (picked.size == results.size && results.isNotEmpty()) emptySet() else results.map { it.path }.toSet()
                        }) {
                            Text(stringResource(if (picked.size == results.size && results.isNotEmpty()) R.string.jm_health_select_none else R.string.jm_health_select_all))
                        }
                    }
                }
            }
            items(results, key = { it.path }) { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { JmTools.show(JmTools.Tool.Tags(listOf(item.song))) }.padding(end = 16.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = item.path in selected,
                        onCheckedChange = { on -> selected = if (on) selected + item.path else selected - item.path },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(item.artist.ifBlank { "?" }, item.folder).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            issues[item.path].orEmpty().sortedBy { it.ordinal }.joinToString(", ") { issue ->
                                if (issue == JmHealth.Issue.SMALL_COVER) context.getString(R.string.jm_health_small_cover_n, coverMin)
                                else context.getString(issueLabels.getValue(issue))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider()
            }
        }
        if (picked.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { JmTools.show(JmTools.Tool.Tags(picked.map { it.song })) }) {
                    Text(stringResource(R.string.jm_health_edit_n, picked.size))
                }
                TextButton(enabled = working == null, onClick = {
                    val sources = if (AppSettings.syncedLyrics.value) AppSettings.lyricsSources.value else emptySet()
                    if (sources.isEmpty()) {
                        Toast.makeText(context, R.string.jm_health_lyrics_off, Toast.LENGTH_LONG).show()
                        return@TextButton
                    }
                    val batch = picked
                    scope.launch {
                        var found = 0
                        batch.forEachIndexed { i, item ->
                            working = i to batch.size
                            val result = runCatching {
                                LyricsRepository.lyrics(
                                    item.song.videoId, item.title, item.artist, (item.durationS ?: 0) * 1000L, item.album.ifBlank { null },
                                    sources, AppSettings.lyricsSourceOrder.value, prioritizeSyllableSync = true,
                                )
                            }.getOrNull()
                            if (result != null && result.lines.isNotEmpty()) {
                                found++
                                JmLyricsStore.fetched(item.song.localUri, item.title, item.artist, result)
                            }
                        }
                        working = null
                        Toast.makeText(context, context.getString(R.string.jm_health_lyrics_found, found, batch.size), Toast.LENGTH_LONG).show()
                        if (found > 0) JmTools.show(JmTools.Tool.Review)
                    }
                }) { Text(stringResource(R.string.jm_health_fetch_lyrics)) }
                TextButton(enabled = working == null, onClick = {
                    val batch = picked.filter { it.info != null }
                    scope.launch {
                        val found = ArrayList<Pair<JmLibraryScan.Item, JmFlacTags.Picture>>()
                        batch.forEachIndexed { i, item ->
                            working = i to batch.size
                            JmCoverFetch.find(item.tag("ALBUMARTIST") ?: item.artist, item.album, item.title)?.let { found += item to it }
                        }
                        working = null
                        if (found.isEmpty()) Toast.makeText(context, R.string.jm_tag_cover_none_found, Toast.LENGTH_SHORT).show()
                        else covers = found
                    }
                }) { Text(stringResource(R.string.jm_health_fetch_covers)) }
            }
        }
    }
}

/** Covers found online for the chosen songs: tick the right ones, then save them into the files. */
@Composable
private fun JmCoverReview(found: List<Pair<JmLibraryScan.Item, JmFlacTags.Picture>>, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keep by remember { mutableStateOf(found.map { it.first.path }.toSet()) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val thumbs = remember(found) {
        found.associate { (item, pic) ->
            item.path to runCatching {
                android.graphics.BitmapFactory.decodeByteArray(pic.data, 0, pic.data.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })
            }.getOrNull()
        }
    }
    JmToolScreen(stringResource(R.string.jm_health_covers_title), onDone) {
        progress?.let { (d, t) -> LinearProgressIndicator(progress = { d / t.toFloat() }, modifier = Modifier.fillMaxWidth()) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(found, key = { it.first.path }) { (item, pic) ->
                Row(
                    Modifier.fillMaxWidth().clickable { keep = if (item.path in keep) keep - item.path else keep + item.path }.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = item.path in keep, onCheckedChange = { on -> keep = if (on) keep + item.path else keep - item.path })
                    Surface(Modifier.size(64.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        thumbs[item.path]?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop) }
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${item.artist} · ${item.album}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${pic.width} × ${pic.height}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Button(
            enabled = keep.isNotEmpty() && progress == null,
            onClick = {
                if (!JmTools.canWrite()) return@Button
                val batch = found.filter { it.first.path in keep }
                scope.launch {
                    val tally = IntArray(JmTagWriter.Outcome.entries.size)
                    batch.forEachIndexed { i, (item, pic) ->
                        progress = i to batch.size
                        tally[JmTagWriter.write(context.applicationContext, item.path, JmFlacTags.Edit(cover = pic)).ordinal]++
                    }
                    progress = null
                    report(context, tally)
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text(stringResource(R.string.jm_health_save_covers, keep.size)) }
    }
}
