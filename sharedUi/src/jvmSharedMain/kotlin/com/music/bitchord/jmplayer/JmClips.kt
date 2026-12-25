package com.music.bitchord.jmplayer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tells Now Playing that the app's motion art store changed, so a clip saved
 * while its song is on shows at once and not the next time the song starts.
 */
object JmClips {
    /** [count] grows with every change; [picks] with every clip picked by hand. */
    data class Change(val count: Int = 0, val picks: Int = 0)

    private val _changes = MutableStateFlow(Change())
    val changes: StateFlow<Change> = _changes.asStateFlow()

    @Synchronized
    fun changed(picked: Boolean = false) {
        val c = _changes.value
        _changes.value = Change(c.count + 1, if (picked) c.picks + 1 else c.picks)
    }

    /**
     * Whether [fresh] should replace [showing]: when nothing is showing, or a
     * saved file took another saved file's place. A clip playing from the
     * internet isn't restarted just because its download finished, only for a
     * [picked] clip.
     */
    fun replaces(showing: String?, fresh: String?, picked: Boolean): Boolean = when {
        fresh == null || fresh == showing -> false
        showing == null -> true
        !fresh.startsWith("file:") -> false
        else -> picked || showing.startsWith("file:")
    }
}
