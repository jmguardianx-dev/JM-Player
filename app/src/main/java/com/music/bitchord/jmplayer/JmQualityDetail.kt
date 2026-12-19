package com.music.bitchord.jmplayer

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.jmplayer.JmQualityMath.Verdict
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.GROUP_INSET
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun khz(hz: Int) = "%.1f kHz".format(hz / 1000f).replace(".0 ", " ")

/**
 * One song's sound quality: the verdict in plain words, the facts it rests
 * on, the averaged spectrum with the cut-off marked, and a spectrogram drawn
 * when the page opens.
 */
@Composable
internal fun JmQualityDetail(item: JmLibraryScan.Item, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by JmQuality.results.collectAsStateWithLifecycle()
    val result = remember(all, item) { JmQuality.resultFor(item) }
    var checking by remember { mutableStateOf(false) }
    var gram by remember { mutableStateOf<Bitmap?>(null) }
    var gramRate by remember { mutableStateOf(0) }
    // Drawn only when asked for: decoding the whole song takes a few seconds of CPU.
    var wanted by remember(item.path) { mutableStateOf(false) }
    LaunchedEffect(item.path, wanted) {
        if (!wanted) return@LaunchedEffect
        val g = JmQuality.spectrogram(item.path) ?: return@LaunchedEffect
        gramRate = g.second
        gram = withContext(Dispatchers.Default) { spectrogramBitmap(g.first) }
    }

    JmPage(title = item.title, onClose = onDone, actions = {
        TextButton(enabled = !checking, onClick = {
            checking = true
            scope.launch { JmQuality.checkOne(context.applicationContext, item); checking = false }
        }) { Text(stringResource(if (result == null) R.string.jm_quality_check_this else R.string.jm_health_rescan), fontWeight = FontWeight.SemiBold) }
    }) {
        item(key = "head") {
            Row(Modifier.jmAppear(0).fillMaxWidth().padding(horizontal = GROUP_INSET, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                JmArt(item.song.thumbnailUrl, size = 84.dp, corner = 10.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.artist.ifBlank { "?" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.album.ifBlank { item.folder }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item(key = "verdict") {
            Box(Modifier.jmAppear(1).padding(top = 12.dp)) {
                JmCard {
                    AnimatedContent(result to checking, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "verdict") { (r, busy) ->
                        Row(Modifier.fillMaxWidth().padding(16.dp)) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.padding(4.dp))
                                return@Row
                            }
                            val (icon, tint, head, body) = verdictText(r, item)
                            JmIconTile(icon, tint, size = 44.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(head, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                                if (r?.padded == true) Text(stringResource(R.string.jm_quality_padded_note), style = MaterialTheme.typography.bodyMedium,
                                    color = JmTint.Indigo, modifier = Modifier.padding(top = 8.dp))
                                if (r?.damaged == true) Text(stringResource(R.string.jm_quality_damaged_note), style = MaterialTheme.typography.bodyMedium,
                                    color = JmTint.Red, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        item(key = "facts") {
            Box(Modifier.jmAppear(2).padding(top = 20.dp)) {
                JmCard {
                    val r = result
                    val facts = buildList {
                        add(stringResource(R.string.jm_quality_format) to item.format)
                        val rate = r?.rate ?: item.info?.rate ?: 0
                        if (rate > 0) add(stringResource(R.string.jm_quality_rate) to khz(rate))
                        val bits = item.info?.bits ?: r?.bits ?: 0
                        if (item.lossless && bits > 0) add(stringResource(R.string.jm_quality_bits) to "$bits-bit")
                        r?.kbps?.let { add(stringResource(R.string.jm_quality_bitrate) to stringResource(R.string.jm_quality_kbps, it)) }
                        if (r != null) {
                            add(stringResource(R.string.jm_quality_reaches) to (r.cutoffHz?.let { khz(it) } ?: stringResource(R.string.jm_quality_full, khz(r.rate / 2))))
                            add(stringResource(R.string.jm_quality_end) to stringResource(if (r.damaged) R.string.jm_quality_no else R.string.jm_quality_yes))
                        }
                    }
                    facts.forEachIndexed { i, (k, v) ->
                        if (i > 0) JmDivider(16.dp)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(k, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(v, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        result?.let { r ->
            item(key = "spectrum") {
                Column(Modifier.jmAppear(3)) {
                    JmHeader(stringResource(R.string.jm_quality_spectrum))
                    JmCard {
                        val tint = verdictTint(r.verdict)
                        SpectrumChart(r.spectrum(), r.rate, r.cutoffHz, tint, Modifier.fillMaxWidth().height(170.dp).padding(12.dp))
                    }
                }
            }
        }
        item(key = "gram") {
            Column(Modifier.jmAppear(4)) {
                JmHeader(stringResource(R.string.jm_quality_spectrogram))
                JmCard {
                    Box(Modifier.fillMaxWidth().height(200.dp).padding(10.dp).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        val bmp = gram
                        if (!wanted) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.jm_quality_spectrogram_ask), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp))
                                TextButton(onClick = { wanted = true }) {
                                    Text(stringResource(R.string.jm_quality_spectrogram_show), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else if (bmp == null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(Modifier.padding(8.dp))
                                Text(stringResource(R.string.jm_quality_spectrogram_wait), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            val alpha = remember { Animatable(0f) }
                            LaunchedEffect(bmp) { alpha.animateTo(1f, tween(600)) }
                            Image(bmp.asImageBitmap(), null, contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)), alpha = alpha.value)
                            GramLines(gramRate, result?.cutoffHz, Modifier.fillMaxSize())
                        }
                    }
                }
                JmFooter(stringResource(R.string.jm_quality_spectrogram_foot))
            }
        }
    }
}

private data class VerdictText(val icon: androidx.compose.ui.graphics.vector.ImageVector, val tint: Color, val head: String, val body: String)

@Composable
private fun verdictText(r: JmQuality.Result?, item: JmLibraryScan.Item): VerdictText {
    if (r == null) return VerdictText(SfIcons.Waves, JmTint.Gray, stringResource(R.string.jm_quality_not_checked), stringResource(R.string.jm_quality_check_sub, 1, 1).substringBefore(". ") + ".")
    val cut = r.cutoffHz
    return when (r.verdict) {
        Verdict.GENUINE -> VerdictText(SfIcons.Check, JmTint.Green, stringResource(R.string.jm_quality_verdict_genuine), stringResource(R.string.jm_quality_verdict_genuine_body))
        Verdict.LOSSY -> VerdictText(SfIcons.Waves, JmTint.Red, stringResource(R.string.jm_quality_verdict_lossy),
            stringResource(R.string.jm_quality_verdict_lossy_body, khz(cut ?: 0), JmQualityMath.estimateKbps(cut) ?: 128))
        Verdict.MAYBE_LOSSY -> VerdictText(SfIcons.Waves, JmTint.Orange, stringResource(R.string.jm_quality_verdict_maybe),
            stringResource(R.string.jm_quality_verdict_maybe_body, khz(cut ?: 0)))
        Verdict.UPSAMPLED -> VerdictText(SfIcons.GraphicEq, JmTint.Purple, stringResource(R.string.jm_quality_verdict_upsampled),
            stringResource(R.string.jm_quality_verdict_upsampled_body, khz(r.rate / 2), khz(cut ?: 22_050)))
        Verdict.WRONG_BITRATE -> VerdictText(SfIcons.ShowChart, JmTint.Orange, stringResource(R.string.jm_quality_verdict_bitrate),
            stringResource(R.string.jm_quality_verdict_bitrate_body, r.kbps ?: 0, khz(cut ?: 0), JmQualityMath.estimateKbps(cut) ?: 128))
        Verdict.UNKNOWN -> VerdictText(SfIcons.Info, JmTint.Gray, stringResource(R.string.jm_quality_verdict_unknown), stringResource(R.string.jm_quality_verdict_unknown_body))
    }
}

private fun verdictTint(v: Verdict) = when (v) {
    Verdict.GENUINE -> JmTint.Green
    Verdict.LOSSY -> JmTint.Red
    Verdict.MAYBE_LOSSY, Verdict.WRONG_BITRATE -> JmTint.Orange
    Verdict.UPSAMPLED -> JmTint.Purple
    Verdict.UNKNOWN -> JmTint.Gray
}

/** The averaged spectrum as a filled curve, drawn in from the left, with the cut-off marked. */
@Composable
private fun SpectrumChart(db: FloatArray, rate: Int, cutoff: Int?, tint: Color, modifier: Modifier) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(db) { reveal.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
    val label = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    Canvas(modifier) {
        if (db.isEmpty()) return@Canvas
        val top = -10f; val bottom = -130f
        val nyq = rate / 2f
        fun x(hz: Float) = hz / nyq * size.width
        fun y(v: Float) = ((top - v.coerceIn(bottom, top)) / (top - bottom)) * size.height
        val paint = android.graphics.Paint().apply { color = label; textSize = 26f; isAntiAlias = true }
        val step = if (nyq > 30_000) 10_000 else 5_000
        var hz = step
        while (hz < nyq) {
            drawLine(grid, Offset(x(hz.toFloat()), 0f), Offset(x(hz.toFloat()), size.height), 1f)
            drawContext.canvas.nativeCanvas.drawText("${hz / 1000}k", x(hz.toFloat()) + 4f, size.height - 4f, paint)
            hz += step
        }
        val path = Path()
        val band = JmQualityMath.BAND_HZ.toFloat()
        db.forEachIndexed { i, v -> val px = x((i + 0.5f) * band); if (i == 0) path.moveTo(px, y(v)) else path.lineTo(px, y(v)) }
        val fill = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        clipRect(right = size.width * reveal.value) {
            drawPath(fill, Brush.verticalGradient(listOf(tint.copy(alpha = 0.45f), tint.copy(alpha = 0.02f))))
            drawPath(path, tint, style = Stroke(2.5f))
        }
        if (cutoff != null) {
            val cx = x(cutoff.toFloat())
            drawLine(tint, Offset(cx, 0f), Offset(cx, size.height), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            paint.color = tint.toArgb(); paint.isFakeBoldText = true
            val text = khz(cutoff)
            val w = paint.measureText(text)
            drawContext.canvas.nativeCanvas.drawText(text, (cx - w - 6f).coerceAtLeast(0f), 28f, paint)
        }
    }
}

/** kHz marks over the spectrogram, and the cut-off line. */
@Composable
private fun GramLines(rate: Int, cutoff: Int?, modifier: Modifier) {
    Canvas(modifier) {
        if (rate <= 0) return@Canvas
        val nyq = rate / 2f
        fun y(hz: Float) = size.height * (1f - hz / nyq)
        val paint = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; alpha = 200; textSize = 24f; isAntiAlias = true }
        val step = if (nyq > 30_000) 10_000 else 5_000
        var hz = step
        while (hz < nyq) {
            drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, y(hz.toFloat())), Offset(size.width, y(hz.toFloat())), 1f)
            drawContext.canvas.nativeCanvas.drawText("${hz / 1000}k", 6f, y(hz.toFloat()) - 4f, paint)
            hz += step
        }
        if (cutoff != null) {
            drawLine(Color.White, Offset(0f, y(cutoff.toFloat())), Offset(size.width, y(cutoff.toFloat())), 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
    }
}

/** Columns of dB into a picture: dark for quiet, through purple and orange to yellow for loud. */
internal fun spectrogramBitmap(columns: List<FloatArray>, h: Int = 220): Bitmap? {
    if (columns.isEmpty()) return null
    val bins = columns.first().size
    val w = columns.size
    val stops = GRAM_STOPS
    fun colour(t: Float): Int {
        val p = t.coerceIn(0f, 1f) * (stops.size - 1)
        val i = p.toInt().coerceAtMost(stops.size - 2)
        val f = p - i
        val a = stops[i]; val b = stops[i + 1]
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1 - f) + ((b shr s) and 0xFF) * f).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
    val px = IntArray(w * h)
    for (x in 0 until w) {
        val col = columns[x]
        for (row in 0 until h) {
            val from = ((h - 1 - row) * bins / h)
            val to = ((h - row) * bins / h).coerceAtLeast(from + 1).coerceAtMost(bins)
            var m = -160f
            for (k in from until to) if (col[k] > m) m = col[k]
            px[row * w + x] = colour((m + 120f) / 100f)
        }
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}

/** The spectrogram's colours, quiet to loud (also the Spectrogram page's key). */
internal val GRAM_STOPS = intArrayOf(0xFF05030A.toInt(), 0xFF2A0B4F.toInt(), 0xFF7B1C8C.toInt(), 0xFFD4405A.toInt(), 0xFFF98C2A.toInt(), 0xFFFCE38A.toInt())
