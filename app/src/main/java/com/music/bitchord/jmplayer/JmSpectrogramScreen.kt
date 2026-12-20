package com.music.bitchord.jmplayer

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Spectrogram from the song menu (2.0): the whole song, left to right, with
 * the frequency scale (kHz) and the time under it drawn outside the picture
 * so the numbers stay readable, and a key for the colours.
 */
@Composable
internal fun JmSpectrogramScreen(song: Song, onDone: () -> Unit) {
    var gram by remember { mutableStateOf<JmQuality.Gram?>(null) }
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(song.localPath) {
        val path = song.localPath ?: run { failed = true; return@LaunchedEffect }
        val g = JmQuality.gram(path, columns = 320) { progress = it }
        if (g == null || g.columns.isEmpty()) { failed = true; return@LaunchedEffect }
        gram = g
        bmp = withContext(Dispatchers.Default) { spectrogramBitmap(g.columns, h = 400) }
    }
    JmPage(stringResource(R.string.jm_gram_title), onDone) {
        item(key = "song") {
            Column(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        JmArt(song.thumbnailUrl, size = 52.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(song.artist.takeIf { it.isNotBlank() }, gram?.let { "%.1f kHz".format(it.rate / 1000f) }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        item(key = "gram") {
            Column(Modifier.jmAppear(1).padding(top = 12.dp)) {
                JmCard {
                    val g = gram
                    val b = bmp
                    when {
                        failed -> Text(stringResource(R.string.jm_gram_failed), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
                        g == null || b == null -> Column(
                            Modifier.fillMaxWidth().height(320.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.jm_gram_reading) + if (progress > 0f) " ${(progress * 100).toInt()}%" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> GramChart(g, b)
                    }
                }
                JmFooter(stringResource(R.string.jm_gram_foot))
            }
        }
    }
}

@Composable
private fun GramChart(g: JmQuality.Gram, bmp: Bitmap) {
    val nyq = g.rate / 2f
    val step = when {
        nyq > 60_000 -> 20_000
        nyq > 30_000 -> 10_000
        else -> 4_000
    }
    val marks = remember(nyq, step) { generateSequence(0) { it + step }.takeWhile { it <= nyq }.toList() }
    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
    val keyBrush = remember { Brush.horizontalGradient(GRAM_STOPS.map { Color(it) }) }
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(bmp) { alpha.animateTo(1f, tween(500)) }
    val chartH = 300.dp
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)) {
        Row {
            // kHz scale, outside the picture.
            Box(Modifier.width(34.dp).height(chartH)) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    marks.forEach { hz ->
                        val y = maxHeight * (1f - hz / nyq)
                        Text(
                            if (hz == 0) "0" else "${hz / 1000}k", style = labelStyle, color = muted,
                            modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp)
                                .offset(y = (y - 7.dp).coerceIn(0.dp, maxHeight - 14.dp)),
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).height(chartH).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
                Image(
                    imageBitmap, null, contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value },
                )
                Canvas(Modifier.fillMaxSize()) {
                    marks.drop(1).forEach { hz ->
                        val y = size.height * (1f - hz / nyq)
                        drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, y), Offset(size.width, y), 1f)
                    }
                    for (i in 1..3) {
                        val x = size.width * i / 4f
                        drawLine(Color.White.copy(alpha = 0.10f), Offset(x, 0f), Offset(x, size.height), 1f)
                    }
                    drawRect(Color.White.copy(alpha = 0.12f), style = Stroke(1f))
                }
            }
        }
        // Time under the picture.
        val secs = (g.durationUs / 1_000_000L).toInt()
        Row(Modifier.fillMaxWidth().padding(start = 34.dp, top = 6.dp)) {
            listOf(0, secs / 4, secs / 2, secs * 3 / 4, secs).forEachIndexed { i, t ->
                Text(
                    "%d:%02d".format(t / 60, t % 60), style = labelStyle, color = muted,
                    modifier = Modifier.weight(1f),
                    textAlign = when (i) {
                        0 -> androidx.compose.ui.text.style.TextAlign.Start
                        4 -> androidx.compose.ui.text.style.TextAlign.End
                        else -> androidx.compose.ui.text.style.TextAlign.Center
                    },
                )
            }
        }
        // Colour key: quiet to loud.
        Row(Modifier.fillMaxWidth().padding(start = 34.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.jm_gram_quiet), style = labelStyle, color = muted)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(keyBrush),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.jm_gram_loud), style = labelStyle, color = muted)
        }
    }
}
