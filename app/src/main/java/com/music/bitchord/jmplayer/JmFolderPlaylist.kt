package com.music.bitchord.jmplayer

import android.content.Context
import android.widget.Toast
import com.music.bitchord.R
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.BrowseTarget

/**
 * Folder to playlist (SCOPE.md, Playlists): a folder, or an artist or album
 * grouped from the phone's files, becomes a playlist of its songs in one tap
 * from its long-press menu. The playlist takes the folder's name.
 */
object JmFolderPlaylist {
    /** Whether [target] is one of the Library's own groupings (not a playlist already). */
    fun applies(target: BrowseTarget): Boolean {
        val id = target.browseId ?: return false
        return id.startsWith(LocalGroups.PREFIX) && !OfflinePlaylists.isOfflinePlaylist(id)
    }

    fun make(context: Context, title: String, songs: List<Song>) {
        val playlist = OfflinePlaylists.create(title, songs)
        val n = playlist.songs.size
        Toast.makeText(context, context.resources.getQuantityString(R.plurals.jm_playlist_imported, n, n), Toast.LENGTH_SHORT).show()
    }
}
