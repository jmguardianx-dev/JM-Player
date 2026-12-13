package com.music.bitchord.jmplayer

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.ui.screens.LocalFolderTab
import java.util.Locale

/**
 * How the Library's lists hold their view between visits.
 *
 * The sort picked from the Library's menu orders every tab: Songs as before,
 * and now Folders, Artists and Albums too (by name, or by their newest song
 * for the date sorts). The Library tab also reopens on the tab last shown.
 */
object JmFolderView {
    private const val PREFS = "jm_folder_view"
    private const val KEY_ROOT_TAB = "root_tab"
    private const val ROOT_ID = "local:all"

    private var prefs: SharedPreferences? = null
    private var rootTab = LocalFolderTab.FOLDERS

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        rootTab = p.getString(KEY_ROOT_TAB, null)
            ?.let { saved -> LocalFolderTab.entries.firstOrNull { it.name == saved } }
            ?: LocalFolderTab.FOLDERS
    }

    /** The tab the Library's root page opens on. */
    fun rootTab(): LocalFolderTab = rootTab

    /** Notes the tab a page shows; only the Library root's is kept. */
    fun shown(browseId: String, tab: LocalFolderTab) {
        if (browseId != ROOT_ID || tab == rootTab) return
        rootTab = tab
        prefs?.edit()?.putString(KEY_ROOT_TAB, tab.name)?.apply()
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
