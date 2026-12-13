package com.music.bitchord.jmplayer

import android.content.Context
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.music.bitchord.R
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.matchesSearch
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.toSong
import java.util.concurrent.ConcurrentHashMap

/**
 * Android Auto's browse menu, local only (Phase 7): Folders, Playlists,
 * Albums, Artists and Saved queues, with no YouTube sections.
 *
 * PlaybackService asks [children] first and falls back to BitChord's own menu
 * only when this answers null (JM Player's offline switch off, or an id that
 * isn't ours). Songs come from [JmLocalLibrary.songs], the same cached list the
 * app uses, so a browse in the car never waits on a scan of the phone.
 */
object JmAutoBrowse {
    private const val PREFIX = "jm:"
    private const val FOLDERS = "jm:folders"
    private const val PLAYLISTS = "jm:playlists"
    private const val ALBUMS = "jm:albums"
    private const val ARTISTS = "jm:artists"
    private const val QUEUES = "jm:queues"
    private const val GROUP = "jm:g:"
    private const val PLAYLIST = "jm:p:"
    private const val QUEUE = "jm:q:"

    /** The Library's own root, so a queue started in the car is the same queue the app would make. */
    private const val LIBRARY = "local:all"

    /** One browsable row. [type] is a [MediaMetadata] folder type. */
    data class Folder(val id: String, val title: String, val subtitle: String? = null, val type: Int = MediaMetadata.FOLDER_TYPE_MIXED)

    sealed interface Node
    class Folders(val entries: List<Folder>) : Node
    class Songs(val source: QueueSource, val songs: List<Song>) : Node

    /** Titles of rows already listed, for [title] when Auto asks for one by id. */
    private val titles = ConcurrentHashMap<String, String>()

    /**
     * The rows under [parentId], or null to leave it to BitChord's menu.
     * [rootId] and [recentsId] are PlaybackService's own root ids.
     */
    suspend fun children(context: Context, parentId: String, rootId: String, recentsId: String): Node? {
        if (!JmOffline.ENABLED) return null
        return when {
            parentId == rootId -> Folders(
                listOf(
                    Folder(FOLDERS, context.getString(R.string.folders)),
                    Folder(PLAYLISTS, context.getString(R.string.playlists), type = MediaMetadata.FOLDER_TYPE_PLAYLISTS),
                    Folder(ALBUMS, context.getString(R.string.albums), type = MediaMetadata.FOLDER_TYPE_ALBUMS),
                    Folder(ARTISTS, context.getString(R.string.artists), type = MediaMetadata.FOLDER_TYPE_ARTISTS),
                    Folder(QUEUES, context.getString(R.string.jm_queues_keep_title), type = MediaMetadata.FOLDER_TYPE_PLAYLISTS),
                ).onEach { titles[it.id] = it.title },
            )
            // Auto's "recent" root is YouTube history in BitChord; playback
            // resumption covers picking up where the phone left off.
            parentId == recentsId -> Folders(emptyList())
            parentId == FOLDERS -> groups(LocalGroups.foldersOf(LIBRARY, JmLocalLibrary.songs(context)), MediaMetadata.FOLDER_TYPE_TITLES)
            parentId == ALBUMS -> groups(LocalGroups.albumsOf(LIBRARY, JmLocalLibrary.songs(context), emptyList()), MediaMetadata.FOLDER_TYPE_TITLES)
            parentId == ARTISTS -> groups(LocalGroups.artistsOf(LIBRARY, JmLocalLibrary.songs(context)), MediaMetadata.FOLDER_TYPE_ALBUMS)
            parentId == PLAYLISTS -> Folders(
                OfflinePlaylists.playlists.value.map {
                    Folder(PLAYLIST + it.id, it.title, type = MediaMetadata.FOLDER_TYPE_TITLES)
                }.onEach { titles[it.id] = it.title },
            )
            parentId == QUEUES -> {
                val playing = JmSavedQueues.active.value
                Folders(
                    JmSavedQueues.queues.value.filter { it.key != playing }.map {
                        Folder(QUEUE + it.key, it.title, it.currentTitle, MediaMetadata.FOLDER_TYPE_TITLES)
                    }.onEach { titles[it.id] = it.title },
                )
            }
            parentId.startsWith(GROUP) -> {
                val browseId = parentId.removePrefix(GROUP)
                val songs = LocalGroups.songsOf(browseId, JmLocalLibrary.songs(context))
                Songs(QueueSource(title(parentId).orEmpty(), PlaybackSourceType.BROWSE, browseId), songs)
            }
            parentId.startsWith(PLAYLIST) -> {
                val playlist = OfflinePlaylists.playlists.value.firstOrNull { it.id == parentId.removePrefix(PLAYLIST) }
                    ?: return Songs(QueueSource(title(parentId).orEmpty(), PlaybackSourceType.BROWSE), emptyList())
                // Only songs still on the phone: a playlist can outlive a file.
                val present = JmLocalLibrary.songs(context).mapNotNullTo(HashSet()) { it.localUri }
                Songs(
                    QueueSource(playlist.title, PlaybackSourceType.BROWSE, playlist.browseId),
                    playlist.songs.filter { it.localUri != null && it.localUri in present },
                )
            }
            parentId.startsWith(QUEUE) -> {
                val key = parentId.removePrefix(QUEUE)
                val songs = JmSavedQueues.snapshot(key)?.songs.orEmpty().filter { it.localUri != null }
                Songs(sourceFor(key, title(parentId)), songs)
            }
            parentId.startsWith(PREFIX) -> Folders(emptyList())
            else -> null
        }
    }

    /** A row's title for Auto's item lookup, or null if [mediaId] isn't one of ours. */
    fun title(mediaId: String): String? {
        if (!JmOffline.ENABLED || !mediaId.startsWith(PREFIX)) return null
        return titles[mediaId] ?: mediaId.substringAfterLast(':').substringAfterLast('/').ifBlank { mediaId }
    }

    /** Voice and typed search in the car: the phone's songs only. */
    suspend fun search(context: Context, query: String): List<Song>? {
        if (!JmOffline.ENABLED) return null
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return JmLocalLibrary.songs(context).filter { it.matchesSearch(q) }.take(100)
    }

    /**
     * Called on the main thread just before a list picked in the car replaces
     * the player's queue, so the queue playing now is kept as a saved queue the
     * same way a tap in the app keeps it.
     */
    fun beforePlay(player: Player?, source: QueueSource) {
        if (!JmOffline.ENABLED || player == null) return
        runCatching {
            val songs = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() }
            JmSavedQueues.beforeNewQueue(songs, player.currentMediaItemIndex, player.currentPosition, source)
        }
    }

    private fun groups(list: List<com.music.bitchord.data.LocalGroup>, type: Int) = Folders(
        list.map { Folder(GROUP + it.browseId, it.title, it.subtitle.ifBlank { null }, type) }
            .onEach { titles[it.id] = it.title },
    )

    /**
     * A saved queue's key is "TYPE:id" (see [JmSavedQueues.keyFor]); playing it
     * from the car under the same source makes it that queue again, not a copy.
     */
    internal fun sourceFor(key: String, title: String?): QueueSource {
        val type = runCatching { PlaybackSourceType.valueOf(key.substringBefore(':')) }.getOrNull()
        val id = key.substringAfter(':', "")
        return if (type != null && id.isNotBlank()) QueueSource(title.orEmpty(), type, id)
        else QueueSource(title.orEmpty(), PlaybackSourceType.QUEUE, key)
    }
}
