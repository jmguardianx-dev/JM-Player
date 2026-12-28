package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class JmSkipFadeTest {
    @Test fun lengthFollowsHowFastTheListenerSkipsAndWhatIsLeft() {
        assertEquals(2_000L, JmSkipFade.length(null, 60_000L))
        assertEquals(2_000L, JmSkipFade.length(5_000L, null))
        assertEquals(400L, JmSkipFade.length(700L, 60_000L))
        assertEquals(900L, JmSkipFade.length(null, 900L))
        assertEquals(1L, JmSkipFade.length(null, -20L))
    }

    @Test fun gainsRunFromTheOldSongToTheNewAndNeverPassFullLevel() {
        assertEquals(0f, JmSkipFade.gains(0f, 1f).first, 0.001f)
        assertEquals(1f, JmSkipFade.gains(0f, 1f).second, 0.001f)
        assertEquals(1f to 0f, JmSkipFade.gains(1f, 1f))
        assertEquals(1f to 0f, JmSkipFade.gains(3f, 1f))
        // A tail that was already part way down carries on from there.
        assertEquals(0.6f, JmSkipFade.gains(0f, 0.6f).second, 0.001f)
        var last = 1f
        for (i in 0..100) {
            val (rise, fall) = JmSkipFade.gains(i / 100f, 1f)
            assertTrue(rise + fall <= 1.0001f)
            assertTrue(fall <= last + 0.0001f)
            last = fall
        }
    }

    /** [seconds] of a tone at [db] for each part. */
    private fun levels(startSec: Double, vararg parts: Pair<Double, Double>): Map<Int, Double> {
        val rate = 8_000
        val samples = parts.flatMap { (seconds, db) ->
            val gain = Math.pow(10.0, db / 20)
            List((seconds * rate).toInt()) { (gain * sin(2 * PI * 440 * it / rate)).toFloat() }
        }.toFloatArray()
        val meter = JmSoundEdges.Meter()
        // In uneven chunks, as a decoder hands them over.
        var at = 0
        while (at < samples.size) {
            val end = minOf(at + 1_153, samples.size)
            meter.add(samples.copyOfRange(at, end), startSec + at.toDouble() / rate, rate)
            at = end
        }
        return meter.levels()
    }

    @Test fun silenceAtBothEndsIsLeftOut() {
        val e = JmSoundEdges.edges(levels(0.0, 2.0 to -120.0, 13.0 to -10.0), levels(170.0, 24.0 to -10.0, 6.0 to -120.0), 200_000L)!!
        assertEquals(1_920.0, e.startMs.toDouble(), 60.0)
        assertEquals(194_000.0, e.endMs.toDouble(), 60.0)
    }

    @Test fun aFadedTailEndsWhereItCanStillBeHeard() {
        // Loud, then 5 s hardly there, then silence.
        val e = JmSoundEdges.edges(levels(0.0, 15.0 to -10.0), levels(170.0, 20.0 to -10.0, 5.0 to -50.0, 5.0 to -120.0), 200_000L)!!
        assertEquals(0L, e.startMs)
        assertEquals(190_000.0, e.endMs.toDouble(), 60.0)
    }

    @Test fun aSongWithNoSilenceKeepsItsOwnEnds() {
        val loud = JmSoundEdges.edges(levels(0.0, 15.0 to -10.0), levels(170.0, 30.0 to -12.0), 200_000L)!!
        assertEquals(0L, loud.startMs)
        assertEquals(200_000.0, loud.endMs.toDouble(), 60.0)
        assertNull(JmSoundEdges.edges(emptyMap(), emptyMap(), 200_000L))
        assertNull(JmSoundEdges.edges(levels(0.0, 1.0 to -120.0), levels(199.0, 1.0 to -120.0), 200_000L))
    }
}
