package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.playback.crossfadeHeadroom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The short fade when the listener changes song themselves: Next, Previous or
 * a tap in the queue. On top of Crossfade or Automix, with its own switch.
 *
 * Only the numbers live here; [com.music.bitchord.playback.CrossfadeController]
 * runs it across its two players. The song being left stays on the player it
 * is on, so nothing breaks in its sound, and the session moves to the other
 * player before the skip is carried out there.
 */
object JmSkipFade {
    private const val PREFS = "jm_skip_fade"
    private const val KEY = "on"

    const val FADE_MS = 2_000L

    /** Skipping through songs: the next press came this soon after the last. */
    const val QUICK_FADE_MS = 400L
    const val QUICK_WITHIN_MS = 2_000L

    /** The old song waits at its own level this long for the new one to load, then fades anyway. */
    const val WAIT_MS = 1_500L

    /** Less than this left of the old song is not worth a fade. */
    const val MIN_LEFT_MS = 300L

    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on.asStateFlow()

    fun init(context: Context) {
        _on.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
    }

    fun set(context: Context, value: Boolean) {
        _on.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }

    /** How long to fade: [leftMs] is what is left to hear of the old song, null when unknown. */
    fun length(sinceLastSkipMs: Long?, leftMs: Long?): Long {
        val wanted = if (sinceLastSkipMs != null && sinceLastSkipMs < QUICK_WITHIN_MS) QUICK_FADE_MS else FADE_MS
        return if (leftMs == null) wanted else minOf(wanted, leftMs).coerceAtLeast(1L)
    }

    /**
     * The new and the old song's volume at [progress] (0..1), the old one
     * starting from [from]. Equal power, turned down together where the two
     * would add up to more than one song at full level.
     */
    fun gains(progress: Float, from: Float): Pair<Float, Float> {
        val at = progress.coerceIn(0f, 1f) * PI.toFloat() / 2f
        val rise = sin(at)
        val fall = if (progress >= 1f) 0f else from * cos(at)
        val trim = crossfadeHeadroom(rise, fall)
        return rise * trim to fall * trim
    }
}
