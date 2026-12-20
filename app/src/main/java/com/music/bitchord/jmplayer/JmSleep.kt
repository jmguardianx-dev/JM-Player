package com.music.bitchord.jmplayer

import androidx.media3.common.C
import androidx.media3.common.Player
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.SleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Sleep timer, Musicolet-style (Phase 3): BitChord's timer already stops after
 * a set time or after this song. This adds "after N songs": it counts songs
 * as they finish and hands the last one to BitChord's "after this song", so
 * the crossfade's fade-out and the pause at its end work as they always have.
 *
 * With crossfade and Automix off, BitChord's "after this song" stops dead at
 * the end; [attach] fades the last [FADE_MS] out instead.
 */
object JmSleep {
    const val MAX_SONGS = 99
    const val FADE_MS = 8_000L

    private val _songsLeft = MutableStateFlow(0)
    /** Songs still to finish, counting the one playing; 0 or 1 means no count is running. */
    val songsLeft: StateFlow<Int> = _songsLeft.asStateFlow()

    /** Stop after [count] songs, the one playing included. */
    fun startSongs(count: Int) {
        val n = count.coerceIn(1, MAX_SONGS)
        if (n == 1) {
            SleepTimer.startAfterTrack()
        } else {
            // Counted here; BitChord's own "after this song" takes over for the last one.
            SleepTimer.cancel()
            _songsLeft.value = n
        }
    }

    /** Any change to BitChord's timer ends a song count. */
    fun reset() {
        _songsLeft.value = 0
    }

    /** A song finished and the queue moved on by itself. */
    fun onSongEnded() {
        val left = _songsLeft.value
        if (left <= 1) return
        if (left - 1 <= 1) {
            SleepTimer.startAfterTrack()
        } else {
            _songsLeft.value = left - 1
        }
    }

    private var job: Job? = null

    /** Fades the last song out when crossfade won't. Runs in the playback service. */
    fun attach(scope: CoroutineScope, player: () -> Player?) {
        job?.cancel()
        job = scope.launch {
            SleepTimer.afterTrack.collect { armed ->
                if (!armed) return@collect
                var faded: Player? = null
                try {
                    while (SleepTimer.afterTrack.value) {
                        val p = player()
                        val ownFade = AppSettings.sleepTimerFadeOut.value &&
                            AppSettings.crossfadeSeconds.value <= 0 &&
                            !AppSettings.smartFadeEnabled.value
                        var waitMs = 1_000L
                        if (p != null && ownFade) {
                            val duration = p.duration
                            if (duration != C.TIME_UNSET && duration > 0) {
                                val remaining = duration - p.currentPosition
                                val volume = fadeVolume(remaining)
                                if (volume < 1f || faded != null) {
                                    p.volume = volume
                                    faded = p
                                    waitMs = 100L
                                } else if (p.isPlaying) {
                                    waitMs = (remaining - FADE_MS).coerceIn(100L, 5_000L)
                                }
                            }
                        }
                        delay(waitMs)
                    }
                } finally {
                    faded?.volume = 1f
                }
            }
        }
    }

    fun detach() {
        job?.cancel()
        job = null
    }

    internal fun fadeVolume(remainingMs: Long): Float =
        SleepTimer.calculateFadeVolume(remainingMs, FADE_MS, true)
}
