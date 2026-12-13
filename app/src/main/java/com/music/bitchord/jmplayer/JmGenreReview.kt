package com.music.bitchord.jmplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.Chevron
import com.music.bitchord.ui.screens.GROUP_INSET
import kotlinx.coroutines.launch

/** The words for each field [JmGenreFetch] can look up. */
internal class JmFindTexts(
    val title: Int, val save: Int, val found: Int, val hint: Int, val missedFoot: Int,
    val change: Int, val none: Int, val findShort: Int, val find: Int, val findSub: Int,
)

internal fun JmGenreFetch.Field.texts(): JmFindTexts = when (this) {
    JmGenreFetch.Field.GENRE -> JmFindTexts(
        R.string.jm_genre_title, R.plurals.jm_genre_save, R.string.jm_genre_found, R.string.jm_genre_hint, R.string.jm_genre_missed_foot,
        R.string.jm_genre_change, R.string.jm_genre_none, R.string.jm_genre_find_short, R.string.jm_genre_find, R.string.jm_genre_find_sub,
    )
    JmGenreFetch.Field.YEAR -> JmFindTexts(
        R.string.jm_year_title, R.plurals.jm_year_save, R.string.jm_year_found, R.string.jm_year_hint, R.string.jm_year_missed_foot,
        R.string.jm_tag_year, R.string.jm_year_none, R.string.jm_year_find_short, R.string.jm_year_find, R.string.jm_year_find_sub,
    )
    JmGenreFetch.Field.TRACK -> JmFindTexts(
        R.string.jm_track_title, R.plurals.jm_track_save, R.string.jm_track_found, R.string.jm_track_hint, R.string.jm_track_missed_foot,
        R.string.jm_tag_track, R.string.jm_track_none, R.string.jm_track_find_short, R.string.jm_track_find, R.string.jm_track_find_sub,
    )
}

/**
 * Genres, years or track numbers found online for songs that had none: each
 * song with the value found, ticked to save. Tap a value to change it (for one
 * song, or for a genre or year its whole album). Songs with no match are
 * listed below and open the tag editor.
 */
@Composable
internal fun JmGenreReview(
    field: JmGenreFetch.Field,
    asked: List<JmLibraryScan.Item>,
    found: Map<String, JmGenreFetch.Found>,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hits = remember(asked, found) { asked.filter { it.path in found } }
    val misses = remember(asked, found) { asked.filter { it.path !in found } }
    val texts = field.texts()
    var genre by remember { mutableStateOf(found.mapValues { it.value.value }) }
    var keep by remember { mutableStateOf(hits.map { it.path }.toSet()) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var editing by remember { mutableStateOf<JmLibraryScan.Item?>(null) }

    JmPage(
        title = stringResource(texts.title),
        onClose = onDone,
        bottomBar = {
            if (hits.isNotEmpty()) Column {
                progress?.let { (d, t) -> LinearProgressIndicator(progress = { d / t.toFloat() }, modifier = Modifier.fillMaxWidth()) }
                Button(
                    enabled = keep.isNotEmpty() && progress == null,
                    onClick = {
                        if (!JmTools.canWrite()) return@Button
                        val batch = hits.filter { it.path in keep }
                        scope.launch {
                            val tally = IntArray(JmTagWriter.Outcome.entries.size)
                            batch.forEachIndexed { i, item ->
                                progress = i to batch.size
                                val g = genre[item.path]?.trim().orEmpty()
                                if (g.isNotEmpty()) {
                                    tally[JmTagWriter.write(context.applicationContext, item.path, JmFlacTags.Edit(set = mapOf(field.key to g))).ordinal]++
                                }
                            }
                            progress = null
                            JmLibraryScan.reread(batch.map { it.path }.toSet())
                            report(context, tally)
                            onDone()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(50.dp),
                ) {
                    Text(
                        if (progress != null) stringResource(R.string.jm_genre_saving, progress!!.first + 1, progress!!.second)
                        else pluralStringResource(texts.save, keep.size, keep.size),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        item(key = "hero") {
            Column(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    JmRowShell(
                        SfIcons.Label, JmTint.Purple,
                        stringResource(texts.found, hits.size, asked.size),
                        stringResource(texts.hint),
                    )
                }
            }
        }
        if (hits.isNotEmpty()) {
            item(key = "found-head") {
                Row(Modifier.fillMaxWidth().padding(end = GROUP_INSET), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { JmHeader(stringResource(R.string.jm_genre_sec_found)) }
                    TextButton(onClick = { keep = if (keep.size == hits.size) emptySet() else hits.map { it.path }.toSet() }) {
                        Text(stringResource(if (keep.size == hits.size) R.string.jm_health_select_none else R.string.jm_health_select_all))
                    }
                }
            }
        }
        itemsIndexed(hits, key = { _, it -> it.path }) { index, item ->
            val on = item.path in keep
            val f = found.getValue(item.path)
            Column(Modifier.jmAppear(index + 2)) {
                Row(
                    Modifier.fillMaxWidth().clickable { keep = if (on) keep - item.path else keep + item.path }
                        .padding(horizontal = GROUP_INSET, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JmCheck(on)
                    Spacer(Modifier.width(12.dp))
                    JmArt(item.song.thumbnailUrl)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(item.artist.ifBlank { "?" }, item.album.ifBlank { item.folder }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (field != JmGenreFetch.Field.GENRE) f.matched?.let { m ->
                            Text(
                                stringResource(R.string.jm_find_from, m), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.clip(RoundedCornerShape(5.dp)).clickable { editing = item }) {
                                JmPill(genre[item.path].orEmpty() + "  ✎", JmTint.Purple, strong = true)
                            }
                            JmPill(
                                stringResource(
                                    when (f.how) {
                                        JmGenreFetch.How.ISRC -> R.string.jm_genre_by_isrc
                                        JmGenreFetch.How.SEARCH -> R.string.jm_genre_by_search
                                        JmGenreFetch.How.ALBUM -> R.string.jm_genre_by_album
                                    },
                                ),
                            )
                        }
                    }
                }
                JmDivider(GROUP_INSET + 96.dp)
            }
        }
        if (misses.isNotEmpty()) {
            item(key = "miss-head") { JmHeader(stringResource(R.string.jm_genre_sec_missed, misses.size)) }
            itemsIndexed(misses, key = { _, it -> "miss" + it.path }) { _, item ->
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { JmTools.show(JmTools.Tool.Tags(listOf(item.song))) }
                            .padding(horizontal = GROUP_INSET, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        JmArt(item.song.thumbnailUrl)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                listOf(item.artist.ifBlank { "?" }, item.album.ifBlank { item.folder }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Chevron()
                    }
                    JmDivider(GROUP_INSET + 60.dp)
                }
            }
            item(key = "miss-foot") { JmFooter(stringResource(texts.missedFoot)) }
        }
    }

    editing?.let { item ->
        val mates = if (!field.shared) listOf(item) else hits.filter { it.album.isNotBlank() && it.album == item.album && it.artist == item.artist }
        JmGenreDialog(
            field = field,
            current = genre[item.path].orEmpty(),
            options = found[item.path]?.options.orEmpty(),
            albumSongs = mates.size,
            onDone = { editing = null },
            onUse = { g, wholeAlbum ->
                val targets = if (wholeAlbum) mates.map { it.path } else listOf(item.path)
                genre = genre + targets.associateWith { g }
                keep = keep + targets
                editing = null
            },
        )
    }
}

/** Change one found genre: type it, or pick from what Apple listed and the genres already in the library. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JmGenreDialog(
    field: JmGenreFetch.Field,
    current: String,
    options: List<String>,
    albumSongs: Int,
    onDone: () -> Unit,
    onUse: (String, Boolean) -> Unit,
) {
    var text by remember { mutableStateOf(current) }
    var wholeAlbum by remember { mutableStateOf(albumSongs > 1) }
    val library = if (field != JmGenreFetch.Field.GENRE) emptyList() else remember {
        JmLibraryScan.items.value.orEmpty().asSequence().map { it.genre.trim() }.filter { it.isNotEmpty() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(12).map { it.key }.toList()
    }
    val chips = (options + library).distinctBy { it.lowercase() }.filterNot { it.equals(text.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(field.texts().change)) },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = if (field == JmGenreFetch.Field.GENRE) KeyboardOptions.Default else KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (chips.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        chips.forEach { c ->
                            Row(Modifier.clip(RoundedCornerShape(5.dp)).clickable { text = c }) {
                                JmPill(c, if (c in options) JmTint.Purple else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (albumSongs > 1) {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.jm_genre_whole_album, albumSongs), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(wholeAlbum, { wholeAlbum = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onUse(text.trim(), wholeAlbum && albumSongs > 1) }) {
                Text(stringResource(R.string.jm_genre_use))
            }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(android.R.string.cancel)) } },
    )
}
