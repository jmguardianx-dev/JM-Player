package com.music.bitchord.jmplayer

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The lyrics provider list's two JM rows, filled in by the app (the shared UI
 * can't reach the app's lyrics store): Saved lyrics, what the phone already
 * has for the song, and Search all again, which asks every provider afresh and
 * keeps a result only when it is a tier above what is saved.
 */
object JmLyricsHooks {
    /** [status] says what is saved ("Word by word", "None on the phone"); [current] when it is on show. */
    data class Saved(val label: String, val status: String, val available: Boolean, val current: Boolean)

    val saved = MutableStateFlow<Saved?>(null)
    /** What each source found for the song playing: "Word by word", "Line by line" or "Untimed". */
    val tiers = MutableStateFlow<Map<com.music.bitchord.data.lyrics.LyricsSource, String>>(emptyMap())
    val refreshing = MutableStateFlow(false)
    @Volatile var refreshLabel: String = "Search all again"
    @Volatile var refreshStatus: String = ""
    @Volatile var refreshingStatus: String = ""
    @Volatile var onSaved: (() -> Unit)? = null
    @Volatile var onRefresh: (() -> Unit)? = null
}
