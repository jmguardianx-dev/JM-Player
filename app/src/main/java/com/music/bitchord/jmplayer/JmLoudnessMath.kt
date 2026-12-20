package com.music.bitchord.jmplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/**
 * Loudness as ReplayGain 2.0 measures it: ITU-R BS.1770 / EBU R128
 * integrated loudness (K-weighting, 400 ms blocks every 100 ms, the -70 LUFS
 * and relative -10 LU gates), with the gain to reach -18 LUFS. Blocks are
 * kept as a histogram of 0.1 LU steps, so an album's loudness can be worked
 * out later from its songs' histograms without decoding them again.
 */
object JmLoudnessMath {
    const val REFERENCE_LUFS = -18.0
    private const val BIN_LU = 0.1
    private const val FLOOR = -70.0
    const val BINS = 800 // -70 .. +10 LUFS

    /** Measures one song: feed it interleaved samples in -1..1, then read [result]. */
    class Meter(private val rate: Int, channels: Int) {
        private var ch = channels.coerceAtLeast(1)
        private var filters = Array(ch) { KFilter(rate) }
        private var weights = weightsFor(ch)
        private val segment = (rate / 10).coerceAtLeast(1)
        private var segFrames = 0
        private var segSum = DoubleArray(ch)
        private val lastSegments = DoubleArray(4)
        private var segments = 0
        val histogram = IntArray(BINS)
        var peak = 0.0
            private set

        /** Adds [frames] frames of [channels]-channel interleaved samples from [data]. */
        fun add(data: FloatArray, frames: Int, channels: Int) {
            if (channels != ch) reset(channels)
            var i = 0
            for (f in 0 until frames) {
                for (c in 0 until ch) {
                    val x = data[i++].toDouble()
                    val a = abs(x)
                    if (a > peak) peak = a
                    val y = filters[c].run(x)
                    segSum[c] += y * y
                }
                if (++segFrames == segment) endSegment()
            }
        }

        private fun reset(channels: Int) {
            ch = channels.coerceAtLeast(1)
            filters = Array(ch) { KFilter(rate) }
            weights = weightsFor(ch)
            segSum = DoubleArray(ch)
            segFrames = 0
        }

        private fun endSegment() {
            var e = 0.0
            for (c in 0 until ch) e += weights[c] * segSum[c] / segFrames
            segSum.fill(0.0)
            segFrames = 0
            lastSegments[segments % 4] = e
            segments++
            if (segments >= 4) {
                val z = lastSegments.average()
                if (z > 0) {
                    val l = -0.691 + 10 * log10(z)
                    if (l >= FLOOR) histogram[((l - FLOOR) / BIN_LU).toInt().coerceIn(0, BINS - 1)]++
                }
            }
        }

        fun result(): Pair<Double, Double>? = integrated(histogram)?.let { it to peak }
    }

    /** Integrated loudness (LUFS) of the blocks in [hist], or null when it is silent or too short. */
    fun integrated(hist: IntArray): Double? {
        var sum = 0.0
        var n = 0L
        for (i in hist.indices) if (hist[i] > 0) { sum += hist[i] * energy(i); n += hist[i] }
        if (n == 0L) return null
        val relative = -0.691 + 10 * log10(sum / n) - 10.0
        var s2 = 0.0
        var n2 = 0L
        for (i in hist.indices) if (hist[i] > 0 && centre(i) >= relative) { s2 += hist[i] * energy(i); n2 += hist[i] }
        if (n2 == 0L) return null
        return -0.691 + 10 * log10(s2 / n2)
    }

    fun gainDb(lufs: Double): Double = REFERENCE_LUFS - lufs

    private val ENERGY_LUT = DoubleArray(BINS) { i -> 10.0.pow((centre(i) + 0.691) / 10.0) }

    private fun centre(i: Int) = FLOOR + (i + 0.5) * BIN_LU
    private fun energy(i: Int) = ENERGY_LUT[i]

    /** BS.1770 channel weights: surrounds count 1.41, the LFE nothing. */
    private fun weightsFor(ch: Int): DoubleArray = when (ch) {
        6 -> doubleArrayOf(1.0, 1.0, 1.0, 0.0, 1.41, 1.41)
        5 -> doubleArrayOf(1.0, 1.0, 1.0, 1.41, 1.41)
        else -> DoubleArray(ch) { 1.0 }
    }

    /** "3:12,4:40" for the counts that aren't zero. */
    fun pack(hist: IntArray): String = buildString {
        hist.forEachIndexed { i, c -> if (c > 0) { if (isNotEmpty()) append(','); append(i).append(':').append(c) } }
    }

    fun unpack(s: String): IntArray {
        val out = IntArray(BINS)
        val n = s.length
        var pos = 0
        while (pos < n) {
            while (pos < n && (s[pos] == ',' || s[pos] == ' ')) pos++
            if (pos >= n) break
            var bin = 0
            var hasBin = false
            while (pos < n && s[pos] in '0'..'9') {
                bin = bin * 10 + (s[pos] - '0')
                hasBin = true
                pos++
            }
            if (pos < n && s[pos] == ':') {
                pos++
                var count = 0
                var hasCount = false
                while (pos < n && s[pos] in '0'..'9') {
                    count = count * 10 + (s[pos] - '0')
                    hasCount = true
                    pos++
                }
                if (hasBin && hasCount && bin in 0 until BINS) out[bin] += count
            }
            while (pos < n && s[pos] != ',') pos++
        }
        return out
    }

    /** The K-weighting filter: the head's high shelf, then the RLB high-pass (coefficients for any rate, as libebur128 works them out). */
    private class KFilter(rate: Int) {
        private val b0: Double
        private val b1: Double
        private val b2: Double
        private val a1: Double
        private val a2: Double
        private val a21: Double
        private val a22: Double
        private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
        private var u1 = 0.0; private var u2 = 0.0; private var v1 = 0.0; private var v2 = 0.0

        init {
            var f0 = 1681.974450955533
            val g = 3.999843853973347
            var q = 0.7071752369554196
            var k = tan(PI * f0 / rate)
            val vh = 10.0.pow(g / 20.0)
            val vb = vh.pow(0.4996667741545416)
            val a0 = 1.0 + k / q + k * k
            b0 = (vh + vb * k / q + k * k) / a0
            b1 = 2.0 * (k * k - vh) / a0
            b2 = (vh - vb * k / q + k * k) / a0
            a1 = 2.0 * (k * k - 1.0) / a0
            a2 = (1.0 - k / q + k * k) / a0
            f0 = 38.13547087602444
            q = 0.5003270373238773
            k = tan(PI * f0 / rate)
            val a20 = 1.0 + k / q + k * k
            a21 = 2.0 * (k * k - 1.0) / a20
            a22 = (1.0 - k / q + k * k) / a20
        }

        fun run(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            val v = y - 2.0 * u1 + u2 - a21 * v1 - a22 * v2
            u2 = u1; u1 = y; v2 = v1; v1 = v
            return v
        }
    }
}
