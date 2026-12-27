package com.music.bitchord.ui.lockscreen

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.music.bitchord.data.settings.AppSettings

/**
 * When the lock screen player comes up, driven by the playback service's
 * screen receiver.
 *
 * Android has no API for replacing the keyguard, so the player is an activity
 * that stands *over* it ([LockScreenActivity], `showWhenLocked`): the system
 * lock screen is still there underneath, still holding the PIN, the pattern and
 * the fingerprint, and swiping the player away hands over to it.
 *
 * Started on screen-off rather than screen-on so the player is already drawn
 * by the time the screen lights up, with no frame of the system lock screen
 * first. Screen-on covers the cases screen-off missed: a keyguard that locks a
 * few seconds after the screen goes dark, or a start the system deferred.
 */
internal object LockScreenController {

    /** The player is on screen. */
    @Volatile
    var isVisible: Boolean = false

    /**
     * The listener swiped the player away to the system lock screen and has
     * not unlocked since. Holds it down for the rest of this lock, so waking
     * the screen again doesn't put back what they just put away.
     */
    @Volatile
    var dismissedWhileLocked: Boolean = false

    /** The lock screen player's lyrics were up when it last closed; they come back up with it. */
    @Volatile
    var lyricsOpen: Boolean = false

    // JM: the player goes away once the music has stopped, rather than
    // standing over the lock screen until the next unlock.
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private var screen = java.lang.ref.WeakReference<LockScreenActivity>(null)
    private var sounding = true
    private val settle = Runnable { rest(true) }
    private val _resting = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** JM: the music stopped a moment ago and hasn't come back. */
    val resting: kotlinx.coroutines.flow.StateFlow<Boolean> = _resting

    /** JM: music is playing or about to. A queue that ran out keeps `playWhenReady`, so that alone doesn't say. */
    internal fun sounds(items: Int, playWhenReady: Boolean, state: Int): Boolean =
        items > 0 && playWhenReady &&
            state != androidx.media3.common.Player.STATE_ENDED && state != androidx.media3.common.Player.STATE_IDLE

    fun sounds(player: androidx.media3.common.Player): Boolean =
        sounds(player.mediaItemCount, player.playWhenReady, player.playbackState)

    /** JM: from the playback service, on every player change. */
    fun onPlayback(context: Context, player: androidx.media3.common.Player) {
        val now = sounds(player)
        if (now == sounding) return
        sounding = now
        main.removeCallbacks(settle)
        if (now) {
            rest(false)
        } else {
            val lit = context.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true
            main.postDelayed(settle, if (lit) PAUSE_GRACE_MS else DARK_GRACE_MS)
        }
    }

    /** JM: the playback service has gone, and what this shows with it. */
    fun onServiceGone() {
        main.removeCallbacks(settle)
        sounding = false
        _resting.value = true
        screen.get()?.close()
    }

    fun attach(activity: LockScreenActivity) {
        screen = java.lang.ref.WeakReference(activity)
    }

    private fun rest(on: Boolean) {
        _resting.value = on
        if (on && !AppSettings.lockScreenWhenPaused.value) screen.get()?.close()
    }

    /** JM: the screen went off or came on with the music stopped: no need to wait out the rest of the grace. */
    private fun restNow() {
        if (sounding) return
        main.removeCallbacks(settle)
        rest(true)
    }

    private fun wanted(context: Context): Boolean =
        AppSettings.lockScreenPlayer.value && LockScreenAccess.granted(context)

    fun onScreenOff(context: Context, playing: Boolean) {
        dismissedWhileLocked = false
        restNow() // JM
        if (!playing || !wanted(context)) return
        launch(context)
    }

    fun onScreenOn(context: Context, playing: Boolean) {
        restNow() // JM
        if (!playing || dismissedWhileLocked || isVisible || !wanted(context)) return
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked != true) return
        launch(context)
    }

    fun onUserPresent() {
        dismissedWhileLocked = false
    }

    private fun launch(context: Context) {
        runCatching {
            context.startActivity(
                Intent(context, LockScreenActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
        }.onFailure { Log.d(TAG, "Lock screen player start refused", it) }
    }

    /** JM: how long a pause on the lit lock screen leaves the player up to press play again. */
    private const val PAUSE_GRACE_MS = 15_000L

    /** JM: the same with the screen off; long enough for a queue that starts over. */
    private const val DARK_GRACE_MS = 2_000L

    private const val TAG = "LockScreenPlayer"
}
