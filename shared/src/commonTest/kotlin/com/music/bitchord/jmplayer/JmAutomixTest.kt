package com.music.bitchord.jmplayer

import com.music.bitchord.playback.smart.CrossfadeMode
import com.music.bitchord.playback.smart.CurveWindow
import com.music.bitchord.playback.smart.EnergySample
import com.music.bitchord.playback.smart.MixCandidate
import com.music.bitchord.playback.smart.TrackAnalysis
import com.music.bitchord.playback.smart.TransitionTrackInfo
import com.music.bitchord.playback.smart.planTransition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class JmAutomixTest {
    private fun level(db: Double) = ((db + 60) / 60).toFloat()

    private fun song(
        duration: Double = 240.0, outro: Double = 0.0, exits: List<MixCandidate> = emptyList(),
        audibleStart: Double = 4.0, contentEnd: Double = duration - 8, windows: List<CurveWindow> = emptyList(),
    ): TrackAnalysis {
        val beat = 0.5
        val downbeats = generateSequence(0.5) { it + 4 * beat }.takeWhile { it < duration - 1 }.toList()
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY, trackId = "s", duration = duration, bpm = 120.0, beatInterval = beat,
            beatConfidence = 0.9, downbeats = downbeats,
            phraseBoundaries = downbeats.filterIndexed { i, _ -> i % 8 == 0 }, firstBeat = 0.5, key = "C major", keyConfidence = 0.9,
            audibleStartTime = audibleStart, contentEndTime = contentEnd, outroStartTime = outro, mixInTime = 8.5,
            mixOutCandidates = exits, energyCurve = (0 until (duration * 2).toInt()).map { EnergySample(it / 2.0, 1.0) },
            levelWindows = windows,
        )
    }

    /** A soft first 3 s after 1 s of silence, and a tail that fades until 2 s before the end. */
    private val edges = listOf(
        CurveWindow(0.0, 10.0, FloatArray(200) { if (it < 10) 0f else if (it < 40) level(-45.0) else level(-10.0) }),
        CurveWindow(220.0, 10.0, FloatArray(200) { if (it < 100) level(-10.0) else if (it < 180) level(-50.0) else level(-59.0) }),
    )

    @Test fun softIntroIsPartOfTheSongAndTheMixEndsWhileItCanBeHeard() {
        val a = song(windows = edges)
        assertEquals(1.0, JmAutomix.incoming(a).audibleStartTime!!, 0.001)
        assertEquals(230.0, JmAutomix.outgoing(a, 240.0).contentEndTime, 0.001)
        val p = planTransition(
            analysis = JmAutomix.outgoing(a, 240.0), nextAnalysis = JmAutomix.incoming(song().copy(trackId = "n")),
            currentTrack = TransitionTrackInfo("s", 240_000), nextTrack = TransitionTrackInfo("n", 240_000),
            currentTime = 1.0, duration = 240.0, mode = CrossfadeMode.SMART, advanced = true, mixWindow = true,
        )
        assertTrue(p.transitionEnd <= 230.01, "ends at ${p.transitionEnd}")
    }

    @Test fun aQuietEndingIsCutByTwelveSecondsAtMost() {
        assertEquals(228.0, JmAutomix.fadeEnd(200.0, 240.0)!!, 0.001)
        assertEquals(239.0, JmAutomix.fadeEnd(239.0, 240.0)!!, 0.001)
        assertEquals(236.0, JmAutomix.fadeEnd(null, 236.0)!!, 0.001)
        assertNull(JmAutomix.fadeEnd(null, null))
    }

    @Test fun aSongWithoutABeatStillFadesWithItsSound() {
        assertEquals(230.0, JmAutomix.outgoing(song(windows = edges).copy(bpm = 0.0), 240.0).contentEndTime, 0.001)
    }

    @Test fun theMeasuredEndWinsOverTheAnalysis() {
        val a = song(audibleStart = 0.2, contentEnd = 239.5, windows = edges)
        assertEquals(0.2, JmAutomix.incoming(a).audibleStartTime!!, 0.001)
        assertEquals(230.0, JmAutomix.outgoing(a, 240.0).contentEndTime, 0.001)
    }

    @Test fun withoutLevelsTheAnalysisStands() {
        val a = song()
        assertSame(a, JmAutomix.incoming(a))
        assertNull(JmAutomix.soundEnd(a, 240.0))
        assertEquals(232.0, JmAutomix.outgoing(a, 240.0).contentEndTime, 0.001)
        val none = TrackAnalysis()
        assertSame(none, JmAutomix.outgoing(none, 240.0))
    }

    @Test fun midSongExitsAreIgnored() {
        val a = JmAutomix.outgoing(song(outro = 100.0, exits = listOf(MixCandidate(110.0, 1.0, "energy_cliff"), MixCandidate(220.0, 0.8, "outro_start"))), 240.0)
        assertEquals(0.0, a.outroStartTime)
        assertEquals(listOf(220.0), a.mixOutCandidates.map { it.time })
    }

    @Test fun silentTailKeepsTheMixInsideTheSound() {
        assertEquals(180.0, JmAutomix.lastPart(240.0, 235.0), 0.001)
        assertEquals(130.0, JmAutomix.lastPart(240.0, 140.0), 0.001)
        assertEquals(205.0, JmAutomix.earliestMix(240.0, 235.0), 0.001)
        assertEquals(130.0, JmAutomix.earliestMix(240.0, 140.0), 0.001)
        assertEquals(210.0, JmAutomix.earliestMix(240.0, 0.0), 0.001)
        assertEquals(45.0, JmAutomix.earliestMix(60.0, 0.0), 0.001)
        assertEquals(0.0, JmAutomix.earliestMix(0.0, 0.0), 0.001)
    }

    @Test fun everyMixStartsInTheLastQuarterAndStillHappens() {
        for (duration in listOf(60.0, 90.0, 180.0, 240.0, 420.0)) for (share in listOf(0.0, 0.3, 0.5, 0.7, 0.9)) {
            val a = JmAutomix.outgoing(song(duration, outro = share * duration, exits = if (share > 0) listOf(MixCandidate(share * duration, 1.0, "energy_cliff")) else emptyList()), duration)
            val p = planTransition(
                analysis = a, nextAnalysis = JmAutomix.incoming(song().copy(trackId = "n")),
                currentTrack = TransitionTrackInfo("s", (duration * 1000).toLong()), nextTrack = TransitionTrackInfo("n", 240_000),
                currentTime = 1.0, duration = duration, mode = CrossfadeMode.SMART, advanced = true, mixWindow = true,
            )
            val what = "$duration s, exit at $share: ${p.transitionStart}..${p.transitionEnd} ${p.reason}"
            assertFalse(p.blocked, what)
            assertTrue(p.transitionStart >= JmAutomix.earliestMix(duration, a.contentEndTime) - 0.01, what)
            assertTrue(p.transitionEnd <= duration + 0.01 && p.fadeMs > 1000, what)
        }
    }

    @Test fun sameAlbumNeedsTheAlbumAndAnArtistInCommon() {
        assertTrue(JmAutomix.sameAlbum("Abbey Road", "The Beatles", "abbey road ", "The Beatles"))
        assertTrue(JmAutomix.sameAlbum("Damn", "Kendrick Lamar", "Damn", "Kendrick Lamar feat. Rihanna"))
        assertTrue(JmAutomix.sameAlbum("X", "A & B", "X", "B, C"))
        assertFalse(JmAutomix.sameAlbum("Greatest Hits", "Queen", "Greatest Hits", "ABBA"))
        assertFalse(JmAutomix.sameAlbum("", "Queen", "", "Queen"))
        assertFalse(JmAutomix.sameAlbum(null, "Queen", null, "Queen"))
        assertFalse(JmAutomix.sameAlbum("One", "Queen", "Two", "Queen"))
    }
}
