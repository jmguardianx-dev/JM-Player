package com.music.bitchord.jmplayer

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.launch

/**
 * Duplicate finder: how many songs are saved more than once and how much
 * space the extra copies take, then each song as a card with every copy side
 * by side (format, bit depth, rate, size, folder, and the sound quality
 * verdict where it was checked). The best copy is marked; a copy is deleted
 * only after a confirmation naming the file, or all but the best at once.
 */
@Composable
internal fun JmDuplicatesScreen(controller: MediaController?, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { JmQuality.init(context.applicationContext) }
    val items by JmLibraryScan.items.collectAsStateWithLifecycle()
    val scanning by JmLibraryScan.progress.collectAsStateWithLifecycle()
    val quality by JmQuality.results.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<List<JmLibraryScan.Item>?>(null) }
    var keeping by remember { mutableStateOf<JmLibraryScan.Item?>(null) }
    var gone by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) { if (JmLibraryScan.items.value == null) JmLibraryScan.scan(context.applicationContext) }
    val groups = remember(items) {
        JmDupes.groups(items.orEmpty(), { it.title }, { it.artist }, { it.durationS }, { it.name })
            .sortedBy { it.members.first().title.lowercase() }
    }
    val bests = remember(groups, quality) { groups.associate { g -> g.members.first().path to JmDupes.best(g.members) } }
    val spare = remember(groups, bests) {
        groups.sumOf { g -> val best = bests[g.members.first().path]; g.members.filter { it != best }.sumOf { it.size } }
    }

    JmPage(
        title = stringResource(R.string.jm_dupes_title),
        onClose = onDone,
        actions = {
            IconButton(enabled = scanning == null, onClick = { scope.launch { JmLibraryScan.scan(context.applicationContext) } }) {
                Icon(SfIcons.Cached, stringResource(R.string.jm_health_rescan), tint = MaterialTheme.colorScheme.primary)
            }
        },
    ) {
        item(key = "hero") {
            Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            JmIconTile(SfIcons.ContentCopy, if (groups.isEmpty() && items != null) JmTint.Green else JmTint.Yellow, size = 44.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                if (items != null && groups.isEmpty()) {
                                    Text(stringResource(R.string.jm_dupes_none_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                    Text(stringResource(R.string.jm_dupes_none_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    JmCount(groups.size, MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                    Text(stringResource(R.string.jm_dupes_groups), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (spare > 0) {
                            Spacer(Modifier.height(12.dp))
                            JmPill(stringResource(R.string.jm_dupes_free, Formatter.formatShortFileSize(context, spare)), JmTint.Green, strong = true)
                        }
                        scanning?.let { (done, total) ->
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(progress = { if (total == 0) 0f else done / total.toFloat() }, modifier = Modifier.fillMaxWidth().clip(CircleShape))
                            Text(stringResource(R.string.jm_health_reading, done, total), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        if (groups.isNotEmpty()) item(key = "how") { JmFooter(stringResource(R.string.jm_dupes_how)) }

        itemsIndexed(groups, key = { _, g -> g.members.joinToString("|") { it.path } }) { index, group ->
            val best = bests[group.members.first().path]
            val left = group.members.filter { it.path !in gone }
            AnimatedVisibility(left.size > 1, exit = fadeOut() + shrinkVertically(), modifier = Modifier.animateItem()) {
                Column(Modifier.jmAppear(index + 1).padding(top = 20.dp).animateContentSize()) {
                    JmCard {
                        val first = group.members.first()
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            JmArt(first.song.thumbnailUrl, size = 56.dp, corner = 8.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(first.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(first.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (group.sameFileName) Box(Modifier.padding(top = 4.dp)) { JmPill(stringResource(R.string.jm_dupes_same_name), JmTint.Gray) }
                            }
                        }
                        group.members.forEach { copy ->
                            AnimatedVisibility(copy.path !in gone, exit = fadeOut() + shrinkVertically()) {
                                Column {
                                    JmDivider(14.dp)
                                    CopyRow(copy, copy == best, onDelete = { if (JmTools.canWrite()) deleting = listOf(copy) })
                                }
                            }
                        }
                        val others = left.filter { it != best }
                        if (best != null && best.path !in gone && others.isNotEmpty()) {
                            JmDivider(14.dp)
                            TextButton(
                                onClick = { if (JmTools.canWrite()) { keeping = best; deleting = others } },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            ) {
                                Text(stringResource(R.string.jm_dupes_keep_best, others.size), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { copies ->
        val keep = keeping
        val where = { c: JmLibraryScan.Item -> c.folderPath.removePrefix("/storage/emulated/0/") }
        AlertDialog(
            onDismissRequest = { deleting = null; keeping = null },
            title = { Text(stringResource(R.string.jm_file_delete_title)) },
            text = {
                Text(
                    if (keep != null && copies.size > 0) {
                        stringResource(R.string.jm_dupes_keep_best_body, keep.name, copies.joinToString("\n") { "• ${it.name} (${where(it)})" })
                    } else {
                        stringResource(R.string.jm_dupes_delete_body, copies.first().name, where(copies.first()))
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null; keeping = null
                    scope.launch {
                        var ok = 0
                        for (copy in copies) {
                            if (JmFiles.delete(context.applicationContext, controller, copy.song)) {
                                ok++
                                gone = gone + copy.path
                            }
                        }
                        // Let the rows animate out before the list drops them.
                        kotlinx.coroutines.delay(450)
                        JmLibraryScan.items.value = JmLibraryScan.items.value?.filterNot { it.path in gone }
                        val msg = if (copies.size == 1) context.getString(if (ok == 1) R.string.jm_file_deleted else R.string.jm_file_failed)
                        else context.getString(R.string.jm_dupes_deleted_n, ok, copies.size)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.jm_file_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null; keeping = null }) { Text(stringResource(R.string.jm_cancel)) } },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
/** One copy: quality pills, size and folder; the best copy gets a star. */
@Composable
private fun CopyRow(copy: JmLibraryScan.Item, best: Boolean, onDelete: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        JmIconTile(if (best) SfIcons.StarFill else SfIcons.MusicNote, if (best) JmTint.Orange else JmTint.Gray, size = 28.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(copy.name, style = MaterialTheme.typography.bodyMedium, fontWeight = if (best) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                JmPill(copy.format, if (copy.lossless) JmTint.Blue else JmTint.Gray, strong = copy.lossless)
                copy.info?.bits?.takeIf { it > 0 }?.let { JmPill("$it-bit", JmTint.Blue) }
                copy.info?.rate?.takeIf { it > 0 }?.let { JmPill("%.1f kHz".format(it / 1000f).replace(".0 ", " "), JmTint.Blue) }
                JmPill(Formatter.formatShortFileSize(context, copy.size))
            }
            val q = JmQuality.resultFor(copy)
            val flags = JmHealth.qualityIssues(q)
            if (best || flags.isNotEmpty() || JmDupes.looksLikeCopy(copy.name)) {
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (best) JmPill(stringResource(R.string.jm_dupes_best), JmTint.Orange, strong = true)
                    flags.take(2).forEach { f -> jmIssueLooks[f]?.let { JmPill(stringResource(it.label), it.tint) } }
                    if (!best && JmDupes.looksLikeCopy(copy.name)) JmPill(stringResource(R.string.jm_dupes_copy_name))
                }
            }
            Text(copy.folderPath.removePrefix("/storage/emulated/0/") + " · " + (copy.song.durationText ?: ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        IconButton(onClick = onDelete) {
            Icon(SfIcons.Trash, stringResource(R.string.jm_file_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
        }
    }
}
