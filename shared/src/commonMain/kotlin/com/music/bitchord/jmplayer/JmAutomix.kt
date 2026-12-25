package com.music.bitchord.jmplayer

import com.music.bitchord.playback.smart.TrackAnalysis
import kotlin.math.max
import kotlin.math.min

/**
 * Three small Automix rules taken from BitChord 1.12, put in front of the
 * planner JM Player already has (its own mixing is not changed):
 *
 * - a mix belongs in the last quarter of the outgoing song, so an "ending"
 *   the analysis found before that is a quiet passage and is ignored;
 * - a song's sound starts and ends where it is within [SILENCE_DB] of its
 *   loudest, so soft intros and fade-outs count as music;
 * - two songs in a row from one album are left alone ([sameAlbum]).
 */
object JmAutomix {
    private val JOINERS = Regex("""\s*(?:[,;/&]|\b(?:feat|ft|featuring|with|and|x)\b\.?)\s*""", RegexOption.IGNORE_CASE)

    private fun names(artist: String?): Set<String> =
        artist.orEmpty().lowercase().split(JOINERS).map { it.trim(' ', '(', ')') }.filter { it.isNotEmpty() }.toSet()

    const val LAST_PART_SHARE = 0.75

    /** Quieter than the loudest moment by this much is silence. */
    private const val SILENCE_DB = 45.0

    /** A level curve this near the song's edge covers that edge. */
    private const val EDGE_SEC = 0.25

    /** A long silent tail doesn't push the mix past the sound: this much of it is always left. */
    private const val TAIL_ROOM_SEC = 10.0

    /** JM Player's own window: a mix stays in the last this much of the outgoing song's sound. */
    private const val WINDOW_SEC = 30.0

    /** An exit needs this much of the window before it, or there is no time to fade. */
    private const val EXIT_ROOM_SEC = 6.0

    /** Where the last quarter starts in a song of [duration] whose sound ends at [contentEnd] (0 when unknown). */
    fun lastPart(duration: Double, contentEnd: Double): Double {
        if (duration <= 0) return 0.0
        return min(LAST_PART_SHARE * duration, max(0.0, soundLength(duration, contentEnd) - TAIL_ROOM_SEC))
    }

    /** The earliest second a mix may start: in the last quarter, and in the last [WINDOW_SEC]. */
    fun earliestMix(duration: Double, contentEnd: Double): Double =
        max(lastPart(duration, contentEnd), soundLength(duration, contentEnd) - WINDOW_SEC)

    private fun soundLength(duration: Double, contentEnd: Double): Double =
        if (contentEnd > 0) min(contentEnd, duration) else duration

    /** [a] as the song being left: its real sound end, and no exit that leaves no time to mix. */
    fun outgoing(a: TrackAnalysis, duration: Double): TrackAnalysis {
        if (!a.isUsable || duration <= 0) return a
        val end = max(a.contentEndTime, soundEnd(a, duration) ?: 0.0).coerceAtMost(duration)
        val earliest = earliestMix(duration, end) + EXIT_ROOM_SEC
        return a.copy(
            contentEndTime = end,
            outroStartTime = a.outroStartTime.takeIf { it >= earliest } ?: 0.0,
            mixOutTime = a.mixOutTime.takeIf { it >= earliest } ?: 0.0,
            mixOutCandidates = a.mixOutCandidates.filter { it.time >= earliest },
        )
    }

    /** [a] as the song coming in: its soft intro is part of the song. */
    fun incoming(a: TrackAnalysis): TrackAnalysis {
        if (!a.isUsable) return a
        val start = soundStart(a) ?: return a
        return a.copy(audibleStartTime = min(start, a.audibleStartTime?.takeIf { it >= 0 } ?: start))
    }

    /** The first moment within [SILENCE_DB] of the song's loudest, or null when its opening wasn't measured. */
    internal fun soundStart(a: TrackAnalysis): Double? {
        val floor = silenceFloor(a) ?: return null
        val head = a.levelWindows.firstOrNull { it.startTime <= EDGE_SEC } ?: return null
        val first = head.values.indexOfFirst { it > 0f && it >= floor }
        return if (first < 0) null else head.startTime + first / head.frameRate
    }

    /** The last such moment, or null when the song's ending wasn't measured. */
    internal fun soundEnd(a: TrackAnalysis, duration: Double): Double? {
        val floor = silenceFloor(a) ?: return null
        val tail = a.levelWindows.lastOrNull { it.endTime >= duration - EDGE_SEC } ?: return null
        val last = tail.values.indexOfLast { it > 0f && it >= floor }
        return if (last < 0) null else min(duration, tail.startTime + (last + 1) / tail.frameRate)
    }

    /** Levels are stored with 60 dB spread over 0..1. */
    private fun silenceFloor(a: TrackAnalysis): Double? {
        val peak = a.levelWindows.maxOfOrNull { w -> w.values.maxOrNull()?.toDouble() ?: 0.0 } ?: return null
        return if (peak <= 0) null else peak - SILENCE_DB / 60.0
    }

    /**
     * Whether two songs are from one album: same album name and an artist in
     * common, so a guest on one song doesn't split the album, and two "Greatest
     * Hits" by different people stay apart.
     */
    fun sameAlbum(albumA: String?, artistA: String?, albumB: String?, artistB: String?): Boolean {
        val a = albumA?.trim().orEmpty()
        if (a.isEmpty() || !a.equals(albumB?.trim(), ignoreCase = true)) return false
        val one = names(artistA)
        val two = names(artistB)
        return one == two || one.any { it in two }
    }
}
