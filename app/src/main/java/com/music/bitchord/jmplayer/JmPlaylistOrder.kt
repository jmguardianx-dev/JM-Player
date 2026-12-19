package com.music.bitchord.jmplayer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.ui.icons.SfIcons

/**
 * Arrange playlists (2.0): the Playlists tab's order, moved up or down one
 * place at a time. Liked stays first. Saved as each move is made.
 */
@Composable
internal fun JmPlaylistOrderPage(onDone: () -> Unit) {
    val all by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val list = all.filterNot { it.isLiked }
    JmPage(stringResource(R.string.jm_playlist_arrange), onDone) {
        item(key = "head") { JmHeader(stringResource(R.string.jm_playlist_arrange_head)) }
        itemsIndexed(list, key = { _, p -> p.id }) { i, p ->
            Column(Modifier.animateItem()) {
                JmCard {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                pluralStringResource(R.plurals.song_count_plural, p.songs.size, p.songs.size),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(enabled = i > 0, onClick = { OfflinePlaylists.jmMove(p.id, -1) }) {
                            Icon(SfIcons.ChevronRight, stringResource(R.string.jm_playlist_move_up), Modifier.size(16.dp).rotate(-90f),
                                tint = if (i > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                        }
                        IconButton(enabled = i < list.lastIndex, onClick = { OfflinePlaylists.jmMove(p.id, 1) }) {
                            Icon(SfIcons.ChevronRight, stringResource(R.string.jm_playlist_move_down), Modifier.size(16.dp).rotate(90f),
                                tint = if (i < list.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        item(key = "foot") { Box(Modifier.padding(bottom = 24.dp)) { JmFooter(stringResource(R.string.jm_playlist_arrange_foot)) } }
    }
}
