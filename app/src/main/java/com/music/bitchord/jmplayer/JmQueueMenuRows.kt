package com.music.bitchord.jmplayer

import androidx.compose.runtime.Composable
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
