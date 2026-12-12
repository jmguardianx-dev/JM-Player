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

/** Queue song menu: Move to play next and Move to end of queue, in BitChord's menu rows. */
@Composable
internal fun JmQueueMenuRows(onMoveToNext: (() -> Unit)?, onMoveToEnd: (() -> Unit)?, accent: Color) {
    onMoveToNext?.let {
        ActionRow(icon = SfIcons.PlayNext, label = stringResource(R.string.jm_queue_move_next), accent = accent, onClick = it)
    }
    onMoveToEnd?.let {
        ActionRow(icon = SfIcons.PlayLast, label = stringResource(R.string.jm_queue_move_end), accent = accent, onClick = it)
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
