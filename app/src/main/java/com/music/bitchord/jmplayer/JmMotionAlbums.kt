package com.music.bitchord.jmplayer

import com.music.bitchord.data.canvas.normalizeForMatch

/**
 * The library as the motion art store sees it: one entry per album (by the
 * same album and artist keys the player uses), or per song for songs with no
 * album tag, with where its motion art stands. Read from the store's index
 * only: nothing here goes online or changes anything.
 */
object JmMotionAlbums {
    enum class State {
        /** A clip from the release the tag names. */
        HAS,
        /** Checked: the tagged release has none. */
        NONE,
        /** Never checked (it hasn't played since motion art was switched on). */
        NOT_CHECKED,
    }

    data class Album(
        val key: String,
        /** The album tag, or null for a song without one. */
        val album: String?,
        val artist: String,
        /** What the page shows: the album, or the song's title. */
        val title: String,
        /** The song searched for: the album's first song, preferring one with an ISRC. */
        val searchTitle: String,
        val isrc: String?,
        val songs: List<JmLibraryScan.Item>,
        val artUrl: String?,
        val state: State,
        val clip: JmMotionArt.Clip?,
    ) {
        val hasClip: Boolean get() = state == State.HAS
    }

    fun group(items: List<JmLibraryScan.Item>, index: JmMotionArt.Index): List<Album> =
        items.groupBy { item ->
            val s = item.song
            JmMotionArt.albumKey(s.albumName, s.artist) ?: ("song:" + JmMotionArt.songKey(s.title, s.artist, null))
        }.map { (key, songs) ->
            val first = songs.first().song
            val withIsrc = songs.firstOrNull { !it.tag("ISRC").isNullOrBlank() }
            val search = withIsrc ?: songs.minByOrNull { it.tag("TRACKNUMBER")?.substringBefore('/')?.toIntOrNull() ?: 999 } ?: songs.first()
            val albumTag = first.albumName?.takeUnless { JmLibraryScan.unknown(it) }
            val isSong = key.startsWith("song:")
            val clip = if (isSong) index.songs[JmMotionArt.songKey(first.title, first.artist, albumTag)] else index.albums[key]
            // A song of the album with its own clip counts too: the player shows it.
            val songClip = if (isSong) null else songs.firstNotNullOfOrNull { item ->
                index.songs[JmMotionArt.songKey(item.song.title, item.song.artist, item.song.albumName)]?.takeIf(JmMotionArt::hasFile)
            }
            // One that is on the phone first: a checked album without a clip used to hide its songs' clips.
            val shown = clip?.takeIf(JmMotionArt::hasFile) ?: songClip ?: clip
            Album(
                key = key,
                album = if (isSong) null else albumTag,
                artist = first.artist,
                title = if (isSong) first.title else albumTag ?: first.title,
                searchTitle = search.song.title,
                isrc = withIsrc?.tag("ISRC")?.trim(),
                songs = songs,
                artUrl = songs.firstNotNullOfOrNull { it.song.thumbnailUrl },
                state = stateOf(shown),
                clip = shown,
            )
        }.sortedBy { it.title.normalizeForMatch() }

    internal fun stateOf(clip: JmMotionArt.Clip?): State = when {
        clip == null || clip.checked == 0L -> if (clip != null && JmMotionArt.hasFile(clip)) State.HAS else State.NOT_CHECKED
        JmMotionArt.hasFile(clip) -> State.HAS
        else -> State.NONE
    }
}
