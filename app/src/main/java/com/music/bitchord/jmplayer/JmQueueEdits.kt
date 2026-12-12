package com.music.bitchord.jmplayer

import com.music.bitchord.data.model.Song

/** Plain list rules for the Queues tab: where the current song ends up, and queue search. */
object JmQueueEdits {

    /** The current song's index after the row at [from] moves to [to]. */
    fun indexAfterMove(current: Int, from: Int, to: Int): Int = when {
        from == current -> to
        from < current && to >= current -> current - 1
        from > current && to <= current -> current + 1
        else -> current
    }

    /** The current song's index after the row at [removed] goes; [newSize] is the size after. */
    fun indexAfterRemove(current: Int, removed: Int, newSize: Int): Int {
        if (newSize <= 0) return 0
        val shifted = if (removed < current) current - 1 else current
        return shifted.coerceIn(0, newSize - 1)
    }

    /** Queue search; the rules live in sharedUi so the player's own queue uses them too. */
    fun search(songs: List<Song>, query: String): List<Int> = JmQueueSearch.search(songs, query)
}
