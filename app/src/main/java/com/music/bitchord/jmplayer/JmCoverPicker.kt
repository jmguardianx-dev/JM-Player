package com.music.bitchord.jmplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Find online for the tag editor: searches Apple Music and YouTube Music first
 * (and falls back to Deezer and MusicBrainz / Cover Art Archive only if neither
 * returns anything), shown as a grid. Tapping one fetches it at full size and
 * shows it with its real size; only Use this cover hands it to the editor,
 * which still writes nothing until Save.
 */
@Composable
internal fun JmCoverPicker(query: String, artist: String, onPick: (JmFlacTags.Picture) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf(query) }
    var results by remember { mutableStateOf<List<JmCoverFetch.Candidate>?>(null) }
    var preview by remember { mutableStateOf<JmCoverFetch.Candidate?>(null) }
    // Searches as the text settles.
    LaunchedEffect(text) {
        if (text.isBlank()) { results = emptyList(); return@LaunchedEffect }
        if (text != query) delay(600)
        results = null
        results = JmCoverFetch.candidates(text, artist)
    }

    JmPage(stringResource(R.string.jm_cover_pick_title), onDone) {
        item(key = "search") { JmSearchField(text, { text = it }, stringResource(R.string.jm_cover_search)) }
        val list = results
        when {
            list == null -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            list.isEmpty() -> item(key = "none") {
                Text(stringResource(R.string.jm_tag_cover_none_found), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
            }
            else -> {
                item(key = "count") {
                    Text(stringResource(R.string.jm_cover_count, list.size), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                }
                list.chunked(3).forEachIndexed { r, row ->
                    item(key = "row$r") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { c -> Cell(c, Modifier.weight(1f)) { preview = c } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }

    preview?.let { c -> Preview(c, onUse = { pic -> preview = null; onPick(pic); onDone() }, onBack = { preview = null }) }
}

@Composable
private fun Cell(c: JmCoverFetch.Candidate, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) { JmArt(c.thumb, size = maxWidth, corner = 8.dp) }
        Text(c.release, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text(listOfNotNull(c.artist, c.year).joinToString(" · "), style = MaterialTheme.typography.labelSmall,
            color = if (c.matched) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(c.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

/** The picked cover at full size, with its size, before it is used. */
@Composable
private fun Preview(c: JmCoverFetch.Candidate, onUse: (JmFlacTags.Picture) -> Unit, onBack: () -> Unit) {
    var pic by remember(c) { mutableStateOf<JmFlacTags.Picture?>(null) }
    var bitmap by remember(c) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(c) { mutableStateOf(false) }
    LaunchedEffect(c) {
        val p = JmCoverFetch.download(c)
        if (p == null) { failed = true; return@LaunchedEffect }
        bitmap = withContext(Dispatchers.Default) {
            val opts = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(p.width, p.height) / 1200) }
            BitmapFactory.decodeByteArray(p.data, 0, p.data.size, opts)
        }
        pic = p
    }
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(c.release, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    val b = bitmap
                    when {
                        b != null -> Image(b.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                        failed -> Text(stringResource(R.string.jm_tag_cover_none_found))
                        else -> CircularProgressIndicator(Modifier.size(32.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                val p = pic
                Text(
                    listOfNotNull(
                        p?.let { "${it.width} × ${it.height}" + if (it.mime.endsWith("png")) " · PNG" else " · JPEG" },
                        p?.let { "%.1f MB".format(it.data.size / 1_048_576f) },
                        c.source, c.artist, c.year, c.tracks?.let { stringResource(R.string.jm_cover_tracks, it) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(enabled = pic != null, onClick = { pic?.let(onUse) }) { Text(stringResource(R.string.jm_cover_use)) } },
        dismissButton = { TextButton(onClick = onBack) { Text(stringResource(android.R.string.cancel)) } },
    )
}
