package com.music.bitchord.jmplayer

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.GROUP_INSET
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Lines of the lyrics already in a song file set against lines fetched
 * online, so the listener can judge which to keep. Timed lyrics are matched
 * by time (lines within 1.5 s are one row), untimed ones line by line.
 */
object JmLyricsCompare {
    enum class Kind { NONE, PLAIN, LINES, WORDS }

    data class Row(val current: LyricLine?, val fetched: LyricLine?, val same: Boolean)

    private const val SAME_TIME_MS = 1_500L

    fun kind(lines: List<LyricLine>?): Kind = when {
        lines.isNullOrEmpty() -> Kind.NONE
        lines.any { it.isWordSynced } -> Kind.WORDS
        lines.any { it.timeMs > 0L } -> Kind.LINES
        else -> Kind.PLAIN
    }

    fun align(current: List<LyricLine>, fetched: List<LyricLine>): List<Row> {
        val a = current.filter { it.text.isNotBlank() }
        val b = fetched.filter { it.text.isNotBlank() }
        val timed = a.any { it.timeMs > 0 } && b.any { it.timeMs > 0 }
        if (!timed) {
            return List(maxOf(a.size, b.size)) { i ->
                val x = a.getOrNull(i); val y = b.getOrNull(i)
                Row(x, y, x != null && y != null && norm(x.text) == norm(y.text))
            }
        }
        val out = ArrayList<Row>()
        var i = 0; var j = 0
        while (i < a.size || j < b.size) {
            val x = a.getOrNull(i); val y = b.getOrNull(j)
            when {
                x != null && y != null && abs(x.timeMs - y.timeMs) <= SAME_TIME_MS -> {
                    out += Row(x, y, norm(x.text) == norm(y.text)); i++; j++
                }
                y == null || (x != null && x.timeMs < y.timeMs) -> { out += Row(x, null, false); i++ }
                else -> { out += Row(null, y, false); j++ }
            }
        }
        return out
    }

    /**
     * How well the fetched lyrics follow the song's own, which are the
     * reference: [matched] of the [reference] words appear in the fetched copy
     * in the same order (longest common run of words), [missing] don't, and
     * the fetched copy has [extra] words the reference doesn't.
     */
    data class Match(val reference: Int, val matched: Int, val extra: Int) {
        val missing: Int get() = reference - matched
        /** Matched words over the reference, each extra word counting half against. */
        val percent: Int get() = if (reference == 0) 0 else (matched * 100.0 / (reference + extra / 2.0)).toInt().coerceIn(0, 100)
    }

    fun match(current: List<LyricLine>, fetched: List<LyricLine>): Match {
        val a = words(current)
        val b = words(fetched)
        if (a.isEmpty() || b.isEmpty()) return Match(a.size, 0, b.size)
        // Longest common subsequence of words, two rows at a time.
        var prev = IntArray(b.size + 1)
        var row = IntArray(b.size + 1)
        for (x in a) {
            for (j in 1..b.size) row[j] = if (x == b[j - 1]) prev[j - 1] + 1 else maxOf(prev[j], row[j - 1])
            val t = prev; prev = row; row = t
            row.fill(0)
        }
        val common = prev[b.size]
        return Match(a.size, common, b.size - common)
    }

    /**
     * Whether the fetched timing follows the song's own: each of your timed
     * lines is paired with the fetched line holding most of its words (in
     * order), and their start times compared. [inSync] is the share of paired
     * lines starting within [TOLERANCE_MS]; [offsetMs] the typical gap
     * (fetched minus yours, the median); [shifted] the share within
     * [TOLERANCE_MS] once that gap is taken out, which tells a whole-song
     * offset apart from timing that wanders.
     */
    data class Timing(val lines: Int, val inSync: Int, val offsetMs: Long, val shifted: Int) {
        enum class Verdict { IN_SYNC, OFFSET, OUT_OF_SYNC }
        val verdict: Verdict get() = when {
            inSync >= 80 -> Verdict.IN_SYNC
            shifted >= 80 -> Verdict.OFFSET
            else -> Verdict.OUT_OF_SYNC
        }
    }

    const val TOLERANCE_MS = 500L

    /** Null when either side has no timing, or no lines could be paired. */
    fun timing(current: List<LyricLine>, fetched: List<LyricLine>): Timing? {
        val a = current.filter { it.text.isNotBlank() }
        val b = fetched.filter { it.text.isNotBlank() }
        if (a.none { it.timeMs > 0 } || b.none { it.timeMs > 0 }) return null
        val aw = a.flatMapIndexed { i, l -> norm(l.text).split(' ').filter { it.isNotEmpty() }.map { it to i } }
        val bw = b.flatMapIndexed { i, l -> norm(l.text).split(' ').filter { it.isNotEmpty() }.map { it to i } }
        if (aw.isEmpty() || bw.isEmpty() || aw.size.toLong() * bw.size > 1_000_000L) return null
        // Longest common run of words, kept whole so the pairs can be read back.
        val dp = Array(aw.size + 1) { IntArray(bw.size + 1) }
        for (i in aw.indices.reversed()) for (j in bw.indices.reversed()) {
            dp[i][j] = if (aw[i].first == bw[j].first) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        }
        val votes = HashMap<Int, HashMap<Int, Int>>() // your line -> fetched line -> words shared
        var i = 0; var j = 0
        while (i < aw.size && j < bw.size) {
            when {
                aw[i].first == bw[j].first -> {
                    votes.getOrPut(aw[i].second) { HashMap() }.merge(bw[j].second, 1, Int::plus); i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }
        val diffs = votes.mapNotNull { (ai, v) ->
            val bj = v.maxByOrNull { it.value }?.key ?: return@mapNotNull null
            b[bj].timeMs - a[ai].timeMs
        }
        if (diffs.isEmpty()) return null
        val median = diffs.sorted()[diffs.size / 2]
        val within = diffs.count { abs(it) <= TOLERANCE_MS }
        val shifted = diffs.count { abs(it - median) <= TOLERANCE_MS }
        return Timing(diffs.size, within * 100 / diffs.size, median, shifted * 100 / diffs.size)
    }

    /** Short label and colour for a [Timing], shared by the compare page and the Fetched lyrics list. */
    @Composable
    fun timingLabel(t: Timing): Pair<String, Color> = when (t.verdict) {
        Timing.Verdict.IN_SYNC -> stringResource(R.string.jm_timing_in_sync) to JmTint.Green
        Timing.Verdict.OFFSET -> stringResource(R.string.jm_timing_offset, seconds(t.offsetMs)) to JmTint.Orange
        Timing.Verdict.OUT_OF_SYNC -> stringResource(R.string.jm_timing_out) to JmTint.Red
    }

    /** Signed seconds, one decimal: "+1.2" means the fetched lines come later. */
    fun seconds(ms: Long): String = (if (ms >= 0) "+" else "-") + String.format(java.util.Locale.US, "%.1f", abs(ms) / 1000.0)

    /** [match]'s percentage. */
    fun similarity(current: List<LyricLine>, fetched: List<LyricLine>): Int = match(current, fetched).percent

    private fun words(lines: List<LyricLine>) = lines.flatMap { l -> norm(l.text).split(' ').filter { it.isNotEmpty() } }

    internal fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()

    /** The lyrics in the file at [path]: word-timed first, then LYRICS, then UNSYNCEDLYRICS. */
    fun inFile(path: String?): List<LyricLine>? {
        val info = path?.let { JmFlacTags.info(File(it)) } ?: return null
        val text = info.richestLyrics() ?: return null
        return EmbeddedLyrics.linesOf(text)
    }
}

@Composable
private fun kindLabel(kind: JmLyricsCompare.Kind): String = stringResource(
    when (kind) {
        JmLyricsCompare.Kind.WORDS -> R.string.jm_compare_words
        JmLyricsCompare.Kind.LINES -> R.string.jm_compare_lines
        JmLyricsCompare.Kind.PLAIN -> R.string.jm_compare_plain
        JmLyricsCompare.Kind.NONE -> R.string.jm_compare_none
    },
)

private fun stamp(ms: Long) = if (ms <= 0) "" else "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/**
 * One song's fetched lyrics against what its file holds: a summary (kind of
 * timing, line count, how many words match), then the two side by side with
 * the lines that differ highlighted. Keep current, or use the fetched ones.
 * With nothing in the file, it's Add to file or Discard.
 */
@Composable
internal fun JmLyricsCompareScreen(entry: JmLyricsStore.Entry, onDone: () -> Unit, onNext: (() -> Unit)? = null) {
    // 2.0: from the review list, a decision moves on to the next song; Back leaves.
    val decided = onNext ?: onDone
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf<List<LyricLine>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var song by remember { mutableStateOf<Song?>(null) }
    var mode by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val fetched = remember(entry) { EmbeddedLyrics.linesOf(entry.words.ifEmpty { entry.lrc }).orEmpty() }
    LaunchedEffect(entry.uri) {
        withContext(Dispatchers.IO) {
            current = JmLyricsCompare.inFile(JmLrc.pathOf(context, Uri.parse(entry.uri)))
            song = JmLocalLibrary.songs(context).firstOrNull { it.localUri == entry.uri }
        }
        loaded = true
    }
    val has = !current.isNullOrEmpty()
    val rows = remember(current, fetched) { JmLyricsCompare.align(current.orEmpty(), fetched) }
    val curKind = JmLyricsCompare.kind(current)
    val newKind = JmLyricsCompare.kind(fetched)

    JmPage(
        title = entry.title,
        onClose = onDone,
        bottomBar = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        enabled = loaded && !busy,
                        onClick = {
                            JmLyricsStore.discard(entry)
                            if (has) android.widget.Toast.makeText(context, R.string.jm_compare_kept, android.widget.Toast.LENGTH_SHORT).show()
                            decided()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(50.dp),
                    ) { Text(stringResource(if (has) R.string.jm_compare_keep else R.string.jm_lyrics_discard), fontWeight = FontWeight.SemiBold) }
                    Button(
                        enabled = loaded && !busy,
                        onClick = {
                            if (!JmTools.canWrite()) return@Button
                            busy = true
                            scope.launch {
                                val outcome = JmLyricsStore.embed(context.applicationContext, entry)
                                busy = false
                                JmTools.toast(context, outcome)
                                if (outcome != JmTagWriter.Outcome.FAILED) decided()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(50.dp),
                    ) { Text(stringResource(if (has) R.string.jm_compare_use else R.string.jm_compare_add), fontWeight = FontWeight.SemiBold) }
                }
            }
        },
    ) {
        item(key = "head") {
            Row(Modifier.jmAppear(0).fillMaxWidth().padding(horizontal = GROUP_INSET, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                JmArt(song?.thumbnailUrl, size = 56.dp, corner = 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.source.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item(key = "summary") {
            Box(Modifier.jmAppear(1).padding(top = 10.dp)) {
                JmCard {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Summary(stringResource(R.string.jm_compare_current), curKind, current?.count { it.text.isNotBlank() } ?: 0, Modifier.weight(1f))
                        Box(Modifier.width(0.5.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline))
                        Summary(stringResource(R.string.jm_compare_fetched), newKind, fetched.count { it.text.isNotBlank() }, Modifier.weight(1f))
                    }
                    if (has) {
                        JmDivider(0.dp)
                        val m = JmLyricsCompare.match(current.orEmpty(), fetched)
                        val pct = m.percent
                        val timing = when {
                            newKind.ordinal > curKind.ordinal -> Triple(R.string.jm_compare_better_timing, JmTint.Green, SfIcons.Check)
                            newKind.ordinal < curKind.ordinal -> Triple(R.string.jm_compare_worse_timing, JmTint.Orange, SfIcons.Warning)
                            else -> Triple(R.string.jm_compare_same_timing, JmTint.Gray, SfIcons.Clock)
                        }
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(56.dp)) { JmCount(pct, MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (pct >= 80) JmTint.Green else JmTint.Orange) }
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.jm_compare_same, pct), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    stringResource(R.string.jm_compare_word_counts, m.matched, m.reference, m.missing, m.extra),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                    Icon(timing.third, contentDescription = null, tint = timing.second, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(timing.first), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        // Whether the fetched lines start when the song's own do.
                        val sync = remember(current, fetched) { JmLyricsCompare.timing(current.orEmpty(), fetched) }
                        if (sync != null) {
                            JmDivider(0.dp)
                            val (label, tint) = JmLyricsCompare.timingLabel(sync)
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(56.dp)) { JmCount(sync.inSync, MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = tint) }
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        stringResource(R.string.jm_timing_detail, sync.inSync, sync.lines, JmLyricsCompare.seconds(sync.offsetMs)),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (has) {
            item(key = "mode") {
                JmSegmented(
                    listOf(stringResource(R.string.jm_compare_side), stringResource(R.string.jm_compare_current_only), stringResource(R.string.jm_compare_fetched_only)),
                    mode, { mode = it }, Modifier.padding(top = 18.dp, bottom = 6.dp),
                )
            }
            item(key = "hint") { JmFooter(stringResource(R.string.jm_compare_different)) }
        }
        item(key = "spacer") { Spacer(Modifier.height(10.dp)) }
        if (has) {
            itemsIndexed(rows, key = { i, _ -> "r$i-$mode" }) { i, row ->
                AnimatedContent(mode, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "mode") { m ->
                    when (m) {
                        0 -> SideRow(row, i)
                        1 -> row.current?.let { OneLine(it, false, i) } ?: Spacer(Modifier.height(0.dp))
                        else -> row.fetched?.let { OneLine(it, !row.same, i) } ?: Spacer(Modifier.height(0.dp))
                    }
                }
            }
        } else {
            itemsIndexed(fetched.filter { it.text.isNotBlank() }, key = { i, _ -> "f$i" }) { i, line -> OneLine(line, false, i) }
        }
    }
}

@Composable
private fun Summary(title: String, kind: JmLyricsCompare.Kind, lines: Int, modifier: Modifier) {
    Column(modifier.padding(14.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(kindLabel(kind), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp),
            color = if (kind == JmLyricsCompare.Kind.NONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        if (lines > 0) Text(stringResource(R.string.jm_compare_n_lines, lines), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SideRow(row: JmLyricsCompare.Row, index: Int) {
    val diff = !row.same
    val tint = MaterialTheme.colorScheme.primary
    Row(
        Modifier.jmAppear(index + 3).fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 12.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp)).background(if (diff) tint.copy(alpha = 0.08f) else Color.Transparent),
    ) {
        Cell(row.current, Modifier.weight(1f), dim = false)
        Box(Modifier.width(0.5.dp).fillMaxHeight().padding(vertical = 4.dp).background(MaterialTheme.colorScheme.outline))
        Cell(row.fetched, Modifier.weight(1f), dim = false, accent = diff)
    }
}

@Composable
private fun Cell(line: LyricLine?, modifier: Modifier, dim: Boolean, accent: Boolean = false) {
    Column(modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        if (line == null) {
            Text("—", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            return@Column
        }
        if (line.timeMs > 0) Text(stamp(line.timeMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            line.text, style = MaterialTheme.typography.bodyMedium,
            color = when { accent -> MaterialTheme.colorScheme.primary; dim -> MaterialTheme.colorScheme.onSurfaceVariant; else -> MaterialTheme.colorScheme.onSurface },
        )
    }
}

@Composable
private fun OneLine(line: LyricLine, accent: Boolean, index: Int) {
    Row(Modifier.jmAppear(index + 3).fillMaxWidth().padding(horizontal = GROUP_INSET + 4.dp, vertical = 5.dp)) {
        Text(stamp(line.timeMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp).padding(top = 3.dp))
        Text(line.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
            color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}
