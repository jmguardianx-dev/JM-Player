package com.music.bitchord.jmplayer

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.music.bitchord.playback.toSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

/**
 * Controls what happens at the end of a queue ([JmQueueEnd], the third button
 * beside shuffle and repeat on Now Playing): stop there (off), or repeat the
 * same queue from its start (on). Runs in the playback service so it works with
 * the app closed. The repeat button repeats the song only (Repeat one); a repeat
 * all kept from before is turned into this button's repeat at start ([init]).
 */
object JmQueueCycle {
    private const val PREFS = "jm_queue_end"
    private const val KEY = "repeat_queue"

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        JmQueueEnd.set(prefs.getBoolean(KEY, false))
        JmQueueEnd.save = { on -> prefs.edit().putBoolean(KEY, on).apply() }
        // The repeat button repeats the song only now. A repeat all kept from before
        // becomes the queue button's repeat, so the queue still loops as it did.
        if (com.music.bitchord.data.settings.AppSettings.repeatMode.value == Player.REPEAT_MODE_ALL) {
            com.music.bitchord.data.settings.AppSettings.setRepeatMode(Player.REPEAT_MODE_OFF)
            JmQueueEnd.set(true)
            prefs.edit().putBoolean(KEY, true).apply()
        }
    }

    /** Kept for any existing unit test references. */
    internal fun nextKey(queues: List<JmSavedQueues.Info>, active: String?): String? =
        queues.filter { it.key != active && it.songCount > 0 }.minByOrNull { it.updatedAt }?.key

    /** The queue ran out (the service's STATE_ENDED). */
    fun onEnded(context: Context, scope: CoroutineScope, player: Player, token: SessionToken?) {
        if (!JmQueueEnd.nextQueue.value) return
        if (player.repeatMode != Player.REPEAT_MODE_OFF || player.mediaItemCount == 0) return
        val first = player.currentTimeline.let { tl ->
            if (tl.isEmpty) 0
            else tl.getFirstWindowIndex(player.shuffleModeEnabled)
                .takeIf { it != androidx.media3.common.C.INDEX_UNSET } ?: 0
        }
        player.seekTo(first, 0L)
        player.prepare()
        player.play()
    }
}
