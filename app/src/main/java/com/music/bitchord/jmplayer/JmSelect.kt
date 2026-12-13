package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.toMediaItem
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Multi-select on the Library and folder pages. BitChord's own selection
 * (hold a song, tap more, Select all) was only switched on for its Downloads
 * folder; JM Player turns it on for every folder page and adds these actions
 * to its bar: Edit tags, Delete, and Play next, Add to a queue and Add to
 * playlist under ⋯.
 */
@Composable
internal fun JmSelectActions(enabled: Boolean, chosen: () -> List<Song>) {
    var menu by remember { mutableStateOf(false) }
    IconButton(enabled = enabled, onClick = { JmTools.show(JmTools.Tool.Tags(chosen())) }) {
        Icon(SfIcons.LocalOffer, contentDescription = stringResource(R.string.jm_tags_edit), modifier = Modifier.size(20.dp))
    }
    IconButton(enabled = enabled, onClick = { JmTools.show(JmTools.Tool.DeleteMany(chosen())) }) {
        Icon(SfIcons.Trash, contentDescription = stringResource(R.string.jm_file_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
    }
    Box {
        IconButton(enabled = enabled, onClick = { menu = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.jm_select_more), modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.jm_select_play_next)) }, onClick = {
                menu = false
                JmTools.playNext(chosen())
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.jm_add_to_a_queue)) }, onClick = {
                menu = false
                JmQueueTarget.pickAll(chosen())
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.jm_select_add_playlist)) }, onClick = {
                menu = false
                JmTools.show(JmTools.Tool.AddToPlaylist(chosen()))
            })
        }
    }
}

/** Puts [songs] right after the song playing, in their order. */
internal fun MediaController.jmPlayNext(songs: List<Song>) {
    if (songs.isEmpty()) return
    val at = if (mediaItemCount == 0) 0 else (currentMediaItemIndex + 1).coerceIn(0, mediaItemCount)
    addMediaItems(at, songs.map { it.copy(queueEntryId = UUID.randomUUID().toString(), queueTier = QueueTier.CONTEXT).toMediaItem() })
    if (mediaItemCount == songs.size) prepare()
}

/** Deletes the selected files, after a confirmation that says how many. */
@Composable
internal fun JmDeleteManyDialog(songs: List<Song>, controller: MediaController?, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    AlertDialog(
        onDismissRequest = { if (progress == null) onDone() },
        title = { Text(stringResource(R.string.jm_select_delete_title, songs.size)) },
        text = {
            Column {
                Text(stringResource(R.string.jm_select_delete_body))
                LazyColumn(Modifier.heightIn(max = 240.dp).padding(top = 8.dp)) {
                    items(songs, key = { it.localPath ?: it.videoId }) { song ->
                        Text(song.localPath?.substringAfterLast('/') ?: song.title, style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                progress?.let { (d, t) -> LinearProgressIndicator(progress = { d / t.toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = progress == null, onClick = {
                if (!JmTools.canWrite()) return@TextButton
                scope.launch {
                    var gone = 0
                    songs.forEachIndexed { i, song ->
                        progress = i to songs.size
                        if (JmFiles.delete(context.applicationContext, controller, song)) gone++
                    }
                    progress = null
                    Toast.makeText(context, context.getString(R.string.jm_select_deleted, gone, songs.size), Toast.LENGTH_LONG).show()
                    onDone()
                }
            }) { Text(stringResource(R.string.jm_file_delete_confirm), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(enabled = progress == null, onClick = onDone) { Text(stringResource(R.string.jm_cancel)) } },
    )
}

/** Adds the selected songs to the playlists ticked, or to a new one. */
@Composable
internal fun JmAddToPlaylistDialog(songs: List<Song>, onDone: () -> Unit) {
    val context = LocalContext.current
    val playlists by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val editable = playlists.filterNot { JmAutoPlaylists.isAuto(it.id) }
    var ticked by remember { mutableStateOf(setOf<String>()) }
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.jm_select_add_playlist_title, songs.size)) },
        text = {
            Column {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.jm_select_new_playlist)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp).padding(top = 8.dp)) {
                    items(editable, key = { it.id }) { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { ticked = if (p.id in ticked) ticked - p.id else ticked + p.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = p.id in ticked, onCheckedChange = { on -> ticked = if (on) ticked + p.id else ticked - p.id })
                            Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ticked.isNotEmpty() || newName.isNotBlank(), onClick = {
                if (newName.isNotBlank()) OfflinePlaylists.create(newName.trim(), songs)
                if (ticked.isNotEmpty()) OfflinePlaylists.add(ticked, songs)
                Toast.makeText(context, R.string.jm_select_added, Toast.LENGTH_SHORT).show()
                onDone()
            }) { Text(stringResource(R.string.jm_select_add)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.jm_cancel)) } },
    )
}
