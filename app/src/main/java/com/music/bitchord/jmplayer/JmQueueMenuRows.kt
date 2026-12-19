package com.music.bitchord.jmplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.icons.BitChordIcons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.ui.components.ActionRow
import com.music.bitchord.ui.icons.SfIcons

/**
 * JM rows in the "where it goes next" group of every song menu: queue moves
 * and Remove from queue for queue rows, Add to a queue, and Stop after this
 * song for a song in the playing queue.
 */
@Composable
internal fun JmQueueMenuRows(menu: JmMenuActions?, accent: Color) {
    menu ?: return
    menu.moveToNext?.let {
        ActionRow(icon = SfIcons.PlayNext, label = stringResource(R.string.jm_queue_move_next), accent = accent, onClick = it)
    }
    menu.moveToEnd?.let {
        ActionRow(icon = SfIcons.PlayLast, label = stringResource(R.string.jm_queue_move_end), accent = accent, onClick = it)
    }
    menu.removeFromQueue?.let {
        ActionRow(icon = SfIcons.Trash, label = stringResource(R.string.jm_queue_remove_song), accent = accent, onClick = it)
    }
    menu.addToQueue?.let {
        ActionRow(icon = BitChordIcons.Queue, label = stringResource(R.string.jm_add_to_a_queue), accent = accent, onClick = it)
    }
    menu.removeFromPlaylist?.let {
        ActionRow(icon = SfIcons.RemoveFromPlaylist, label = stringResource(R.string.jm_remove_from_a_playlist), accent = accent, onClick = it)
    }
    menu.stopAfter?.let {
        ActionRow(icon = SfIcons.SleepTimer, label = stringResource(R.string.jm_stop_after_song), accent = accent, onClick = it)
    }
}

/** Player menu: Save queue as playlist. */
@Composable
internal fun JmSaveQueueRow(onSaveQueue: (() -> Unit)?, accent: Color) {
    onSaveQueue?.let {
        ActionRow(icon = SfIcons.AddToPlaylist, label = stringResource(R.string.jm_save_queue), accent = accent, onClick = it)
    }
}

/**
 * Player menu: A-B repeat. Each press moves it on a step: set A, set B and
 * loop, stop. Its value says where it stands; a lyric line loop shows here too,
 * and a press stops it.
 */
@Composable
internal fun JmAbRepeatRow(onPress: (() -> Unit)?, accent: Color) {
    onPress ?: return
    val loop by JmLoop.loop.collectAsStateWithLifecycle()
    val pendingA by JmLoop.pendingA.collectAsStateWithLifecycle()
    val label = when {
        loop != null -> stringResource(R.string.jm_ab_stop)
        pendingA != null -> stringResource(R.string.jm_ab_set_b)
        else -> stringResource(R.string.jm_ab_repeat)
    }
    val value = loop?.let {
        val range = "${clock(it.startMs)}–${clock(it.endMs)}"
        if (it.kind == JmLoop.Kind.LINE) stringResource(R.string.jm_ab_line, range) else range
    } ?: pendingA?.let { "A ${clock(it)}" }
    ActionRow(icon = BitChordIcons.Repeat, label = label, value = value, accent = accent, onClick = onPress)
}

internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
