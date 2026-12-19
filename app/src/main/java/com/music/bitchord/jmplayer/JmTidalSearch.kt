package com.music.bitchord.jmplayer

import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.normalizeForMatch
import com.music.bitchord.data.canvas.splitArtists

/**
 * The Tidal tab of the motion art tools: every Tidal release (or track) that
 * matches, with or without a video cover, so the listener can compare it with
 * Apple Music's and pick one. Search only; saving goes through [JmMotionArt.useClip].
 */
object JmTidalSearch {
    data class Hit(
        val id: String,
        val name: String,
        val artists: List<String>,
        val year: String?,
        val tracks: Int,
        val artUrl: String?,
        /** The video cover, or null when this release has only a still. */
        val motion: CanvasArtwork?,
        /** Track mode: the album the track is on. */
        val album: String? = null,
    )

    /** [fail] says why nothing came back (no keys, offline, keys refused, Tidal down). */
    data class Result(val hits: List<Hit>, val reached: Boolean, val fail: JmTidalApi.Fail? = null, val code: Int? = null)

    /** Albums matching [album] by [artist]. */
    fun albums(album: String, artist: String): Result {
        val answer = JmTidalApi.searchAlbums("$album $artist", limit = 12)
        val hits = answer.items.map(::albumHit)
            .filter { artistOk(it.artists, artist) }
            .sortedWith(compareByDescending<Hit> { it.name.normalizeForMatch() == album.normalizeForMatch() }.thenByDescending { it.motion != null })
        return Result(hits, answer.fail == null, answer.fail, answer.code)
    }

    /** Tracks matching [title] by [artist]; each with its album's video cover. */
    fun tracks(title: String, artist: String): Result {
        val answer = JmTidalApi.searchTracks("$artist $title", limit = 12)
        val hits = answer.items.map { t ->
            albumHit(t.album).copy(id = t.id, name = t.title, artists = t.artists, album = t.album.title)
        }.filter { artistOk(it.artists, artist) }
            .distinctBy { it.id }
            .sortedWith(compareByDescending<Hit> { it.name.normalizeForMatch() == title.normalizeForMatch() }.thenByDescending { it.motion != null })
        return Result(hits, answer.fail == null, answer.fail, answer.code)
    }

    private fun albumHit(a: JmTidalApi.Album): Hit = Hit(
        id = a.id,
        name = a.title,
        artists = a.artists,
        year = a.year,
        tracks = a.tracks,
        artUrl = a.still,
        motion = a.video?.let { JmTidalApi.artwork(a) },
    )

    /** Any credited artist is one of the artists asked for. */
    internal fun artistOk(credited: List<String>, wanted: String): Boolean {
        val want = splitArtists(wanted).toSet()
        if (want.isEmpty()) return true
        return credited.any { it.normalizeForMatch() in want }
    }
}
