package com.music.bitchord.jmplayer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A-B repeat and lyric line loop (Phase 3). Holds what is looped, in player
 * time; the playback service's driver seeks back to [Loop.startMs] whenever
 * the song reaches [Loop.endMs]. Here, in the shared UI module, so the lyrics
 * panel can start a line loop; the driver lives in the app.
 */
object JmLoop {
    enum class Kind { AB, LINE }

    /** [mediaId] null means "the song playing when the driver first sees it". */
    data class Loop(val startMs: Long, val endMs: Long, val kind: Kind, val mediaId: String? = null)

    private val _loop = MutableStateFlow<Loop?>(null)
    val loop: StateFlow<Loop?> = _loop.asStateFlow()

    /** A-B repeat's first point, waiting for its second. */
    private val _pendingA = MutableStateFlow<Long?>(null)
    val pendingA: StateFlow<Long?> = _pendingA.asStateFlow()

    /** Shortest loop worth keeping: anything less would stutter. */
    const val MIN_LENGTH_MS = 500L

    /**
     * One press of A-B repeat at [positionMs]: the first sets A, the second
     * sets B and starts looping, the third stops. A B at or before A starts over
     * from that point as the new A.
     */
    fun abPress(positionMs: Long, mediaId: String?) {
        val active = _loop.value
        val a = _pendingA.value
        when {
            active != null -> clear()
            a == null -> _pendingA.value = positionMs
            positionMs >= a + MIN_LENGTH_MS -> {
                _pendingA.value = null
                _loop.value = Loop(a, positionMs, Kind.AB, mediaId)
            }
            else -> _pendingA.value = positionMs
        }
    }

    /** Loops one lyric line, given in player time. */
    fun loopLine(startMs: Long, endMs: Long) {
        if (endMs < startMs + MIN_LENGTH_MS) return
        _pendingA.value = null
        _loop.value = Loop(startMs, endMs, Kind.LINE)
    }

    /** Fills in the song a loop belongs to, once the driver knows it. */
    fun bind(mediaId: String) {
        val current = _loop.value ?: return
        if (current.mediaId == null) _loop.value = current.copy(mediaId = mediaId)
    }

    fun clear() {
        _loop.value = null
        _pendingA.value = null
    }

    /** Whether the line starting at [startMs] (player time) is the one looping. */
    fun isLoopingLine(startMs: Long): Boolean =
        _loop.value?.let { it.kind == Kind.LINE && it.startMs == startMs } == true

    /**
     * What a tap on a synced lyric line does. Tapping the line that is being
     * sung loops it; tapping it again stops the loop; tapping any other line
     * stops a line loop and seeks there, as BitChord always has. Times are
     * lyric times; [offsetMs] turns them into player time.
     *
     * @return true when the tap was taken as a loop toggle and must not seek.
     */
    fun onLineTap(lineStartMs: Long, lineEndMs: Long?, playheadMs: Long, offsetMs: Int): Boolean {
        val start = lineStartMs + offsetMs
        if (isLoopingLine(start)) {
            clear()
            return true
        }
        val end = lineEndMs ?: return false.also { if (_loop.value?.kind == Kind.LINE) clear() }
        val singing = playheadMs in lineStartMs until end
        if (singing) {
            loopLine(start.coerceAtLeast(0L), end + offsetMs)
            return _loop.value != null
        }
        if (_loop.value?.kind == Kind.LINE) clear()
        return false
    }

    /** Where the player should go now, or null to carry on. */
    fun seekTarget(positionMs: Long): Long? {
        val l = _loop.value ?: return null
        return if (positionMs >= l.endMs) l.startMs else null
    }
}
