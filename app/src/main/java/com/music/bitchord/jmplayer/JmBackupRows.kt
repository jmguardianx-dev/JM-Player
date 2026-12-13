package com.music.bitchord.jmplayer

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.SettingsRow
import kotlinx.coroutines.launch

/**
 * Settings, under BitChord's Export and Import rows: a full JM Player backup
 * (.zip), restoring one, and the weekly automatic backup ([JmBackup]).
 */
@Composable
internal fun JmBackupRows() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var restoreStatus by remember { mutableStateOf<String?>(null) }
    var weeklyMenu by remember { mutableStateOf(false) }
    val autoFolder by JmBackup.autoFolder.collectAsStateWithLifecycle()
    val lastAuto by JmBackup.lastAuto.collectAsStateWithLifecycle()
    fun failed(e: Throwable) = context.getString(R.string.jm_backup_failed, e.message ?: context.getString(R.string.unknown_error))

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        backupStatus = context.getString(R.string.jm_backup_working)
        scope.launch {
            backupStatus = JmBackup.exportTo(context, target).fold(
                onSuccess = { context.getString(R.string.jm_backup_done) },
                onFailure = ::failed,
            )
        }
    }
    var opened by remember { mutableStateOf<JmBackup.Opened?>(null) }
    var openedJson by remember { mutableStateOf(false) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    fun opener(json: Boolean) = { source: android.net.Uri? ->
        if (source != null) {
            val show: (String?) -> Unit = { if (json) importStatus = it else restoreStatus = it }
            show(context.getString(R.string.jm_backup_working))
            scope.launch {
                JmBackup.open(context, source).fold(
                    onSuccess = { o ->
                        show(null)
                        if (o.counts.isEmpty()) show(context.getString(R.string.jm_import_empty)) else { openedJson = json; opened = o }
                    },
                    onFailure = { show(failed(it)) },
                )
            }
        }
    }
    val zipOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), opener(json = false))
    val jsonOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), opener(json = true))
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        JmBackup.setAutoFolder(context, tree.toString())
        scope.launch { JmBackup.runAuto(context) }
    }

    Column {
        SettingsRow(
            icon = SfIcons.FileDownload,
            title = stringResource(R.string.jm_import_json),
            subtitle = importStatus ?: stringResource(R.string.jm_import_json_subtitle),
            onClick = { jsonOpener.launch(arrayOf("application/json", "text/plain", "*/*")) },
        )
        SettingsRow(
            icon = SfIcons.FileUpload,
            title = stringResource(R.string.jm_backup),
            subtitle = backupStatus ?: stringResource(R.string.jm_backup_subtitle),
            onClick = { saver.launch(JmBackup.suggestedName()) },
        )
        SettingsRow(
            icon = SfIcons.FileDownload,
            title = stringResource(R.string.jm_restore),
            subtitle = restoreStatus ?: stringResource(R.string.jm_restore_subtitle),
            onClick = { zipOpener.launch(arrayOf("application/zip", "application/octet-stream")) },
        )
        SettingsRow(
            icon = SfIcons.Folder,
            title = stringResource(R.string.jm_backup_weekly),
            subtitle = when {
                autoFolder == null -> stringResource(R.string.jm_backup_weekly_off)
                lastAuto == 0L -> stringResource(R.string.jm_backup_weekly_on, folderName(autoFolder!!))
                else -> stringResource(
                    R.string.jm_backup_weekly_last, folderName(autoFolder!!),
                    DateUtils.getRelativeTimeSpanString(lastAuto).toString(),
                )
            },
            onClick = { if (autoFolder == null) folderPicker.launch(null) else weeklyMenu = true },
        )
    }

    opened?.let { o ->
        JmImportDialog(o, onCancel = { opened = null }) { parts ->
            opened = null
            val show: (String?) -> Unit = { if (openedJson) importStatus = it else restoreStatus = it }
            show(context.getString(R.string.jm_backup_working))
            scope.launch {
                show(runCatching { JmBackup.restore(context, o, parts) }.fold(
                    onSuccess = { r ->
                        if (JmBackup.Part.PLAYLISTS in parts) context.getString(R.string.jm_restore_done, r.playlists, r.songsFound, r.songsMissing)
                        else context.getString(R.string.jm_import_done, r.parts)
                    },
                    onFailure = ::failed,
                ))
            }
        }
    }

    if (weeklyMenu) AlertDialog(
        onDismissRequest = { weeklyMenu = false },
        title = { Text(stringResource(R.string.jm_backup_weekly)) },
        text = { Text(stringResource(R.string.jm_backup_weekly_explain)) },
        confirmButton = {
            TextButton(onClick = {
                weeklyMenu = false
                backupStatus = context.getString(R.string.jm_backup_working)
                scope.launch {
                    backupStatus = context.getString(if (JmBackup.runAuto(context)) R.string.jm_backup_done else R.string.jm_backup_weekly_failed)
                }
            }) { Text(stringResource(R.string.jm_backup_now)) }
        },
        dismissButton = {
            Column {
                TextButton(onClick = { weeklyMenu = false; folderPicker.launch(null) }) { Text(stringResource(R.string.jm_backup_change_folder)) }
                TextButton(onClick = { weeklyMenu = false; JmBackup.setAutoFolder(context, null) }) { Text(stringResource(R.string.jm_backup_turn_off)) }
            }
        },
    )
}

private fun folderName(tree: String): String = runCatching {
    DocumentsContract.getTreeDocumentId(Uri.parse(tree)).substringAfterLast(':').substringAfterLast('/').ifBlank { "Internal storage" }
}.getOrDefault(tree)

private val partLabels = mapOf(
    JmBackup.Part.LISTENING to (R.string.jm_part_listening to R.string.jm_part_listening_desc),
    JmBackup.Part.PLAYLISTS to (R.string.jm_part_playlists to R.string.jm_part_playlists_desc),
    JmBackup.Part.QUEUES to (R.string.jm_part_queues to R.string.jm_part_queues_desc),
    JmBackup.Part.PLAY_COUNTS to (R.string.jm_part_counts to R.string.jm_part_counts_desc),
    JmBackup.Part.PINS to (R.string.jm_part_pins to R.string.jm_part_pins_desc),
    JmBackup.Part.SETTINGS to (R.string.jm_part_settings to R.string.jm_part_settings_desc),
    JmBackup.Part.LYRICS to (R.string.jm_part_lyrics to R.string.jm_part_lyrics_desc),
)

/** What the chosen backup holds, each part with a tick box; only ticked parts are brought back. */
@Composable
internal fun JmImportDialog(opened: JmBackup.Opened, onCancel: () -> Unit, onImport: (Set<JmBackup.Part>) -> Unit) {
    var ticked by remember(opened) { mutableStateOf(opened.counts.keys.toSet()) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.jm_import_choose)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.jm_import_explain), style = MaterialTheme.typography.bodyMedium)
                for ((part, count) in opened.counts) {
                    val (label, desc) = partLabels.getValue(part)
                    Row(
                        Modifier.fillMaxWidth().clickable { ticked = if (part in ticked) ticked - part else ticked + part }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = part in ticked, onCheckedChange = { on -> ticked = if (on) ticked + part else ticked - part })
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(label) + " ($count)", style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ticked.isNotEmpty(), onClick = { onImport(ticked) }) { Text(stringResource(R.string.jm_import_go)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
    )
}
