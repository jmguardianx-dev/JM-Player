package com.music.bitchord.jmplayer

import androidx.media3.session.MediaController
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueCoordinator.asQueueEntry
import com.music.bitchord.playback.toMediaItem
import com.music.bitchord.playback.toSong

/**
 * Tapping a search hit: the song is put right after the one playing and played
 * now. The rest of the queue stays as it was and carries on after it, so a
 * search never replaces the queue you were listening to.
 */
object JmSearchPlay {

    fun play(controller: MediaController?, songs: List<Song>, index: Int) {
        val c = controller ?: return
        val song = songs.getOrNull(index) ?: return
        val current = c.currentMediaItem?.toSong()
        when (val at = target(c.mediaItemCount, c.currentMediaItemIndex, current?.videoId == song.videoId)) {
            // Already the song playing: just make sure it plays.
            null -> Unit
            else -> {
                // Same queue name as the songs around it, and a CONTEXT row so it
                // stays in the queue after it has played, like every other row.
                val entry = song.copy(
                    playbackSource = current?.playbackSource ?: song.playbackSource,
                    playbackSourceType = current?.playbackSourceType ?: song.playbackSourceType,
                    playbackSourceId = current?.playbackSourceId ?: song.playbackSourceId,
                ).asQueueEntry(QueueTier.CONTEXT)
                c.addMediaItem(at, entry.toMediaItem())
                c.seekTo(at, 0L)
            }
        }
        c.prepare()
        c.play()
    }

    /**
     * Where the tapped song goes in a queue of [count] songs playing [currentIndex]:
     * right after it, or first in an empty queue. Null when [isCurrent], as the
     * tapped song is the one already playing.
     */
    internal fun target(count: Int, currentIndex: Int, isCurrent: Boolean): Int? = when {
        count == 0 -> 0
        isCurrent -> null
        else -> (currentIndex + 1).coerceIn(0, count)
    }
}
