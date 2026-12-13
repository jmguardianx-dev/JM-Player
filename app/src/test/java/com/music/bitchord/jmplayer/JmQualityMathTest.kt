package com.music.bitchord.jmplayer

import com.music.bitchord.jmplayer.JmQualityMath.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt
import kotlin.random.Random

class JmQualityMathTest {
    /** Noise frames shaped to fall gently with frequency, cut at [limitHz], over a faint floor like dither. */
    private fun bands(rate: Int, limitHz: Int, frames: Int = 24): Pair<DoubleArray, Int> {
        val n = JmQualityMath.fftSize(rate)
        val rnd = Random(7)
        val spec = JmQualityMath.Spectrum(n)
        repeat(frames) {
            val re = DoubleArray(n) { rnd.nextDouble(-1.0, 1.0) }
            val im = DoubleArray(n)
            JmQualityMath.fft(re, im)
            for (k in 0 until n) {
                val bin = if (k <= n / 2) k else n - k
                val hz = bin * rate.toDouble() / n
                val gain = if (hz > limitHz || bin == 0) 0.0 else 1.0 / sqrt(1.0 + hz / 1000.0)
                re[k] *= gain; im[k] *= gain
            }
            // Inverse FFT by conjugation.
            for (k in 0 until n) im[k] = -im[k]
            JmQualityMath.fft(re, im)
            val frame = FloatArray(n) { (re[it] / n * 0.5 + rnd.nextDouble(-3e-6, 3e-6)).toFloat() }
            spec.addFrame(frame, 0)
        }
        return spec.bands(rate) to spec.frames
    }

    @Test
    fun fullRangeIsGenuine() {
        val (db, frames) = bands(44_100, 30_000)
        assertNull(JmQualityMath.cutoff(db))
        assertEquals(Verdict.GENUINE, JmQualityMath.verdict(null, 44_100, true, null, frames))
    }

    @Test
    fun mp3CutoffIsFound() {
        val (db, frames) = bands(44_100, 16_000)
        val cut = JmQualityMath.cutoff(db)
        assertNotNull(cut)
        assertTrue("cut at $cut", cut!! in 15_400..16_400)
        assertEquals(Verdict.LOSSY, JmQualityMath.verdict(cut, 44_100, true, null, frames))
    }

    @Test
    fun cut320IsOnlyMaybe() {
        val (db, frames) = bands(44_100, 20_000)
        val cut = JmQualityMath.cutoff(db)
        assertEquals(Verdict.MAYBE_LOSSY, JmQualityMath.verdict(cut, 44_100, true, null, frames))
    }

    @Test
    fun upsampledHiResIsFound() {
        val (db, frames) = bands(96_000, 21_800, frames = 12)
        val cut = JmQualityMath.cutoff(db)
        assertEquals(Verdict.UPSAMPLED, JmQualityMath.verdict(cut, 96_000, true, null, frames))
    }

    @Test
    fun realHiResIsGenuine() {
        val (db, frames) = bands(96_000, 60_000, frames = 12)
        assertEquals(Verdict.GENUINE, JmQualityMath.verdict(JmQualityMath.cutoff(db), 96_000, true, null, frames))
    }

    @Test
    fun lossyFileWithTooLowCutoff() {
        assertEquals(Verdict.WRONG_BITRATE, JmQualityMath.verdict(16_000, 44_100, false, 320, 20))
        assertEquals(Verdict.GENUINE, JmQualityMath.verdict(16_000, 44_100, false, 128, 20))
        assertEquals(Verdict.UNKNOWN, JmQualityMath.verdict(null, 44_100, true, null, 2))
    }
}
