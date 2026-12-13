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
    var confirmRestore by remember { mutableStateOf(false) }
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
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        restoreStatus = context.getString(R.string.jm_backup_working)
        scope.launch {
            restoreStatus = JmBackup.restoreFrom(context, source).fold(
                onSuccess = { context.getString(R.string.jm_restore_done, it.playlists, it.songsFound, it.songsMissing) },
                onFailure = ::failed,
            )
        }
    }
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
            icon = SfIcons.FileUpload,
            title = stringResource(R.string.jm_backup),
            subtitle = backupStatus ?: stringResource(R.string.jm_backup_subtitle),
            onClick = { saver.launch(JmBackup.suggestedName()) },
        )
        SettingsRow(
            icon = SfIcons.FileDownload,
            title = stringResource(R.string.jm_restore),
            subtitle = restoreStatus ?: stringResource(R.string.jm_restore_subtitle),
            onClick = { confirmRestore = true },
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

    if (confirmRestore) AlertDialog(
        onDismissRequest = { confirmRestore = false },
        title = { Text(stringResource(R.string.jm_restore)) },
        text = { Text(stringResource(R.string.jm_restore_confirm)) },
        confirmButton = {
            TextButton(onClick = { confirmRestore = false; opener.launch(arrayOf("application/zip", "application/octet-stream")) }) {
                Text(stringResource(R.string.jm_restore_choose))
            }
        },
        dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(android.R.string.cancel)) } },
    )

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
