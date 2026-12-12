package com.music.bitchord.jmplayer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.ROW_DIVIDER_INSET
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.theme.ArtworkPalette

/**
 * "On this phone", at the foot of a YouTube artist page: every song by the
 * artist that is on the phone (joint credits too), with Play and Shuffle to
 * queue them all. Nothing shows when there are none.
 */
@Composable
internal fun JmArtistOnPhone(
    artist: String,
    palette: ArtworkPalette,
    currentSong: Song?,
    isPlaying: Boolean,
    onPlay: (List<Song>, Int) -> Unit,
    onLongPress: (Song) -> Unit,
) {
    val context = LocalContext.current
    val songs by produceState(emptyList<Song>(), artist) {
        value = JmLocalLinks.byArtist(artist, JmLocalLibrary.songs(context)).sortedBy { it.title.lowercase() }
    }
    if (songs.isEmpty()) return
    val isCurrentRow = playingRowMatcher(songs, currentSong)
    Column(Modifier.fillMaxWidth().padding(top = 28.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = PAGE_GUTTER, end = PAGE_GUTTER - 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.jm_on_this_phone),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.onBackground,
                )
                Text(
                    pluralStringResource(R.plurals.jm_song_count, songs.size, songs.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackgroundVariant,
                )
            }
            IconButton(onClick = { onPlay(songs.shuffled(), 0) }) {
                Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle), tint = palette.onBackground)
            }
            IconButton(onClick = { onPlay(songs, 0) }) {
                Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play), tint = palette.accent)
            }
        }
        songs.forEachIndexed { index, song ->
            SongRow(
                song = song,
                onClick = { onPlay(songs, index) },
                onLongPress = { onLongPress(song) },
                rowBackground = Color.Transparent,
                subtitleColor = palette.onBackgroundVariant,
                isCurrent = isCurrentRow(song),
                isPlaying = isCurrentRow(song) && isPlaying,
                activeTint = palette.accent,
                searchPlayingStyle = true,
            )
            if (index < songs.lastIndex) {
                HorizontalDivider(Modifier.padding(start = ROW_DIVIDER_INSET), thickness = 0.5.dp, color = palette.divider)
            }
        }
    }
}
