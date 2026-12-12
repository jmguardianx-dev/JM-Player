package com.music.bitchord.jmplayer

/**
 * JM Player is an offline build: YouTube, streaming and account features are
 * switched off where their code is woven through BitChord's shared files.
 * Hooks marked `// JM:` read this flag, so a future change of mind is one line.
 */
object JmOffline {
    const val ENABLED = true
}
