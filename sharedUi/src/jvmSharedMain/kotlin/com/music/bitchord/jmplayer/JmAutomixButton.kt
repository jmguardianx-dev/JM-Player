package com.music.bitchord.jmplayer

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.player.CircleGlyph
import com.music.bitchord.ui.player.PlayerSettings

/**
 * Automix on or off from the Now Playing screen (2.0), beside the star and the
 * three dots. The app sets [toggle] (Automix's setting lives there).
 */
object JmAutomixHooks {
    @Volatile var toggle: ((Boolean) -> Unit)? = null
}

@Composable
internal fun JmAutomixGlyph() {
    val set = JmAutomixHooks.toggle ?: return
    val on by PlayerSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    CircleGlyph(
        icon = Icons.Rounded.AutoAwesome,
        contentDescription = if (on) "Automix on" else "Automix off",
        onClick = { set(!on) },
        active = on,
        haptic = if (on) Haptic.ToggleOff else Haptic.ToggleOn,
    )
    Spacer(Modifier.width(8.dp))
}
