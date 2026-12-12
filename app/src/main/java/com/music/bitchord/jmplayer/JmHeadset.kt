package com.music.bitchord.jmplayer

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Headset button controls, Musicolet-style (Phase 3), for wired and Bluetooth
 * headsets and car buttons that send play/pause. Presses close together are
 * counted, then the action for that count runs:
 *
 * 1 press play or pause, 2 next song, 3 previous song, 4 or more fast-forward
 * (each press past the third skips ahead again). Holding the button down
 * fast-forwards too. Each count's action can be changed in Settings.
 *
 * Next and previous buttons on a headset or car keep working as before; only
 * the play/pause button is counted.
 */
object JmHeadset {
    enum class Action { PLAY_PAUSE, NEXT, PREVIOUS, FAST_FORWARD, REWIND, NOTHING }

    /** Press counts with their own setting: 1, 2, 3 and "4 or more". */
    const val COUNTS = 4
    private val DEFAULTS = listOf(Action.PLAY_PAUSE, Action.NEXT, Action.PREVIOUS, Action.FAST_FORWARD)

    /** How long after a press to wait for another before acting. */
    const val WINDOW_MS = 450L
    const val SKIP_MS = 10_000L
    /** Seek per held-down key repeat (~20 a second, so about 20x speed). */
    const val HOLD_STEP_MS = 1_000L

    private lateinit var prefs: SharedPreferences
    private val _actions = MutableStateFlow(DEFAULTS)
    /** Action for 1, 2, 3 and 4+ presses. */
    val actions: StateFlow<List<Action>> = _actions.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("jm_headset", Context.MODE_PRIVATE)
        _actions.value = (1..COUNTS).map { n ->
            prefs.getString(n.toString(), null)?.let { runCatching { Action.valueOf(it) }.getOrNull() } ?: DEFAULTS[n - 1]
        }
    }

    fun set(count: Int, action: Action) {
        if (count !in 1..COUNTS) return
        _actions.value = _actions.value.toMutableList().also { it[count - 1] = action }
        if (::prefs.isInitialized) prefs.edit().putString(count.toString(), action.name).apply()
    }

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var presses = 0
    private var target: Player? = null
    private val flush = Runnable {
        val count = presses
        presses = 0
        target?.let { if (count in 1 until COUNTS) perform(it, actionFor(count)) }
    }

    internal fun actionFor(count: Int): Action = _actions.value[(count.coerceIn(1, COUNTS)) - 1]

    /**
     * Called from the media session for every media button press. Returns
     * true when it took the press, false to leave it to Media3.
     */
    fun handle(intent: Intent, player: Player): Boolean {
        if (!JmOffline.ENABLED) return false
        val event = keyEvent(intent) ?: return false
        if (event.keyCode !in COUNTED_KEYS) return false
        target = player
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount > 0) {
                // Held down: fast-forward for as long as it's held.
                handler.removeCallbacks(flush)
                presses = 0
                seekBy(player, HOLD_STEP_MS)
            } else {
                presses++
                handler.removeCallbacks(flush)
                if (presses >= COUNTS) {
                    // Four or more: act on each press so it keeps going while pressing continues.
                    perform(player, actionFor(COUNTS))
                    handler.postDelayed({ presses = 0 }, WINDOW_MS)
                } else {
                    handler.postDelayed(flush, WINDOW_MS)
                }
            }
        }
        return true
    }

    private fun perform(player: Player, action: Action) {
        when (action) {
            Action.PLAY_PAUSE -> if (player.isPlaying) player.pause() else {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
            Action.NEXT -> if (player.hasNextMediaItem()) player.seekToNextMediaItem()
            Action.PREVIOUS -> player.seekToPrevious()
            Action.FAST_FORWARD -> seekBy(player, SKIP_MS)
            Action.REWIND -> seekBy(player, -SKIP_MS)
            Action.NOTHING -> Unit
        }
    }

    private fun seekBy(player: Player, deltaMs: Long) {
        val duration = player.duration
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        player.seekTo(if (duration > 0) target.coerceAtMost(duration - 500L).coerceAtLeast(0L) else target)
    }

    @Suppress("DEPRECATION")
    private fun keyEvent(intent: Intent): KeyEvent? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }

    private val COUNTED_KEYS = setOf(
        KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
    )
}
