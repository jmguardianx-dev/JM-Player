package com.music.bitchord.jmplayer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.components.ActionRow
import com.music.bitchord.ui.components.IosMenuRow
import com.music.bitchord.ui.components.SleepTimerHeader
import com.music.bitchord.ui.components.StepButton
import com.music.bitchord.ui.components.iosMenuColors
import com.music.bitchord.ui.icons.SfIcons

/** Sleep timer menu: "After a number of songs", ticked while a count runs. */
@Composable
internal fun JmSleepSongsOption(accent: Color, onClick: () -> Unit) {
    val left by JmSleep.songsLeft.collectAsStateWithLifecycle()
    IosMenuRow(
        label = if (left > 1) {
            stringResource(R.string.jm_sleep_after_songs) + " · " + pluralStringResource(R.plurals.jm_songs_left, left, left)
        } else {
            stringResource(R.string.jm_sleep_after_songs)
        },
        icon = if (left > 1) SfIcons.Check else null,
        onClick = onClick,
        iconTint = accent,
    )
}

/** The sleep timer row's value while a song count runs, e.g. "3 songs left". */
@Composable
internal fun jmSleepSongsStatus(): String? {
    val left by JmSleep.songsLeft.collectAsStateWithLifecycle()
    return if (left > 1) pluralStringResource(R.plurals.jm_songs_left, left, left) else null
}

/** Pick how many songs to stop after, laid out like BitChord's custom timer page. */
@Composable
internal fun JmSleepSongsPage(divider: Color, accent: Color, onBack: () -> Unit, onStarted: () -> Unit) {
    var count by remember { mutableIntStateOf(JmSleep.songsLeft.value.takeIf { it > 1 } ?: 3) }
    Column(Modifier.fillMaxWidth()) {
        SleepTimerHeader(
            title = stringResource(R.string.jm_sleep_after_songs),
            subtitle = stringResource(R.string.jm_sleep_songs_subtitle),
            onBack = onBack,
        )
        HorizontalDivider(thickness = 0.5.dp, color = divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton(label = "−", contentDescription = stringResource(R.string.less), enabled = count > 1) { count-- }
            Text(
                text = pluralStringResource(R.plurals.jm_song_count, count, count),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = iosMenuColors().label,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            StepButton(label = "+", contentDescription = stringResource(R.string.more), enabled = count < JmSleep.MAX_SONGS) { count++ }
        }
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(thickness = 0.5.dp, color = divider)
        ActionRow(SfIcons.SleepTimer, stringResource(R.string.start_sleep_timer), accent = accent) {
            JmSleep.startSongs(count)
            onStarted()
        }
    }
}
