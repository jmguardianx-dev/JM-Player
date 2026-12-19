package com.music.bitchord.jmplayer

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.ArtworkPalette
import kotlinx.coroutines.launch

/**
 * The Playlists tab's Import and Export rows, under New playlist and drawn the
 * same way, and the report an import shows before it saves anything.
 */
@Composable
internal fun JmPlaylistRows(palette: ArtworkPalette, gutter: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<JmPlaylistIo.Import?>(null) }
    var busy by remember { mutableStateOf(false) }
    var rules by remember { mutableStateOf(false) }
    var relinking by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Set<String>?>(null) }
    var forAi by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            runCatching { JmPlaylistIo.read(context, uri) }
                .onSuccess { pending = it }
                .onFailure { toast(context.getString(R.string.jm_playlist_import_failed)) }
            busy = false
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        scope.launch {
            val n = runCatching { JmPlaylistIo.exportAll(context, tree, chosen) }.getOrDefault(-1)
            toast(
                if (n < 0) context.getString(R.string.jm_playlist_export_failed)
                else context.resources.getQuantityString(R.plurals.jm_playlist_exported, n, n),
            )
        }
    }

    Column {
        ActionRow(palette, gutter, SfIcons.Download, stringResource(if (busy) R.string.jm_playlist_import_reading else R.string.jm_playlist_import)) {
            if (!busy) importer.launch(arrayOf("*/*"))
        }
        ActionRow(palette, gutter, SfIcons.Reorder, stringResource(R.string.jm_playlist_arrange)) { arranging = true }
        ActionRow(palette, gutter, SfIcons.Upload, stringResource(R.string.jm_playlist_export_all)) { choosing = true }
        ActionRow(palette, gutter, SfIcons.AutoAwesome, stringResource(R.string.jm_rules)) { rules = true }
        ActionRow(palette, gutter, SfIcons.Share, stringResource(if (forAi) R.string.jm_ai_export_working else R.string.jm_ai_export)) {
            if (forAi) return@ActionRow
            forAi = true
            scope.launch {
                val done = JmLibraryExport.write(context)
                forAi = false
                if (done == null) toast(context.getString(R.string.jm_ai_export_failed))
                else runCatching { JmLibraryExport.share(context, done.first, context.getString(R.string.jm_ai_export)) }
                    .onFailure { toast(context.getString(R.string.jm_ai_export_failed)) }
            }
        }
        ActionRow(palette, gutter, SfIcons.Shuffle, stringResource(if (relinking) R.string.jm_relink_working else R.string.jm_relink)) {
            if (relinking) return@ActionRow
            relinking = true
            scope.launch {
                val done = runCatching { JmRelink.run(context) }.getOrNull()
                relinking = false
                toast(
                    if (done == null) context.getString(R.string.jm_relink_failed)
                    else context.getString(R.string.jm_relink_done, done.relinked, done.stillMissing),
                )
            }
        }
    }

    if (rules) JmRuleListDialog(onDone = { rules = false })
    if (arranging) JmPlaylistOrderPage(onDone = { arranging = false })
    if (choosing) ExportChooser(
        onCancel = { choosing = false },
        onChosen = { ids -> choosing = false; chosen = ids; exporter.launch(null) },
    )

    pending?.let { import -> ImportReport(import, onDone = { pending = null }) }
}

@Composable
private fun ActionRow(palette: ArtworkPalette, gutter: androidx.compose.ui.unit.Dp, icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(palette.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = palette.onBackground, modifier = Modifier.weight(1f))
    }
}

/**
 * What an import found: the songs matched, the ones it's unsure of (each with
 * a box to take it), and the ones it couldn't find. Nothing is saved until
 * Save.
 */
@Composable
private fun ImportReport(import: JmPlaylistIo.Import, onDone: () -> Unit) {
    val context = LocalContext.current
    val report = import.report
    var title by remember(import) { mutableStateOf(import.title) }
    var confirmed by remember(import) { mutableStateOf(emptySet<Int>()) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.jm_playlist_import)) },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true,
                    label = { Text(stringResource(R.string.jm_playlist_name)) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.size(12.dp))
                Text(
                    stringResource(R.string.jm_playlist_report, report.matched.size, report.unsure.size, report.missing.size),
                    style = MaterialTheme.typography.bodyMedium,
                )
                LazyColumn(Modifier.heightIn(max = 320.dp).padding(top = 8.dp)) {
                    itemsIndexed(report.results) { i, r ->
                        when (r) {
                            is JmM3u.Result.Matched -> Unit
                            is JmM3u.Result.Unsure -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = i in confirmed, onCheckedChange = { on -> confirmed = if (on) confirmed + i else confirmed - i })
                                Column(Modifier.weight(1f)) {
                                    Text(line(r.entry), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.jm_playlist_unsure_as, "${r.song.artist} - ${r.song.title}"),
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            is JmM3u.Result.Missing -> Text(
                                stringResource(R.string.jm_playlist_missing_row, line(r.entry)),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val count = report.matched.size + confirmed.size
            TextButton(enabled = count > 0, onClick = {
                JmPlaylistIo.save(import, title, confirmed)
                Toast.makeText(context, context.resources.getQuantityString(R.plurals.jm_playlist_imported, count, count), Toast.LENGTH_SHORT).show()
                onDone()
            }) { Text(pluralStringResource(R.plurals.jm_playlist_save, count, count)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(android.R.string.cancel)) } },
    )
}

private fun line(entry: JmM3u.Entry): String =
    listOfNotNull(entry.artist, entry.title).joinToString(" - ").ifBlank { entry.path.substringAfterLast('/') }

/** Which playlists to export, all ticked to start with. */
@Composable
private fun ExportChooser(onCancel: () -> Unit, onChosen: (Set<String>) -> Unit) {
    val playlists = remember { com.music.bitchord.data.OfflinePlaylists.playlists.value.filter { p -> p.songs.any { it.localPath != null } } }
    var ticked by remember { mutableStateOf(playlists.mapTo(HashSet()) { it.id }.toSet()) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.jm_playlist_export_all)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                    ticked = if (ticked.size == playlists.size) emptySet() else playlists.mapTo(HashSet()) { it.id }
                }) {
                    Checkbox(checked = ticked.size == playlists.size, onCheckedChange = null)
                    Text(stringResource(R.string.jm_playlist_export_every), style = MaterialTheme.typography.bodyLarge)
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(playlists) { _, p ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                            ticked = if (p.id in ticked) ticked - p.id else ticked + p.id
                        }) {
                            Checkbox(checked = p.id in ticked, onCheckedChange = null)
                            Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ticked.isNotEmpty(), onClick = { onChosen(ticked) }) { Text(stringResource(R.string.jm_playlist_export_choose_folder)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
    )
}
