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
 * Musicolet's "play the next queue" at the end of a queue ([JmQueueEnd], the
 * button beside shuffle and repeat). Runs in the playback service, so it works
 * with the app closed. When the queue runs out with repeat off, the finished
 * queue is kept from its start (so its next turn plays it again) and the saved
 * queue played longest ago starts from where it was left: going round like
 * this, every saved queue gets its turn. With one queue only, it stops.
 */
object JmQueueCycle {
    private const val PREFS = "jm_queue_end"

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        JmQueueEnd.set(prefs.getBoolean("next_queue", false))
        JmQueueEnd.save = { on -> prefs.edit().putBoolean("next_queue", on).apply() }
    }

    /** The saved queue to play after the active one: the one played longest ago. */
    internal fun nextKey(queues: List<JmSavedQueues.Info>, active: String?): String? =
        queues.filter { it.key != active && it.songCount > 0 }.minByOrNull { it.updatedAt }?.key

    private var job: Job? = null

    /** The queue ran out (the service's STATE_ENDED). */
    fun onEnded(context: Context, scope: CoroutineScope, player: Player, token: SessionToken?) {
        if (!JmQueueEnd.nextQueue.value || token == null) return
        if (player.repeatMode != Player.REPEAT_MODE_OFF || player.mediaItemCount == 0) return
        val next = nextKey(JmSavedQueues.queues.value, JmSavedQueues.active.value) ?: return
        if (job?.isActive == true) return
        val songs = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() }
        job = scope.launch {
            val controller = runCatching { MediaController.Builder(context, token).buildAsync().await() }.getOrNull() ?: return@launch
            try {
                JmSavedQueues.switchTo(next, controller, songs, play = true, leaveAt = 0 to 0L)
            } finally {
                controller.release()
            }
        }
    }
}
