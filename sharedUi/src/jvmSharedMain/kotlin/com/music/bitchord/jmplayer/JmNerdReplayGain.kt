package com.music.bitchord.jmplayer

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The ReplayGain line in stats for nerds: the gain applied to the song playing
 * and from which tag. The app fills [describe] (its ReplayGain reader is
 * there) and bumps [version] when a song's tags have been read.
 */
object JmNerdHooks {
    val version = MutableStateFlow(0)
    @Volatile var describe: ((Song) -> String?)? = null
}

@Composable
internal fun JmNerdReplayGain(song: Song, style: TextStyle) {
    val version by JmNerdHooks.version.collectAsStateWithLifecycle()
    val text = version.let { JmNerdHooks.describe?.invoke(song) } ?: return
    Text(
        text = text,
        style = style,
        color = Color.White.copy(alpha = 0.65f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}
