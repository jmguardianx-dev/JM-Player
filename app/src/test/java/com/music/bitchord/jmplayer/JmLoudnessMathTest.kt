package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin

class JmLoudnessMathTest {
    private fun sine(rate: Int, hz: Double, dbfs: Double, seconds: Int, channels: Int): JmLoudnessMath.Meter {
        val m = JmLoudnessMath.Meter(rate, channels)
        val amp = Math.pow(10.0, dbfs / 20)
        val block = 4096
        val buf = FloatArray(block * channels)
        var n = 0L
        repeat(rate * seconds / block) {
            for (f in 0 until block) {
                val v = (amp * sin(2 * PI * hz * n++ / rate)).toFloat()
                for (c in 0 until channels) buf[f * channels + c] = v
            }
            m.add(buf, block, channels)
        }
        return m
    }

    // EBU Tech 3341: a 1 kHz stereo sine at -23 dBFS reads -23 LUFS (each channel ~ -26 LUFS, summed).
    @Test fun ebuReferenceTone() {
        val (lufs, peak) = sine(48000, 1000.0, -23.0, 20, 2).result()!!
        assertEquals(-23.0, lufs, 0.1)
        assertEquals(-23.0, 20 * log10(peak), 0.05)
        assertEquals(5.0, JmLoudnessMath.gainDb(lufs), 0.1)
    }

    @Test fun sameAt44k() {
        val (lufs, _) = sine(44100, 1000.0, -23.0, 20, 2).result()!!
        assertEquals(-23.0, lufs, 0.1)
    }

    @Test fun silenceHasNoLoudness() {
        assertNull(JmLoudnessMath.Meter(44100, 2).also { it.add(FloatArray(44100 * 2 * 5), 44100 * 5, 2) }.result())
    }

    @Test fun albumFromHistograms() {
        val a = sine(48000, 1000.0, -23.0, 10, 2).histogram
        val b = sine(48000, 1000.0, -13.0, 10, 2).histogram
        val sum = IntArray(JmLoudnessMath.BINS) { a[it] + b[it] }
        // Equal lengths 10 LU apart: the quiet half is gated out by the relative gate (-10 LU under the mean), so ~ -13.
        val album = JmLoudnessMath.integrated(sum)!!
        assertEquals(true, album > -16.5 && album < -12.5)
        val round = JmLoudnessMath.unpack(JmLoudnessMath.pack(sum))
        assertEquals(album, JmLoudnessMath.integrated(round)!!, 1e-9)
    }
}
