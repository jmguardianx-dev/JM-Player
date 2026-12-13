package com.music.bitchord.jmplayer

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.screens.LocalFolderTab

/**
 * The Library's second search button: it narrows the tab on show (songs,
 * artists, albums, playlists or folders) in place, beside the main search
 * that opens the Search page.
 */
object JmTabSearch {
    /** The list-search icon on the Library page (set apart from the main search); the plain one elsewhere. */
    fun icon(libraryRoot: Boolean): ImageVector =
        @Suppress("DEPRECATION") if (libraryRoot) Icons.Rounded.ManageSearch else BitChordIcons.Search

    /** "Search artists" and so on for a Library or folder page; null keeps "Search this list". */
    @Composable
    fun hint(tab: LocalFolderTab?): String? = tab?.let {
        stringResource(
            when (it) {
                LocalFolderTab.SONGS -> R.string.jm_tab_search_songs
                LocalFolderTab.ARTISTS -> R.string.jm_tab_search_artists
                LocalFolderTab.ALBUMS -> R.string.jm_tab_search_albums
                LocalFolderTab.PLAYLISTS -> R.string.jm_tab_search_playlists
                LocalFolderTab.FOLDERS -> R.string.jm_tab_search_folders
            },
        )
    }
}
