package com.music.bitchord.jmplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.GROUP_INSET
import kotlinx.coroutines.launch

/**
 * What a ReplayGain run measured (finished or stopped): each song with its
 * track gain and, when its whole album was measured, the album gain, ticked to
 * save. Nothing is written until Save; closing keeps the measurements, so the
 * next run offers them again without measuring.
 */
@Composable
internal fun JmReplayGainReview(found: List<JmLoudness.Proposal>, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keep by remember(found) { mutableStateOf(found.map { it.item.path }.toSet()) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val albumLater = remember(found) { found.count { it.albumGain == null && it.trackGain != null } }

    JmPage(
        title = stringResource(R.string.jm_rg_review_title),
        onClose = { if (progress == null) onDone() },
        bottomBar = {
            Column {
                progress?.let { (d, t) -> LinearProgressIndicator(progress = { d / t.toFloat() }, modifier = Modifier.fillMaxWidth()) }
                Button(
                    enabled = keep.isNotEmpty() && progress == null,
                    onClick = {
                        if (!JmTools.canWrite()) return@Button
                        val chosen = found.filter { it.item.path in keep }
                        scope.launch {
                            val tally = JmLoudness.write(context, chosen) { d, t -> progress = d to t }
                            progress = null
                            report(context, tally)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(50.dp),
                ) {
                    Text(
                        progress?.let { (d, t) -> stringResource(R.string.jm_genre_saving, d + 1, t) }
                            ?: pluralStringResource(R.plurals.jm_rg_save, keep.size, keep.size),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        item(key = "hero") {
            Column(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    JmRowShell(
                        SfIcons.VolumeUp, JmTint.Green,
                        pluralStringResource(R.plurals.jm_rg_review_found, found.size, found.size),
                        if (albumLater > 0) pluralStringResource(R.plurals.jm_rg_review_album_later, albumLater, albumLater)
                        else stringResource(R.string.jm_rg_review_hint),
                    )
                }
            }
        }
        item(key = "head") {
            Row(Modifier.fillMaxWidth().padding(end = GROUP_INSET), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { JmHeader(stringResource(R.string.jm_rg_review_songs)) }
                TextButton(onClick = { keep = if (keep.size == found.size) emptySet() else found.map { it.item.path }.toSet() }) {
                    Text(stringResource(if (keep.size == found.size) R.string.jm_health_select_none else R.string.jm_health_select_all))
                }
            }
        }
        itemsIndexed(found, key = { _, p -> p.item.path }) { index, p ->
            val item = p.item
            val on = item.path in keep
            Column(Modifier.jmAppear(index + 2)) {
                Row(
                    Modifier.fillMaxWidth().clickable { keep = if (on) keep - item.path else keep + item.path }
                        .padding(horizontal = GROUP_INSET, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JmCheck(on)
                    Spacer(Modifier.width(12.dp))
                    JmArt(item.song.thumbnailUrl)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(item.artist.ifBlank { "?" }, item.album.ifBlank { item.folder }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            p.trackGain?.let { JmPill(stringResource(R.string.jm_rg_pill_track, it), JmTint.Green, strong = true) }
                            if (p.albumGain != null) JmPill(stringResource(R.string.jm_rg_pill_album, p.albumGain), JmTint.Blue)
                            else JmPill(stringResource(R.string.jm_rg_pill_album_later))
                        }
                    }
                }
                JmDivider(GROUP_INSET + 104.dp)
            }
        }
        item(key = "foot") {
            Column(Modifier.padding(bottom = 24.dp)) { JmFooter(stringResource(R.string.jm_rg_review_foot)) }
        }
    }
}
