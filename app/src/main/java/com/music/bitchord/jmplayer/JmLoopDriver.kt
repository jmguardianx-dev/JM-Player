package com.music.bitchord.jmplayer

import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs [JmLoop] in the playback service, so A-B repeat and a lyric line loop
 * keep going with the screen off. While a loop is set it checks the position
 * every few milliseconds and seeks back to the start at the end. Another song
 * starting ends the loop.
 */
object JmLoopDriver {
    private var job: Job? = null

    fun attach(scope: CoroutineScope, player: () -> Player?) {
        job?.cancel()
        job = scope.launch {
            JmLoop.loop.collect { loop ->
                if (loop == null) return@collect
                while (true) {
                    val p = player() ?: break
                    val current = JmLoop.loop.value ?: break
                    val mediaId = p.currentMediaItem?.mediaId
                    if (current.mediaId == null) {
                        if (mediaId != null) JmLoop.bind(mediaId)
                    } else if (mediaId != current.mediaId) {
                        JmLoop.clear()
                        break
                    }
                    JmLoop.seekTarget(p.currentPosition)?.let { p.seekTo(it) }
                    delay(if (p.isPlaying) TICK_MS else IDLE_TICK_MS)
                }
            }
        }
    }

    fun detach() {
        job?.cancel()
        job = null
        JmLoop.clear()
    }

    private const val TICK_MS = 20L
    private const val IDLE_TICK_MS = 250L
}
