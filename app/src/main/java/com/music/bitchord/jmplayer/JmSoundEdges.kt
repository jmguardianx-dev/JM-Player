package com.music.bitchord.jmplayer

import android.content.Context
import android.net.Uri
import android.os.Process
import com.music.bitchord.playback.smart.AudioDecoder
import com.music.bitchord.playback.smart.LocalAudioSource
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.log10

/**
 * Where a song on the phone can first and last be heard, so a crossfade is
 * over before the silence at the end of a file and skips the silence at the
 * start of the next. Automix has this from its analysis; the plain crossfade
 * (and Automix before its analysis is ready) asks here.
 *
 * Decodes only the first [HEAD_SEC] and last [TAIL_SEC], once per song while
 * the app runs. Null until measured, and for songs that aren't on the phone:
 * those fade against the file's own end as before.
 */
object JmSoundEdges {
    data class Edges(val startMs: Long, val endMs: Long)

    private const val HEAD_SEC = 15.0
    private const val TAIL_SEC = 30.0
    internal const val STEP_SEC = 0.05

    /** A shorter gap at the start isn't worth starting the song anywhere but its beginning. */
    private const val MIN_LEAD_MS = 300L

    /** Kept in front of the first sound, so its attack isn't clipped. */
    private const val PRE_ROLL_MS = 80L

    private const val MAX_KEPT = 500

    @Volatile private var app: Context? = null
    private val known = ConcurrentHashMap<String, Edges>()
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "jm-sound-edges")
    }

    fun init(context: Context) {
        app = context.applicationContext
    }

    /**
     * The edges of the song at [uri], or null while unknown; the first ask
     * starts measuring. [durationMs] may be 0: a local song still waiting in
     * the queue doesn't say how long it is, so its file is asked.
     */
    fun of(uri: Uri?, durationMs: Long): Edges? {
        if (uri == null || !LocalAudioSource.isLocal(uri)) return null
        val key = uri.toString()
        known[key]?.let { return it }
        val context = app ?: return null
        if (asked.add(key)) worker.execute {
            if (known.size >= MAX_KEPT) {
                known.clear()
                asked.clear()
                asked.add(key)
            }
            runCatching { measure(context, uri, durationMs) }.getOrNull()?.let { known[key] = it }
        }
        return null
    }

    private fun measure(context: Context, uri: Uri, durationMs: Long): Edges? {
        // Opened anew for each read: an extractor closes its source when it is released.
        fun <T> read(block: (android.media.MediaDataSource) -> T): T? =
            LocalAudioSource.open(context.contentResolver, uri)?.use(block)
        val duration = if (durationMs > 0L) durationMs / 1000.0 else read(AudioDecoder::containerDurationSeconds) ?: return null
        fun part(from: Double, to: Double) =
            levels(from, to) { a, b, chunk -> read { AudioDecoder.streamRegion(it, a, b, onChunk = chunk) } }
        val head = part(0.0, minOf(HEAD_SEC, duration))
        val tail = part(maxOf(0.0, duration - TAIL_SEC), duration + 1.0)
        return edges(head, tail, (duration * 1000).toLong())
    }

    private fun levels(
        from: Double,
        to: Double,
        stream: (Double, Double, (FloatArray, Double, Int) -> Unit) -> Pair<Double, Double>?,
    ): Map<Int, Double> {
        val meter = Meter()
        return if (stream(from, to, meter::add) == null) emptyMap() else meter.levels()
    }

    /** Mean level of each [STEP_SEC] of a song, by its place in the song. */
    internal class Meter {
        private val sum = HashMap<Int, Double>()
        private val count = HashMap<Int, Int>()

        fun add(samples: FloatArray, atSeconds: Double, sampleRate: Int) {
            if (sampleRate <= 0) return
            var i = 0
            while (i < samples.size) {
                val step = ((atSeconds + i.toDouble() / sampleRate) / STEP_SEC).toInt()
                var squares = 0.0
                val start = i
                // At least one sample a pass, whatever rounding makes of the step's end.
                do {
                    val s = samples[i].toDouble()
                    squares += s * s
                    i++
                } while (i < samples.size && (atSeconds + i.toDouble() / sampleRate) < (step + 1) * STEP_SEC)
                sum[step] = (sum[step] ?: 0.0) + squares
                count[step] = (count[step] ?: 0) + i - start
            }
        }

        /** In dB; silence is -120. */
        fun levels(): Map<Int, Double> =
            sum.mapValues { (step, squares) -> 10 * log10(maxOf(squares / count.getValue(step), 1e-12)) }
    }

    /** The two edges from the levels of a song's opening and ending, or null when the ending wasn't read. */
    internal fun edges(head: Map<Int, Double>, tail: Map<Int, Double>, durationMs: Long): Edges? {
        if (tail.isEmpty()) return null
        val peak = maxOf(head.values.maxOrNull() ?: -120.0, tail.values.max())
        if (peak <= -90) return null
        fun endAt(below: Double): Double? =
            tail.filterValues { it >= peak - below }.keys.maxOrNull()?.let { (it + 1) * STEP_SEC }
        val end = JmAutomix.fadeEnd(endAt(JmAutomix.AUDIBLE_DB), endAt(JmAutomix.SILENCE_DB))
        val start = head.filterValues { it >= peak - JmAutomix.SILENCE_DB }.keys.minOrNull()?.let { (it * STEP_SEC * 1000).toLong() } ?: 0L
        return Edges(
            startMs = if (start < MIN_LEAD_MS) 0L else (start - PRE_ROLL_MS).coerceAtLeast(0L),
            endMs = end?.let { (it * 1000).toLong().coerceAtMost(durationMs) } ?: durationMs,
        )
    }
}
