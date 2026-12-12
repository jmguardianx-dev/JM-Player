package com.music.bitchord.jmplayer

import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.model.Song

/**
 * Artists and Albums inside one folder on the device.
 *
 * A folder page (Music/Tamil) has the same Songs / Artists / Albums tabs as the
 * Library page, but its artists and albums cover only that folder's songs. Such
 * a page's id is BitChord's own artist or album id with the folder's path in
 * front of the name: `local:group:artist:all:<path><SEP><artist>`. Everything
 * that reads the id back (the page's songs, its cover, "Playing from") goes
 * through [split] first, which hands back the plain id and the folder's songs.
 */
object JmFolderScope {
    /** Between the folder's path and the artist or album name. Never in a path or a tag. */
    const val SEP = '\u001F'

    /** The folder a folder page lists, or null for any other page. */
    fun directoryOf(pageId: String?): String? {
        if (!LocalGroups.isDirectory(pageId)) return null
        return pageId!!.removePrefix(LocalGroups.PREFIX).split(':', limit = 3).getOrNull(2)
    }

    /** The device folder a page's groups are built against: Local Music for a folder page. */
    fun root(pageId: String): String = if (directoryOf(pageId) != null) LocalGroups.folderOf(pageId)!! else pageId

    /** [groups] built for a folder page, given ids that remember the folder. Others pass through. */
    fun scoped(pageId: String, groups: List<LocalGroup>): List<LocalGroup> {
        val dir = directoryOf(pageId) ?: return groups
        val root = root(pageId)
        return groups.map { group ->
            val name = "$dir$SEP${group.title}"
            val id = if (LocalGroups.isArtist(group.browseId)) {
                LocalGroups.artistPageId(root, name)
            } else {
                LocalGroups.albumPageId(root, name)
            }
            group.copy(browseId = id)
        }
    }

    /**
     * For a folder-scoped id: the plain id, and the test that keeps a song to
     * the folder. Null for any other id.
     */
    fun split(browseId: String): Pair<String, (Song) -> Boolean>? {
        val sep = browseId.indexOf(SEP)
        if (sep < 0 || !browseId.startsWith(LocalGroups.PREFIX)) return null
        val parts = browseId.removePrefix(LocalGroups.PREFIX).split(':', limit = 3)
        if (parts.size != 3) return null
        val (dir, name) = parts[2].split(SEP, limit = 2).takeIf { it.size == 2 } ?: return null
        val plain = "${LocalGroups.PREFIX}${parts[0]}:${parts[1]}:$name"
        return plain to { song: Song -> song.directory() == dir }
    }

    /** The directory a device file sits in, as [LocalGroups] reads it. */
    private fun Song.directory(): String? =
        localPath?.replace('\\', '/')?.substringBeforeLast('/', "")?.takeIf { it.isNotEmpty() }
}
