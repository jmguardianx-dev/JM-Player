package com.music.bitchord.jmplayer

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import com.music.bitchord.R
import com.music.bitchord.playback.PlayerDeepLink
import com.music.bitchord.ui.components.BottomTab
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons

/**
 * JM Player's main tabs (Phase 3): Now Playing, Queues, Folders, Library.
 * Search has no tab; it opens from a button on Library and Folders.
 *
 * Now Playing is BitChord's own full player: its tab opens the player sheet
 * rather than a page of its own, so the player, its gestures and its motion
 * stay exactly as BitChord ships them.
 */
object JmTabs {
    const val NOW_PLAYING = 0
    const val QUEUES = 1
    const val FOLDERS = 2
    const val LIBRARY = 3
    /** Search is shown as a page of its own, with no tab lit. */
    const val SEARCH = -4

    fun bottomTabs(context: Context): List<BottomTab> = listOf(
        BottomTab(context.getString(R.string.jm_tab_now_playing), BitChordIcons.Play),
        BottomTab(context.getString(R.string.jm_tab_queues), BitChordIcons.Queue),
        BottomTab(context.getString(R.string.jm_tab_folders), SfIcons.Folder),
        BottomTab(context.getString(R.string.library), BitChordIcons.TabLibrary),
    )

    /**
     * What a tab tap does. Returns the tab to show, or null when the tap was
     * handled here: Now Playing opens the player. With nothing to play it says
     * so and shows Folders instead.
     */
    fun route(index: Int, hasSong: Boolean, context: Context): Int? {
        if (index != NOW_PLAYING) return index
        if (hasSong) {
            PlayerDeepLink.request()
            return null
        }
        Toast.makeText(context, R.string.jm_nothing_playing, Toast.LENGTH_SHORT).show()
        return FOLDERS
    }

    /**
     * The app opens on Now Playing: on a fresh launch with a queue to resume,
     * the player sheet opens as soon as the player connects.
     */
    fun openPlayerOnLaunch(context: Context, savedInstanceState: Bundle?) {
        if (!JmOffline.ENABLED || savedInstanceState != null) return
        val prefs = context.getSharedPreferences("bitchord_last_played", Context.MODE_PRIVATE)
        if (prefs.contains("queue")) PlayerDeepLink.request()
    }
}
