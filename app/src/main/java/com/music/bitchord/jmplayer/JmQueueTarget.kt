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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.toMediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** "Add to a queue": the songs go to the end of the playing queue or of a saved one. */
object JmQueueTarget {
    /** The songs waiting for a queue to be picked (one from a song menu, many from a selection). */
    val songs = MutableStateFlow<List<Song>>(emptyList())

    fun pick(song: Song) { pickAll(listOf(song)) }
    fun pickAll(songs: List<Song>) { this.songs.value = songs }

    /** Appends [song] to the end of the playing queue. */
    fun addToPlaying(controller: MediaController, song: Song) {
        val entry = song.copy(queueEntryId = UUID.randomUUID().toString(), queueTier = QueueTier.CONTEXT)
        controller.addMediaItem(controller.mediaItemCount, entry.toMediaItem())
    }
}

@Composable
internal fun JmQueueTargetHost(controller: MediaController?, playerQueue: List<Song>) {
    val picked by JmQueueTarget.songs.collectAsStateWithLifecycle()
    if (picked.isEmpty()) return
    val targets = picked
    val queues by JmSavedQueues.queues.collectAsStateWithLifecycle()
    val active by JmSavedQueues.active.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dismiss = { JmQueueTarget.songs.value = emptyList() }
    fun done() {
        dismiss()
        Toast.makeText(context, context.getString(R.string.jm_added_to_queue), Toast.LENGTH_SHORT).show()
    }
    val playingTitle = queues.firstOrNull { it.key == active }?.title
        ?: playerQueue.firstOrNull()?.playbackSource ?: stringResource(R.string.jm_queue_untitled)
    val others = queues.filter { it.key != active }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.jm_add_to_a_queue)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                if (controller != null && playerQueue.isNotEmpty()) item("playing") {
                    TargetRow(playingTitle, stringResource(R.string.jm_queue_playing, pluralStringResource(R.plurals.song_count_plural, playerQueue.size, playerQueue.size))) {
                        targets.forEach { JmQueueTarget.addToPlaying(controller, it) }
                        done()
                    }
                }
                items(others, key = { it.key }) { queue ->
                    TargetRow(queue.title, pluralStringResource(R.plurals.song_count_plural, queue.songCount, queue.songCount)) {
                        scope.launch { targets.forEach { JmSavedQueues.append(queue.key, it) }; done() }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.jm_cancel)) } },
    )
}

@Composable
private fun TargetRow(title: String, detail: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
