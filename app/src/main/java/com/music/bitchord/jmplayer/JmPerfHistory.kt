package com.music.bitchord.jmplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.ceil

private enum class Span { DAY, WEEK, MONTH }
private enum class Measure { TIME, BATTERY }

private val OnScreen = JmTint.Blue
private val Behind = JmTint.Teal

/**
 * Performance > History: JM Player's use by day, week or month, as the
 * phone's own screen time page shows it. A bar chart (hours of the day, or
 * days of the week), or a calendar for a month; tap a day to open it. Under
 * it the totals: time on screen and in the background, how far the battery
 * fell, processor time and the most memory used.
 */
@Composable
internal fun JmPerfHistory() {
    val changes by JmPerfLog.changes.collectAsStateWithLifecycle()
    val today = remember(changes) { LocalDate.now() }
    var span by rememberSaveable { mutableStateOf(Span.WEEK) }
    var measure by rememberSaveable { mutableStateOf(Measure.TIME) }
    var anchor by remember { mutableStateOf(today) }
    val locale = Locale.getDefault()
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val (from, to) = when (span) {
        Span.DAY -> anchor to anchor
        Span.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(firstDay)).let { it to it.plusDays(6) }
        Span.MONTH -> YearMonth.from(anchor).let { it.atDay(1) to it.atEndOfMonth() }
    }
    val sum = remember(changes, from, to) { JmPerfLog.sum(from, to) }
    val earliest = remember(changes) { JmPerfLog.first() }

    Column {
        JmHeader(stringResource(R.string.jm_perf_history))
        JmCard {
            Column(Modifier.padding(vertical = 12.dp)) {
                JmSegmented(
                    listOf(stringResource(R.string.jm_perf_span_day), stringResource(R.string.jm_perf_span_week), stringResource(R.string.jm_perf_span_month)),
                    span.ordinal, { span = Span.entries[it] }, Modifier.padding(horizontal = 12.dp),
                )
                // Which day, week or month, with arrows.
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = earliest != null && from > earliest, onClick = { anchor = step(anchor, span, -1) }) {
                        Icon(SfIcons.ArrowBack, stringResource(R.string.jm_perf_earlier), tint = if (earliest != null && from > earliest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    }
                    Text(
                        periodName(span, from, to, today, locale),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                    IconButton(enabled = to < today, onClick = { anchor = step(anchor, span, 1) }) {
                        Icon(SfIcons.ChevronRight, stringResource(R.string.jm_perf_later),
                            tint = if (to < today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    }
                }
                // The headline: total, or the daily average over a week or month.
                Column(Modifier.padding(horizontal = 16.dp)) {
                    val days = if (span == Span.DAY) 1 else sum.days.coerceAtLeast(1)
                    Text(
                        stringResource(if (span == Span.DAY) R.string.jm_perf_total else R.string.jm_perf_daily_average),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (measure == Measure.TIME) hm(sum.ms / days) else pct(sum.battery / days),
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                AnimatedContent(span to from, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "chart") { (sp, start) ->
                    when (sp) {
                        Span.DAY -> HourBars(start, measure, changes)
                        Span.WEEK -> DayBars(start, measure, changes, today) { anchor = it; span = Span.DAY }
                        Span.MONTH -> MonthCalendar(YearMonth.from(start), measure, changes, today, firstDay, locale) { anchor = it; span = Span.DAY }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Legend(OnScreen, stringResource(R.string.jm_perf_on_screen))
                    Spacer(Modifier.width(14.dp))
                    Legend(Behind, stringResource(R.string.jm_perf_background))
                    Spacer(Modifier.weight(1f))
                }
                JmSegmented(
                    listOf(stringResource(R.string.jm_perf_measure_time), stringResource(R.string.jm_perf_measure_battery)),
                    measure.ordinal, { measure = Measure.entries[it] }, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        // Totals for the shown day, week or month.
        JmCard(Modifier.padding(top = 12.dp)) {
            HistoryRow(R.string.jm_perf_on_screen, hm(sum.fgMs), pct(sum.batFg))
            JmDivider(16.dp)
            HistoryRow(R.string.jm_perf_background, hm(sum.bgMs), pct(sum.batBg))
            JmDivider(16.dp)
            HistoryRow(R.string.jm_perf_battery_fell_total, pct(sum.battery), null)
            JmDivider(16.dp)
            HistoryRow(R.string.jm_perf_cpu_time, JmPerf.duration(sum.cpu), JmPerf.load(sum.cpu, sum.ms))
            if (sum.peakKb > 0) {
                JmDivider(16.dp)
                HistoryRow(R.string.jm_perf_ram_peak, JmPerf.mb(sum.peakKb), null)
            }
        }
        JmFooter(stringResource(R.string.jm_perf_history_foot))
    }
}

/** Day view: 24 bars, one per hour. */
@Composable
private fun HourBars(date: LocalDate, measure: Measure, changes: Int) {
    val day = remember(date, changes) { JmPerfLog.day(date) }
    val bars = (0 until 24).map { h ->
        if (day == null) 0f to 0f
        else if (measure == Measure.TIME) day.fg[h] / 60000f to day.bg[h] / 60000f
        else day.batFg[h] to day.batBg[h]
    }
    Bars(bars, labels = (0 until 24).map { if (it % 6 == 0) hourName(it) else "" }, measure = measure, hourly = true)
}

/** Week view: seven bars, one per day; tap one to open the day. */
@Composable
private fun DayBars(start: LocalDate, measure: Measure, changes: Int, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val dates = (0..6L).map { start.plusDays(it) }
    val bars = remember(start, measure, changes) {
        dates.map { d ->
            val day = JmPerfLog.day(d)
            if (day == null) 0f to 0f
            else if (measure == Measure.TIME) day.fgMs / 60000f to day.bgMs / 60000f
            else day.batFg.sum() to day.batBg.sum()
        }
    }
    val locale = Locale.getDefault()
    Bars(
        bars,
        labels = dates.map { it.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) },
        measure = measure,
        highlight = dates.indexOf(today),
        onTap = { i -> if (dates[i] <= today) onDay(dates[i]) },
    )
}

/**
 * Stacked bars (on screen under background), a dashed average line for
 * days, and the top value on the right, in the phone's screen time style.
 */
@Composable
private fun Bars(
    bars: List<Pair<Float, Float>>,
    labels: List<String>,
    measure: Measure,
    hourly: Boolean = false,
    highlight: Int = -1,
    onTap: ((Int) -> Unit)? = null,
) {
    val top = niceTop(bars.maxOfOrNull { it.first + it.second } ?: 0f, measure, hourly)
    val used = bars.filter { it.first + it.second > 0f }
    val average = if (!hourly && used.isNotEmpty()) used.sumOf { (it.first + it.second).toDouble() }.toFloat() / used.size else null
    val grid = MaterialTheme.colorScheme.outlineVariant
    val averageColor = JmTint.Green
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth().height(150.dp).drawBehind {
                    listOf(0f, 0.5f, 1f).forEach { f ->
                        val y = size.height * f
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f,
                            pathEffect = if (f == 1f) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    }
                    average?.let { a ->
                        val y = size.height * (1f - (a / top).coerceIn(0f, 1f))
                        drawLine(averageColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    }
                },
                horizontalArrangement = Arrangement.spacedBy(if (hourly) 3.dp else 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEachIndexed { i, (a, b) ->
                    val fa by animateFloatAsState((a / top).coerceIn(0f, 1f), tween(500), label = "a$i")
                    val fb by animateFloatAsState((b / top).coerceIn(0f, 1f - fa), tween(500), label = "b$i")
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .then(if (onTap != null) Modifier.clip(RoundedCornerShape(4.dp)).clickable { onTap(i) } else Modifier),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        val shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                        val rest = 1f - fa - fb
                        if (rest > 0f) Spacer(Modifier.fillMaxWidth().weight(rest))
                        if (fb > 0f) Box(Modifier.fillMaxWidth().weight(fb).clip(shape).background(Behind))
                        if (fa > 0f) Box(Modifier.fillMaxWidth().weight(fa).clip(if (fb > 0f) RoundedCornerShape(0.dp) else shape).background(OnScreen))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(if (hourly) 3.dp else 10.dp)) {
                labels.forEachIndexed { i, l ->
                    Text(
                        l, style = MaterialTheme.typography.labelSmall,
                        color = if (i == highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (i == highlight) FontWeight.Bold else FontWeight.Normal,
                        textAlign = if (hourly) TextAlign.Start else TextAlign.Center,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Column(Modifier.height(150.dp).padding(start = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(axis(top, measure), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(axis(top / 2, measure), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    average?.let {
        Row(Modifier.padding(start = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 14.dp, height = 2.dp).background(averageColor))
            Text(
                stringResource(R.string.jm_perf_avg_line, if (measure == Measure.TIME) hm((it * 60000).toLong()) else pct(it)),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

/** Month view: a calendar, each day shaded by how much it was used. */
@Composable
private fun MonthCalendar(
    month: YearMonth, measure: Measure, changes: Int, today: LocalDate, firstDay: DayOfWeek, locale: Locale,
    onDay: (LocalDate) -> Unit,
) {
    val values = remember(month, measure, changes) {
        (1..month.lengthOfMonth()).associate { d ->
            val date = month.atDay(d)
            val day = JmPerfLog.day(date)
            date to when {
                day == null -> 0f
                measure == Measure.TIME -> (day.fgMs + day.bgMs) / 60000f
                else -> day.battery
            }
        }
    }
    val max = values.values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    val lead = ((month.atDay(1).dayOfWeek.value - firstDay.value) + 7) % 7
    val cells = lead + month.lengthOfMonth()
    val weeks = ceil(cells / 7.0).toInt()
    val weekdays = (0..6).map { firstDay.plus(it.toLong()).getDisplayName(TextStyle.NARROW, locale) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            weekdays.forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        for (w in 0 until weeks) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0..6) {
                    val n = w * 7 + c - lead + 1
                    Box(Modifier.weight(1f).aspectRatio(0.9f)) {
                        if (n in 1..month.lengthOfMonth()) {
                            val date = month.atDay(n)
                            val v = values[date] ?: 0f
                            val future = date > today
                            val shade by animateFloatAsState(if (v > 0f) 0.15f + 0.75f * (v / max) else 0f, tween(450), label = "d$n")
                            Column(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                                    .background(if (v > 0f) OnScreen.copy(alpha = shade) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (future) 0.25f else 0.6f))
                                    .then(if (!future) Modifier.clickable { onDay(date) } else Modifier)
                                    .padding(2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                val strong = shade > 0.55f
                                Text(
                                    "$n", style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (date == today) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        strong -> Color.White
                                        date == today -> MaterialTheme.colorScheme.primary
                                        future -> MaterialTheme.colorScheme.outline
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                if (v > 0f) Text(
                                    if (measure == Measure.TIME) short((v * 60000).toLong()) else pct(v),
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                                    color = if (strong) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 5.dp))
    }
}

@Composable
private fun HistoryRow(label: Int, value: String, detail: String?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}


private fun step(anchor: LocalDate, span: Span, by: Long): LocalDate = when (span) {
    Span.DAY -> anchor.plusDays(by)
    Span.WEEK -> anchor.plusWeeks(by)
    Span.MONTH -> anchor.plusMonths(by)
}

@Composable
private fun periodName(span: Span, from: LocalDate, to: LocalDate, today: LocalDate, locale: Locale): String = when (span) {
    Span.DAY -> when (from) {
        today -> stringResource(R.string.jm_perf_today)
        today.minusDays(1) -> stringResource(R.string.jm_perf_yesterday)
        else -> from.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
    }
    Span.WEEK -> if (today in from..to) stringResource(R.string.jm_perf_this_week)
        else from.format(DateTimeFormatter.ofPattern("d MMM", locale)) + " – " + to.format(DateTimeFormatter.ofPattern("d MMM", locale))
    Span.MONTH -> if (YearMonth.from(today) == YearMonth.from(from)) stringResource(R.string.jm_perf_this_month)
        else from.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
}

/** A round top for the chart: minutes up to whole hours, battery points up to a step of 1, 2, 5 or 10. */
private fun niceTop(max: Float, measure: Measure, hourly: Boolean): Float {
    if (measure == Measure.TIME) {
        if (hourly) return listOf(15f, 30f, 60f).firstOrNull { max <= it } ?: 60f
        val steps = listOf(30f, 60f, 120f, 180f, 240f, 360f, 480f, 720f, 960f, 1440f)
        return steps.firstOrNull { max <= it } ?: 1440f
    }
    val steps = listOf(1f, 2f, 5f, 10f, 20f, 30f, 50f, 75f, 100f, 150f, 200f)
    return steps.firstOrNull { max <= it } ?: (ceil(max / 50f) * 50f)
}

private fun axis(v: Float, measure: Measure): String = if (measure == Measure.TIME) {
    if (v >= 60f) (if (v % 60f == 0f) "${(v / 60).toInt()} h" else "%.1f h".format(Locale.ROOT, v / 60)) else "${v.toInt()} m"
} else pct(v)

private fun hm(ms: Long): String {
    val m = ms / 60000
    return when {
        m >= 60 -> "${m / 60} h ${m % 60} min"
        else -> "$m min"
    }
}

private fun short(ms: Long): String {
    val m = ms / 60000
    return if (m >= 60) "${m / 60}h${if (m % 60 >= 10) " " + (m % 60) else ""}" else "${m}m"
}

private fun pct(v: Float): String = when {
    v <= 0f -> "0%"
    v < 1f -> "<1%"
    else -> "%.0f%%".format(Locale.ROOT, v)
}

private fun hourName(h: Int): String = when (h) {
    0 -> "12a"
    12 -> "12p"
    else -> if (h < 12) "${h}a" else "${h - 12}p"
}
