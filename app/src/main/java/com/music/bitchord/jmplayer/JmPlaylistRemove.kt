package com.music.bitchord.jmplayer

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * "Remove from a playlist" in every song menu (2.0): lists the phone's
 * playlists that hold the song; a tap takes it out of that one. Auto and rule
 * playlists are left out, as they are rebuilt from the library.
 */
object JmPlaylistRemove {
    val song = MutableStateFlow<Song?>(null)

    fun pick(s: Song) { song.value = s }

    /** The hand-made playlists (Liked included) that hold [s]. */
    fun holding(s: Song): List<OfflinePlaylist> {
        val key = s.localUri ?: return emptyList()
        return OfflinePlaylists.playlists.value.filter { p ->
            editable(p.id) && p.songs.any { it.localUri == key }
        }
    }

    internal fun editable(id: String) =
        !JmAutoPlaylists.isAuto(id) && !id.startsWith(JmAutoPlaylists.GENRE_PREFIX) && !JmRulePlaylists.isRule(id)
}

@Composable
internal fun JmPlaylistRemoveHost() {
    val picked by JmPlaylistRemove.song.collectAsStateWithLifecycle()
    val s = picked ?: return
    // Follows the store, so a playlist the song just left drops off the list.
    val all by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val holding = remember(all, s) { JmPlaylistRemove.holding(s) }
    val context = LocalContext.current
    val dismiss = { JmPlaylistRemove.song.value = null }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.jm_remove_from_a_playlist)) },
        text = {
            if (holding.isEmpty()) {
                Text(stringResource(R.string.jm_remove_from_none), style = MaterialTheme.typography.bodyMedium)
            } else LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(holding, key = { it.id }) { p ->
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            OfflinePlaylists.remove(p.browseId, s)
                            Toast.makeText(context, context.getString(R.string.jm_removed_from_playlist, p.title), Toast.LENGTH_SHORT).show()
                            if (holding.size == 1) dismiss()
                        }.padding(vertical = 10.dp),
                    ) {
                        Text(p.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            pluralStringResource(R.plurals.song_count_plural, p.songs.size, p.songs.size),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.jm_done)) } },
    )
}
