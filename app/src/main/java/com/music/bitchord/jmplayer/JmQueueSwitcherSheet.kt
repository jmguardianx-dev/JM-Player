package com.music.bitchord.jmplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.media3.session.MediaController
import com.music.bitchord.playback.toSong
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.SheetHeading
import com.music.bitchord.ui.icons.SfIcons
import java.util.Locale

/**
 * The queue switcher: every saved queue, the one playing first. Tap one to
 * switch to it where it left off; the bin removes a queue that isn't playing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JmQueueSwitcherSheet(
    playingQueue: List<Song>,
    playingIndex: Int,
    onSwitch: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val queues by JmSavedQueues.queues.collectAsStateWithLifecycle()
    val active by JmSavedQueues.active.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ordered = queues.sortedByDescending { it.key == active }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column {
            SheetHeading(stringResource(R.string.jm_queues).uppercase(Locale.getDefault()))
            if (ordered.isEmpty()) {
                Text(
                    text = stringResource(R.string.jm_queues_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                )
            }
            LazyColumn(contentPadding = WindowInsets.navigationBars.asPaddingValues()) {
                items(ordered, key = { it.key }) { queue ->
                    val playing = queue.key == active
                    // The playing queue is described from the player, which is newer than the store.
                    val count = if (playing) playingQueue.size else queue.songCount
                    val current = if (playing) playingQueue.getOrNull(playingIndex)?.title else queue.currentTitle
                    QueueRow(
                        title = queue.title,
                        detail = listOfNotNull(
                            pluralStringResource(R.plurals.song_count_plural, count, count),
                            current,
                        ).joinToString(" · "),
                        playing = playing,
                        onClick = { if (playing) onDismiss() else onSwitch(queue.key) },
                        onRemove = if (playing) null else ({ JmSavedQueues.remove(queue.key) }),
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

@Composable
internal fun QueueRow(
    title: String,
    detail: String,
    playing: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (playing) SfIcons.PlayNext else SfIcons.PlayLast,
            contentDescription = null,
            tint = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (playing) FontWeight.SemiBold else null,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (playing) stringResource(R.string.jm_queue_playing, detail) else detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = SfIcons.Trash,
                    contentDescription = stringResource(R.string.jm_queue_remove),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Player menu: Queues, with how many there are. */
@Composable
internal fun JmQueuesRow(onOpenQueues: (() -> Unit)?, accent: androidx.compose.ui.graphics.Color) {
    onOpenQueues ?: return
    val queues by JmSavedQueues.queues.collectAsStateWithLifecycle()
    com.music.bitchord.ui.components.ActionRow(
        icon = SfIcons.PlayLast,
        label = stringResource(R.string.jm_queues),
        value = queues.size.takeIf { it > 0 }?.toString(),
        accent = accent,
        onClick = onOpenQueues,
    )
}

/** Shows the switcher while [JmQueue.switcherOpen]; switching runs on the controller. */
@Composable
internal fun JmQueueSwitcherHost(controller: MediaController?, playerQueue: List<Song>) {
    val open by JmQueue.switcherOpen.collectAsStateWithLifecycle()
    if (!open) return
    val scope = rememberCoroutineScope()
    JmQueueSwitcherSheet(
        playingQueue = playerQueue,
        playingIndex = controller?.currentMediaItemIndex ?: 0,
        onSwitch = { key ->
            JmQueue.switcherOpen.value = false
            val c = controller ?: return@JmQueueSwitcherSheet
            scope.launch {
                val timeline = playerQueue.takeIf { it.size == c.mediaItemCount }
                    ?: (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
                JmSavedQueues.switchTo(key, c, timeline)
            }
        },
        onDismiss = { JmQueue.switcherOpen.value = false },
    )
}
