package com.music.bitchord.jmplayer

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.music.bitchord.R
import kotlinx.coroutines.launch

/**
 * Duplicate finder: the same song saved more than once, each group side by
 * side with format, bit depth, size and folder. A copy is deleted only after
 * a confirmation naming the file.
 */
@Composable
internal fun JmDuplicatesScreen(controller: MediaController?, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by JmLibraryScan.items.collectAsStateWithLifecycle()
    val scanning by JmLibraryScan.progress.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<JmLibraryScan.Item?>(null) }

    LaunchedEffect(Unit) { if (JmLibraryScan.items.value == null) JmLibraryScan.scan(context.applicationContext) }
    val groups = remember(items) {
        JmDupes.groups(items.orEmpty(), { it.title }, { it.artist }, { it.durationS }, { it.name })
            .sortedBy { it.members.first().title.lowercase() }
    }

    JmToolScreen(stringResource(R.string.jm_dupes), onDone, actions = {
        TextButton(enabled = scanning == null, onClick = { scope.launch { JmLibraryScan.scan(context.applicationContext) } }) {
            Text(stringResource(R.string.jm_health_rescan))
        }
    }) {
        scanning?.let { (done, total) ->
            LinearProgressIndicator(progress = { if (total == 0) 0f else done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.jm_health_reading, done, total), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall)
        }
        if (items != null && groups.isEmpty()) {
            Text(stringResource(R.string.jm_dupes_none), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (groups.isNotEmpty()) item {
                Text(stringResource(R.string.jm_dupes_count, groups.size), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            }
            items(groups, key = { g -> g.members.joinToString("|") { it.path } }) { group ->
                val best = JmDupes.best(group.members)
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        val first = group.members.first()
                        Text(first.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            first.artist + if (group.sameFileName) " · " + stringResource(R.string.jm_dupes_same_name) else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        group.members.forEach { copy ->
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        copy.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (copy == best) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val quality = listOfNotNull(
                                        copy.format,
                                        copy.info?.bits?.takeIf { it > 0 }?.let { "$it-bit" },
                                        copy.info?.rate?.takeIf { it > 0 }?.let { "%.1f kHz".format(it / 1000f).replace(".0 ", " ") },
                                        Formatter.formatShortFileSize(context, copy.size),
                                        copy.song.durationText,
                                    ).joinToString(" · ")
                                    Text(quality, style = MaterialTheme.typography.bodySmall)
                                    Text(copy.folderPath.removePrefix("/storage/emulated/0/"), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (copy == best) {
                                        Text(stringResource(R.string.jm_dupes_best), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    } else if (JmDupes.looksLikeCopy(copy.name)) {
                                        Text(stringResource(R.string.jm_dupes_copy_name), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                TextButton(onClick = { if (JmTools.canWrite()) deleting = copy }) {
                                    Text(stringResource(R.string.jm_file_delete), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { copy ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.jm_file_delete_title)) },
            text = { Text(stringResource(R.string.jm_dupes_delete_body, copy.name, copy.folderPath.removePrefix("/storage/emulated/0/"))) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch {
                        val ok = JmFiles.delete(context.applicationContext, controller, copy.song)
                        if (ok) JmLibraryScan.items.value = JmLibraryScan.items.value?.filterNot { it.path == copy.path }
                        Toast.makeText(context, if (ok) R.string.jm_file_deleted else R.string.jm_file_failed, Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.jm_file_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.jm_cancel)) } },
        )
    }
}
