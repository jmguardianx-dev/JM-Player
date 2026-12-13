package com.music.bitchord.jmplayer

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.TreeMap

/**
 * JM Player's use by day and by hour, for the History part of the
 * Performance page: time on screen and in the background, how far the
 * battery fell in each, processor time and the most memory seen.
 *
 * [JmPerf] hands over each stretch when it ends (switching to or away from
 * the app, a song change, the player closing, and every half minute while
 * the Performance page is open). A stretch that crosses an hour or midnight
 * is split by time. Kept in one small file on the phone for 400 days.
 */
object JmPerfLog {
    class Day(val date: LocalDate) {
        val fg = LongArray(24)
        val bg = LongArray(24)
        val batFg = FloatArray(24)
        val batBg = FloatArray(24)
        var cpuFg = 0L
        var cpuBg = 0L
        var peakKb = 0L

        val fgMs: Long get() = fg.sum()
        val bgMs: Long get() = bg.sum()
        val battery: Float get() = batFg.sum() + batBg.sum()
    }

    /** Totals over some days. */
    class Sum(
        val fgMs: Long, val bgMs: Long,
        val batFg: Float, val batBg: Float,
        val cpuFg: Long, val cpuBg: Long,
        val peakKb: Long,
        /** Days in the range that have anything recorded. */
        val days: Int,
    ) {
        val ms: Long get() = fgMs + bgMs
        val battery: Float get() = batFg + batBg
        val cpu: Long get() = cpuFg + cpuBg
    }

    private const val KEEP_DAYS = 400L
    private val days = TreeMap<LocalDate, Day>()
    private var file: File? = null
    private var loaded = false

    private val _changes = MutableStateFlow(0)
    /** Bumps after every save, so an open page redraws. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val f = File(context.filesDir, "jm_perf_days.json").also { file = it }
        runCatching { if (f.exists()) read(JSONObject(f.readText())) }
    }

    /**
     * Adds one stretch from [wallStart] to [wallEnd] (wall-clock ms) that was
     * on screen ([foreground]) or not, with the processor time and battery
     * points it used, split over the hours it covers.
     */
    @Synchronized
    fun add(wallStart: Long, wallEnd: Long, foreground: Boolean, cpuMs: Long, battery: Float, zone: ZoneId = ZoneId.systemDefault()) {
        if (wallEnd <= wallStart) return
        val total = (wallEnd - wallStart).toFloat()
        var t = wallStart
        while (t < wallEnd) {
            val at = Instant.ofEpochMilli(t).atZone(zone)
            val hourEnd = at.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val end = minOf(hourEnd, wallEnd)
            val piece = end - t
            val share = piece / total
            val day = dayOf(at.toLocalDate())
            val h = at.hour
            if (foreground) {
                day.fg[h] += piece; day.batFg[h] += battery * share; day.cpuFg += (cpuMs * share).toLong()
            } else {
                day.bg[h] += piece; day.batBg[h] += battery * share; day.cpuBg += (cpuMs * share).toLong()
            }
            t = end
        }
    }

    @Synchronized
    fun peak(kb: Long, date: LocalDate = LocalDate.now()) {
        val day = dayOf(date)
        if (kb > day.peakKb) day.peakKb = kb
    }

    private fun dayOf(date: LocalDate) = days.getOrPut(date) { Day(date) }

    @Synchronized
    fun day(date: LocalDate): Day? = days[date]

    @Synchronized
    fun sum(from: LocalDate, to: LocalDate): Sum {
        val range = days.subMap(from, true, to, true).values
        return Sum(
            range.sumOf { it.fgMs }, range.sumOf { it.bgMs },
            range.map { it.batFg.sum() }.sum(), range.map { it.batBg.sum() }.sum(),
            range.sumOf { it.cpuFg }, range.sumOf { it.cpuBg },
            range.maxOfOrNull { it.peakKb } ?: 0L,
            range.count { it.fgMs + it.bgMs > 0 },
        )
    }

    @Synchronized
    fun first(): LocalDate? = if (days.isEmpty()) null else days.firstKey()

    /** Writes the log; called off the main thread. */
    fun save() {
        val f = file ?: return
        val text = synchronized(this) {
            val cutoff = LocalDate.now().minusDays(KEEP_DAYS)
            days.headMap(cutoff).clear()
            write().toString()
        }
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
        _changes.value++
    }

    @Synchronized
    fun clear() {
        days.clear()
    }

    // ---- File format ----

    internal fun write(): JSONObject {
        val root = JSONObject()
        days.values.forEach { d ->
            root.put(d.date.toString(), JSONObject().apply {
                put("fg", JSONArray(d.fg.toList()))
                put("bg", JSONArray(d.bg.toList()))
                put("bf", JSONArray(d.batFg.map { it.toDouble() }))
                put("bb", JSONArray(d.batBg.map { it.toDouble() }))
                put("cf", d.cpuFg)
                put("cb", d.cpuBg)
                put("pk", d.peakKb)
            })
        }
        return root
    }

    internal fun read(root: JSONObject) {
        root.keys().forEach { key ->
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: return@forEach
            val o = root.optJSONObject(key) ?: return@forEach
            val d = Day(date)
            o.optJSONArray("fg")?.let { a -> for (i in 0 until minOf(24, a.length())) d.fg[i] = a.optLong(i) }
            o.optJSONArray("bg")?.let { a -> for (i in 0 until minOf(24, a.length())) d.bg[i] = a.optLong(i) }
            o.optJSONArray("bf")?.let { a -> for (i in 0 until minOf(24, a.length())) d.batFg[i] = a.optDouble(i, 0.0).toFloat() }
            o.optJSONArray("bb")?.let { a -> for (i in 0 until minOf(24, a.length())) d.batBg[i] = a.optDouble(i, 0.0).toFloat() }
            d.cpuFg = o.optLong("cf")
            d.cpuBg = o.optLong("cb")
            d.peakKb = o.optLong("pk")
            days[date] = d
        }
    }
}
