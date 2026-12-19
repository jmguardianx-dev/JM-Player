package com.music.bitchord.jmplayer

import android.content.Context
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.components.ActionRow
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date

/** What a song menu offers for the song's file. */
class JmFileMenu(val song: Song, val close: () -> Unit)

/** File rows in every song menu: Share, the lyrics and tag tools, Rename, Move, Copy, Delete, Details. */
@Composable
internal fun JmFileRows(menu: JmFileMenu?, accent: Color) {
    menu ?: return
    val context = LocalContext.current
    fun ask(action: JmFiles.Ask) { menu.close(); JmFiles.request(action) }
    if (menu.song.localUri != null) {
        ActionRow(icon = SfIcons.Share, label = stringResource(R.string.jm_file_share), accent = accent) {
            menu.close(); JmFiles.share(context, menu.song)
        }
    }
    JmToolRows(menu, accent)
    ActionRow(icon = SfIcons.Pencil, label = stringResource(R.string.jm_file_rename), accent = accent) { ask(JmFiles.Ask.Rename(menu.song)) }
    ActionRow(icon = SfIcons.Folder, label = stringResource(R.string.jm_file_move), accent = accent) { ask(JmFiles.Ask.Move(menu.song, copy = false)) }
    ActionRow(icon = SfIcons.ContentCopy, label = stringResource(R.string.jm_file_copy), accent = accent) { ask(JmFiles.Ask.Move(menu.song, copy = true)) }
    ActionRow(icon = SfIcons.Trash, label = stringResource(R.string.jm_file_delete), accent = accent) { ask(JmFiles.Ask.Delete(menu.song)) }
    ActionRow(icon = SfIcons.Info, label = stringResource(R.string.jm_file_details), accent = accent) { ask(JmFiles.Ask.Details(menu.song)) }
}

/** Every JM sheet and dialog the main screen hosts, in one call from BitChordApp. */
@Composable
internal fun JmHosts(controller: MediaController?, playerQueue: List<Song>, viewModel: MainViewModel) {
    JmQueueSwitcherHost(controller, playerQueue)
    JmFilesHost(controller, viewModel)
    JmQueueTargetHost(controller, playerQueue)
    JmPlaylistRemoveHost()
    JmToolsHost(controller, viewModel)
}

@Composable
private fun JmFilesHost(controller: MediaController?, viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ask by JmFiles.ask.collectAsStateWithLifecycle()
    val askAccess by JmFiles.askAccess.collectAsStateWithLifecycle()
    val changes by JmFiles.changes.collectAsStateWithLifecycle()

    // Asked once on first launch, as SCOPE says; afterwards only when a file action needs it.
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("jm_files", Context.MODE_PRIVATE)
        if (JmFiles.supported() && !JmFiles.canWrite() && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply()
            JmFiles.askAccess.value = true
        }
    }
    // Open folder pages and the Library list re-read after a file changed.
    LaunchedEffect(changes) {
        if (changes == 0) return@LaunchedEffect
        viewModel.detailStack.value.map { it.browseId }.distinct()
            .filter { it.startsWith("local:") }
            .forEach(viewModel::reloadLocalDetail)
        viewModel.loadLibrarySongs()
    }

    if (askAccess) {
        val supported = JmFiles.supported()
        AlertDialog(
            onDismissRequest = { JmFiles.askAccess.value = false },
            title = { Text(stringResource(R.string.jm_access_title)) },
            text = { Text(stringResource(if (supported) R.string.jm_access_body else R.string.jm_access_old_android)) },
            confirmButton = {
                TextButton(onClick = {
                    JmFiles.askAccess.value = false
                    if (supported) runCatching { context.startActivity(JmFiles.accessIntent(context)) }
                }) { Text(stringResource(if (supported) R.string.jm_access_open else R.string.jm_ok)) }
            },
            dismissButton = if (supported) ({
                TextButton(onClick = { JmFiles.askAccess.value = false }) { Text(stringResource(R.string.jm_access_later)) }
            }) else null,
        )
    }

    val current = ask ?: return
    val dismiss = { JmFiles.ask.value = null }
    fun toast(res: Int) = Toast.makeText(context, context.getString(res), Toast.LENGTH_SHORT).show()
    fun report(result: JmFiles.Result, done: Int) = toast(
        when (result) {
            JmFiles.Result.DONE -> done
            JmFiles.Result.BUSY -> R.string.jm_file_busy
            JmFiles.Result.BAD_NAME -> R.string.jm_file_bad_name
            JmFiles.Result.FAILED -> R.string.jm_file_failed
        },
    )
    when (current) {
        is JmFiles.Ask.Delete -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.jm_file_delete_title)) },
            text = { Text(stringResource(R.string.jm_file_delete_body, fileName(current.song))) },
            confirmButton = {
                TextButton(onClick = {
                    dismiss()
                    scope.launch {
                        val ok = JmFiles.delete(context.applicationContext, controller, current.song)
                        toast(if (ok) R.string.jm_file_deleted else R.string.jm_file_failed)
                    }
                }) { Text(stringResource(R.string.jm_file_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.jm_cancel)) } },
        )
        is JmFiles.Ask.Rename -> {
            var name by remember(current) { mutableStateOf(fileName(current.song).substringBeforeLast('.')) }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(stringResource(R.string.jm_file_rename)) },
                text = {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.jm_file_name)) },
                        isError = JmSafeFile.cleanBase(name) == null,
                    )
                },
                confirmButton = {
                    TextButton(enabled = JmSafeFile.cleanBase(name) != null, onClick = {
                        dismiss()
                        scope.launch { report(JmFiles.rename(context.applicationContext, controller, current.song, name), R.string.jm_file_renamed) }
                    }) { Text(stringResource(R.string.jm_ok)) }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.jm_cancel)) } },
            )
        }
        is JmFiles.Ask.Move -> {
            val here = current.song.localPath?.let { File(it).parentFile?.path }
            var folders by remember(current) { mutableStateOf<List<File>?>(null) }
            LaunchedEffect(current) {
                folders = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { JmFiles.targets() }.filter { it.path != here }
            }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(stringResource(R.string.jm_file_pick_folder)) },
                text = {
                    val list = folders
                    when {
                        list == null -> Unit
                        list.isEmpty() -> Text(stringResource(R.string.jm_file_no_folders))
                        else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                            items(list, key = { it.path }) { dir ->
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            dismiss()
                                            scope.launch {
                                                val result = JmFiles.move(context.applicationContext, controller, current.song, dir, current.copy)
                                                report(result, if (current.copy) R.string.jm_file_copied else R.string.jm_file_moved)
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                ) {
                                    Text(dir.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        dir.path.removePrefix("/storage/emulated/0/"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.jm_cancel)) } },
            )
        }
        is JmFiles.Ask.Details -> {
            val file = current.song.localPath?.let(::File)
            val rows = listOfNotNull(
                file?.parent?.let { stringResource(R.string.jm_file_path) to it },
                file?.takeIf { it.exists() }?.let { stringResource(R.string.jm_file_size) to Formatter.formatFileSize(context, it.length()) },
                file?.extension?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.jm_file_format) to it.uppercase() },
                current.song.durationText?.let { stringResource(R.string.jm_file_length) to it },
                file?.takeIf { it.exists() }?.let {
                    stringResource(R.string.jm_file_modified) to DateFormat.getDateTimeInstance().format(Date(it.lastModified()))
                },
            )
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(fileName(current.song), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        rows.forEach { (label, value) ->
                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.jm_ok)) } },
            )
        }
    }
}

private fun fileName(song: Song): String = song.localPath?.substringAfterLast('/') ?: song.title
