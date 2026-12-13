package com.music.bitchord.jmplayer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The sums behind the sound quality check, with nothing Android in them so
 * they can be tested on their own.
 *
 * A lossy encoder (MP3, AAC) throws away everything above a cut-off that
 * depends on its bitrate: about 16 kHz at 128 kbps, 19 to 20 kHz at 320 kbps.
 * Decoding that file and saving it as FLAC doesn't bring the top back, so the
 * spectrum of a "fake" FLAC falls off a cliff where real recordings fade out
 * gradually. The same test finds hi-res files made from CD-quality ones: no
 * sound at all above 22 kHz in a file that has room for 48 kHz or more.
 */
object JmQualityMath {
    /** Width of one spectrum band kept for the cut-off search and the chart. */
    const val BAND_HZ = 100

    /** How deep the cliff must be, in dB, over about half a kHz. */
    private const val CLIFF_DB = 20.0

    enum class Verdict {
        /** Sound reaches the top of the range: no sign of a lossy source. */
        GENUINE,
        /** A cliff well below 20 kHz: made from an MP3 or AAC file. */
        LOSSY,
        /** A cliff at 19.5 to 20.5 kHz: a 320 kbps source, or a master cut there on purpose. */
        MAYBE_LOSSY,
        /** A hi-res file with nothing above CD range: made from a CD-quality file. */
        UPSAMPLED,
        /** A lossy file whose sound is cut lower than its bitrate would cut it. */
        WRONG_BITRATE,
        /** Too quiet or too short to tell. */
        UNKNOWN,
    }

    /** FFT size for [rate]: about 11 Hz per bin at any rate. */
    fun fftSize(rate: Int): Int = when {
        rate <= 48_000 -> 4096
        rate <= 96_000 -> 8192
        else -> 16384
    }

    /** In-place radix-2 FFT. [re] and [im] are the same power-of-two length. */
    fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until len / 2) {
                    val a = i + k; val b = a + len / 2
                    val xr = re[b] * cr - im[b] * ci
                    val xi = re[b] * ci + im[b] * cr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr; cr = nr
                }
                i += len
            }
            len = len shl 1
        }
    }

    /** Averages the power spectrum of Hann-windowed frames of one channel (or a mix). */
    class Spectrum(val n: Int) {
        private val window = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / (n - 1)) }
        private val norm = window.sum().let { 4.0 / (it * it) }
        private val power = DoubleArray(n / 2 + 1)
        private val re = DoubleArray(n)
        private val im = DoubleArray(n)
        var frames = 0
            private set

        /** Adds the frames in [samples], half-overlapped, skipping near-silent ones. */
        fun add(samples: FloatArray, count: Int = samples.size) {
            var start = 0
            while (start + n <= count) {
                addFrame(samples, start)
                start += n / 2
            }
        }

        /** One frame at [offset], or false when it is too quiet to say anything. */
        fun addFrame(samples: FloatArray, offset: Int): Boolean {
            var energy = 0.0
            for (i in 0 until n) { val s = samples[offset + i].toDouble(); energy += s * s }
            if (energy / n < 1e-8) return false // quieter than -80 dBFS
            for (i in 0 until n) { re[i] = samples[offset + i] * window[i]; im[i] = 0.0 }
            fft(re, im)
            for (k in power.indices) power[k] += (re[k] * re[k] + im[k] * im[k]) * norm
            frames++
            return true
        }

        /** Power per [bandHz] band from 0 Hz to half of [rate], in dBFS. */
        fun bands(rate: Int, bandHz: Int = BAND_HZ): DoubleArray {
            val nyquist = rate / 2
            val count = nyquist / bandHz
            val binHz = rate.toDouble() / n
            return DoubleArray(count) { b ->
                val from = (b * bandHz / binHz).toInt().coerceAtLeast(1)
                val to = (((b + 1) * bandHz / binHz).toInt()).coerceAtMost(power.size - 1).coerceAtLeast(from)
                var sum = 0.0
                for (k in from..to) sum += power[k]
                val mean = sum / (to - from + 1) / max(frames, 1)
                (10 * log10(mean + 1e-16)).coerceIn(-160.0, 0.0)
            }
        }

        /** One frame's spectrum in dB per bin, for the spectrogram. Resets nothing. */
        fun frameDb(samples: FloatArray, offset: Int, out: FloatArray) {
            for (i in 0 until n) { re[i] = samples[offset + i] * window[i]; im[i] = 0.0 }
            fft(re, im)
            for (k in out.indices) out[k] = (10 * log10((re[k] * re[k] + im[k] * im[k]) * norm + 1e-16)).toFloat()
        }
    }

    /**
     * Where the sound stops: the frequency, from 10 kHz up, with the deepest
     * drop over half a kHz, if it is at least [CLIFF_DB] deep and nothing above
     * it comes back. Null when the sound fades out naturally.
     */
    fun cutoff(db: DoubleArray, bandHz: Int = BAND_HZ): Int? {
        val last = db.size - 1
        val start = 10_000 / bandHz
        var best = 0.0
        var at = -1
        for (i in start..last - 3) {
            val below = mean(db, i - 6, i - 2)
            val above = mean(db, i + 1, min(i + 5, last))
            val drop = below - above
            if (drop > best) { best = drop; at = i }
        }
        if (at < 0 || best < CLIFF_DB) return null
        val below = mean(db, at - 6, at - 2)
        // The rest of the range has to stay down too, or it's a dip, not a cut.
        val tail = mean(db, at + 1, last)
        if (tail > below - CLIFF_DB * 0.75) return null
        return at * bandHz
    }

    /**
     * What the cut-off says about the file. [lossless] is the file's own format;
     * [kbps] its bitrate, for lossy files.
     */
    fun verdict(cutoffHz: Int?, rate: Int, lossless: Boolean, kbps: Int?, frames: Int): Verdict {
        if (frames < 6) return Verdict.UNKNOWN
        if (!lossless) {
            val est = estimateKbps(cutoffHz) ?: return Verdict.GENUINE
            return if (kbps != null && kbps >= 224 && est <= 160) Verdict.WRONG_BITRATE else Verdict.GENUINE
        }
        return when {
            cutoffHz == null -> Verdict.GENUINE
            cutoffHz <= 19_500 -> Verdict.LOSSY
            cutoffHz <= 20_500 -> Verdict.MAYBE_LOSSY
            rate >= 88_200 && cutoffHz <= 24_500 -> Verdict.UPSAMPLED
            else -> Verdict.GENUINE
        }
    }

    /** The MP3 bitrate whose usual cut-off is [cutoffHz]; null when nothing was cut. */
    fun estimateKbps(cutoffHz: Int?): Int? = when {
        cutoffHz == null -> null
        cutoffHz <= 11_500 -> 64
        cutoffHz <= 14_000 -> 96
        cutoffHz <= 15_600 -> 128
        cutoffHz <= 16_600 -> 160
        cutoffHz <= 17_600 -> 192
        cutoffHz <= 19_200 -> 256
        cutoffHz <= 20_600 -> 320
        else -> null
    }

    private fun mean(a: DoubleArray, from: Int, to: Int): Double {
        val f = from.coerceAtLeast(0)
        val t = to.coerceAtMost(a.size - 1)
        if (t < f) return a[f.coerceAtMost(a.size - 1)]
        var s = 0.0
        for (i in f..t) s += a[i]
        return s / (t - f + 1)
    }
}
