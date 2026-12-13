package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylist
import com.music.bitchord.data.OfflinePlaylists

/**
 * Several phone playlists deleted at once: every playlist but Liked, ticked by
 * hand or all at once. Only the playlists go; the songs in them stay. An auto
 * or rule playlist deleted here is not made again (see [JmAutoPlaylists] and
 * [JmRulePlaylists]).
 */
object JmDeletePlaylists {
    /** The playlists this can delete: all of the phone's but Liked. */
    fun deletable(all: List<OfflinePlaylist>): List<OfflinePlaylist> = all.filterNot { it.isLiked }

    /** Deletes [ids] (playlist ids, not page ids); returns how many went. */
    fun delete(context: android.content.Context, ids: Set<String>): Int {
        val before = OfflinePlaylists.playlists.value.count { it.id in ids }
        for (id in ids) {
            if (JmRulePlaylists.isRule(id)) JmRulePlaylists.delete(context, id)
            OfflinePlaylists.delete(OfflinePlaylists.PREFIX + id)
        }
        return before - OfflinePlaylists.playlists.value.count { it.id in ids }
    }
}

@Composable
internal fun JmDeletePlaylistsDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    val all by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val list = JmDeletePlaylists.deletable(all)
    var ticked by remember { mutableStateOf(setOf<String>()) }
    var confirming by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone,
        title = {
            Text(
                if (confirming) pluralStringResource(R.plurals.jm_playlists_delete_confirm, ticked.size, ticked.size)
                else stringResource(R.string.jm_playlists_delete_title),
            )
        },
        text = {
            Column {
                if (confirming) {
                    Text(stringResource(R.string.jm_playlists_delete_body))
                } else {
                    val allTicked = list.isNotEmpty() && list.all { it.id in ticked }
                    Row(
                        Modifier.fillMaxWidth().clickable { ticked = if (allTicked) emptySet() else list.mapTo(HashSet()) { it.id } },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = allTicked, onCheckedChange = { on -> ticked = if (on) list.mapTo(HashSet()) { it.id } else emptySet() })
                        Text(stringResource(R.string.jm_playlists_select_all), style = MaterialTheme.typography.titleSmall)
                    }
                    LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 4.dp)) {
                        items(list, key = { it.id }) { p ->
                            Row(
                                Modifier.fillMaxWidth().clickable { ticked = if (p.id in ticked) ticked - p.id else ticked + p.id },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = p.id in ticked, onCheckedChange = { on -> ticked = if (on) ticked + p.id else ticked - p.id })
                                Column(Modifier.weight(1f)) {
                                    Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        pluralStringResource(R.plurals.jm_playlists_songs, p.songs.size, p.songs.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ticked.isNotEmpty(), onClick = {
                if (!confirming) {
                    confirming = true
                    return@TextButton
                }
                val gone = JmDeletePlaylists.delete(context.applicationContext, ticked)
                Toast.makeText(context, context.resources.getQuantityString(R.plurals.jm_playlists_deleted, gone, gone), Toast.LENGTH_LONG).show()
                onDone()
            }) {
                Text(
                    stringResource(if (confirming) R.string.jm_file_delete_confirm else R.string.jm_playlists_delete_next),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = { TextButton(onClick = { if (confirming) confirming = false else onDone() }) { Text(stringResource(R.string.jm_cancel)) } },
    )
}

/** The playlist menu's "Delete several playlists" row, on the phone's own playlists only. */
@Composable
fun JmDeletePlaylistsRow(browseId: String?) {
    val p = OfflinePlaylists.get(browseId) ?: return
    if (p.isLiked) return
    com.music.bitchord.ui.components.ActionRow(com.music.bitchord.ui.icons.SfIcons.Trash, stringResource(R.string.jm_playlists_delete_many)) {
        JmTools.show(JmTools.Tool.DeletePlaylists)
    }
}
