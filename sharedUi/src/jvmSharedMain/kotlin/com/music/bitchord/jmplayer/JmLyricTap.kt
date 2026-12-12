package com.music.bitchord.jmplayer

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.ui.player.LyricPlayhead

/**
 * Lyric line loop: wraps BitChord's tap-to-seek on a synced line. Tapping the
 * line being sung loops it, tapping it again stops; any other tap seeks as
 * before. A line ends where the next one starts.
 */
internal fun jmLyricTap(
    lines: List<LyricLine>,
    playhead: LyricPlayhead,
    seek: (Long) -> Unit,
): (Long) -> Unit = { lineTimeMs ->
    val next = lines.firstOrNull { it.timeMs > lineTimeMs }?.timeMs
    val handled = JmLoop.onLineTap(lineTimeMs, next, playhead.positionMs, playhead.jmOffsetMs)
    if (!handled) seek(lineTimeMs)
}
