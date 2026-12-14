package com.music.bitchord.jmplayer

import androidx.media3.session.MediaController
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.toMediaItem

/**
 * Keeps a song in the playing queue once. A song added while it is already
 * queued moves to the new place instead of being queued again; the song
 * playing now stays where it is and isn't added a second time.
 */
object JmQueueDedupe {

    /** Rows of [ids] to take out (all but the playing row), and how far [at] moves back for them. */
    internal fun plan(queueIds: List<String>, currentIndex: Int, ids: Set<String>, at: Int): Pair<List<Int>, Int> {
        val drop = queueIds.indices.filter { it != currentIndex && queueIds[it] in ids }
        return drop to (at - drop.count { it < at })
    }

    /** Inserts [songs] at [at] in the playing queue without repeats. Returns where they went, or -1 when nothing was added. */
    fun insert(c: MediaController, at: Int, songs: List<Song>): Int {
        val playing = c.currentMediaItem?.mediaId
        val fresh = songs.filter { it.videoId != playing }.distinctBy { it.videoId }
        if (fresh.isEmpty()) return -1
        val queueIds = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        val (drop, target) = plan(queueIds, c.currentMediaItemIndex, fresh.mapTo(HashSet()) { it.videoId }, at)
        drop.asReversed().forEach { c.removeMediaItem(it) }
        val where = target.coerceIn(0, c.mediaItemCount)
        c.addMediaItems(where, fresh.map { it.toMediaItem() })
        return where
    }

    /** One song; for BitChord's Play next and Add to queue. */
    fun insert(c: MediaController, at: Int, song: Song) { insert(c, at, listOf(song)) }
}
