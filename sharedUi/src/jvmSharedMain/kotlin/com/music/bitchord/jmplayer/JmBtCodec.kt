package com.music.bitchord.jmplayer

import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The Bluetooth codec line in the audio output picker, under the device that
 * is playing: "Playing · AAC · 44.1 kHz · 16-bit".
 *
 * The app side (app/.../jmplayer/JmBtCodecWatch.kt) fills [caption] from
 * BitChord's own Bluetooth tracker. Android lets only system apps switch the
 * codec, so tapping the line goes to the phone's Developer options, where the
 * Bluetooth audio codec setting lives.
 */
object JmBtCodec {
    /** The codec text for the playing Bluetooth output, or null when there is none. */
    val caption = MutableStateFlow<String?>(null)

    /** Opens the phone's codec setting; set by the app. */
    var openCodecSettings: (() -> Unit)? = null
}

/** The "Playing" line of the active output row, with the codec when it is Bluetooth. */
@Composable
internal fun JmBtCodecLine(bluetooth: Boolean, playing: String) {
    val codec by JmBtCodec.caption.collectAsState()
    val text = if (bluetooth && codec != null) "$playing · $codec" else playing
    val open = JmBtCodec.openCodecSettings.takeIf { bluetooth && codec != null }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.55f),
        modifier = if (open != null) Modifier.clickable { open() } else Modifier,
    )
}
