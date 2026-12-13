package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.ui.screens.LocalFolderTab
import java.util.Locale

/**
 * How the Library's lists hold their view between visits.
 *
 * The sort picked from the Library's menu orders every tab: Songs as before,
 * and now Folders, Artists and Albums too (by name, or by their newest song
 * for the date sorts). The Library opens on Songs when the app starts, and
 * while the app runs it returns to the tab last shown.
 */
object JmFolderView {
    private const val PREFS = "jm_folder_view"
    private const val ROOT_ID = "local:all"

    private var rootTab = LocalFolderTab.SONGS

    fun init(context: Context) {
        // 1.1.1 kept the last tab across restarts; the Library now always starts on Songs.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** The tab the Library's root page opens on. */
    fun rootTab(): LocalFolderTab = rootTab

    /** Notes the tab a page shows; only the Library root's is kept. */
    fun shown(browseId: String, tab: LocalFolderTab) {
        if (browseId != ROOT_ID || tab == rootTab) return
        rootTab = tab
    }

    /** [groups] in the folder's sort order. */
    fun sorted(groups: List<LocalGroup>, sort: LocalMusicSort): List<LocalGroup> = when (sort) {
        LocalMusicSort.TITLE_ASC -> groups.sortedBy { it.title.lowercase(Locale.ROOT) }
        LocalMusicSort.TITLE_DESC -> groups.sortedByDescending { it.title.lowercase(Locale.ROOT) }
        LocalMusicSort.DATE_ADDED -> groups.sortedWith(
            compareByDescending<LocalGroup> { g -> g.songs.maxOfOrNull { it.localDateAddedSeconds ?: Long.MIN_VALUE } ?: Long.MIN_VALUE }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
        LocalMusicSort.DATE_MODIFIED -> groups.sortedWith(
            compareByDescending<LocalGroup> { g -> g.songs.maxOfOrNull { it.localDateModifiedSeconds ?: Long.MIN_VALUE } ?: Long.MIN_VALUE }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
    }
}
