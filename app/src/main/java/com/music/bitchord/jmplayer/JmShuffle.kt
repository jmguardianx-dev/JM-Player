package com.music.bitchord.jmplayer

import androidx.media3.common.Player

/**
 * Musicolet-style shuffle (2.0). BitChord shuffles only the songs after the
 * playing one; JM Player first moves the songs before it to the end, so the
 * playing song is first and the shuffle that follows mixes the whole queue.
 * Moving rows that aren't playing doesn't touch playback.
 */
object JmShuffle {
    fun playingFirst(player: Player) {
        if (!JmOffline.ENABLED) return
        val current = player.currentMediaItemIndex
        val count = player.mediaItemCount
        if (current <= 0 || current >= count) return
        runCatching { player.moveMediaItems(0, current, count) }
    }
}
