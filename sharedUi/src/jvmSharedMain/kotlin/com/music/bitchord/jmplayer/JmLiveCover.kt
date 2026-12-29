package com.music.bitchord.jmplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.NOTIFICATION_ART_PX
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.isYouTubeThumbnailHost
import com.music.bitchord.ui.player.playerCoverRequest
import com.music.bitchord.ui.player.rememberRemoteArtworkUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Sharp covers for YouTube songs, loaded live and kept in memory only.
 *
 * A song from a YouTube playlist often has nothing but a still of its video,
 * 720 pixels tall at best and 360 with black bars at worst, which the player
 * stretched over the whole screen. For the song playing and the one after it,
 * this asks YouTube Music for the same song's album cover, and has the next
 * song's cover decoded before it starts so nothing changes on screen.
 */
object JmLiveCover {
    /** Album covers found, by the id of the song that only had a still. */
    private val covers = mutableStateMapOf<String, String>()

    /** Whether [song] is drawn as a square cover but only has a video still for one. */
    fun wants(song: Song): Boolean =
        !song.isVideo && song.localUri == null && song.thumbnailUrl?.let(::isYouTubeThumbnailHost) == true

    /** [song]'s cover: the album cover found for it, or the one it came with. Observable. */
    fun of(song: Song): String? = (if (wants(song)) covers[song.videoId] else null) ?: song.thumbnailUrl

    /** The cover [match] brings for a song that asked under [askedId], or null when it is no better. */
    internal fun better(askedId: String, match: Song): String? = match.thumbnailUrl
        ?.takeIf { match.videoId != askedId && it.startsWith("http") && !isYouTubeThumbnailHost(it) }

    /** Looks [song]'s album cover up once. A failed lookup is tried again on the next play. */
    internal suspend fun find(song: Song) {
        if (!wants(song) || song.videoId in covers) return
        try {
            // Asked as a video: the lookup answers an audio row with itself.
            val match = withContext(Dispatchers.IO) { YtMusicRepository.resolveAudio(song.copy(isVideo = true)) }
            better(song.videoId, match)?.let { covers[song.videoId] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The still stays.
        }
    }

    /**
     * A smaller copy of [url] already in memory, to stand in while the large one
     * loads. Not for video stills: their small copies are framed differently, so
     * the picture would jump when the large one arrived.
     */
    internal fun placeholder(context: PlatformContext, url: String?): MemoryCache.Key? {
        if (url == null || !url.startsWith("http") || isYouTubeThumbnailHost(url)) return null
        val memory = SingletonImageLoader.get(context).memoryCache ?: return null
        return listOf(NOTIFICATION_ART_PX, ROW_ART_PX).firstNotNullOfOrNull { px ->
            url.artworkAt(px)?.takeIf { it != url }?.let { MemoryCache.Key(it) }?.takeIf { memory[it] != null }
        }
    }
}

/** Finds the playing song's cover, then the next one's, and decodes the next so it is ready. */
@Composable
internal fun JmLiveCovers(song: Song, queue: List<Song>, queueIndex: Int) {
    val context = LocalPlatformContext.current
    val next = queue.getOrNull(queueIndex + 1)
    LaunchedEffect(song.videoId, song.thumbnailUrl) { JmLiveCover.find(song) }
    LaunchedEffect(next?.videoId, next?.thumbnailUrl) {
        next ?: return@LaunchedEffect
        delay(NEXT_DELAY_MS) // Skipping through songs asks for none of them.
        JmLiveCover.find(next)
    }
    val nextUrl = rememberRemoteArtworkUrl(next)
    LaunchedEffect(nextUrl) {
        if (nextUrl == null || !nextUrl.startsWith("http")) return@LaunchedEffect
        delay(NEXT_DELAY_MS)
        SingletonImageLoader.get(context).execute(playerCoverRequest(context, nextUrl.artworkAt(PLAYER_ART_PX)).build())
    }
}

private const val NEXT_DELAY_MS = 1_500L
