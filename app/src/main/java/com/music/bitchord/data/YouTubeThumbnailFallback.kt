package com.music.bitchord.data

import coil3.intercept.Interceptor
import coil3.network.HttpException
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.youTubeThumbnailFallback
import com.music.bitchord.data.model.youTubeThumbnailStepDown
import com.music.bitchord.data.settings.AppSettings
import java.util.concurrent.ConcurrentHashMap

/**
 * Steps down through a YouTube video's covers when the larger one
 * [artworkAt][com.music.bitchord.data.model.artworkAt] asked for isn't there.
 *
 * The player, a detail header, the widget and the watch ask for
 * `maxresdefault` or `sddefault`, which only videos uploaded at that
 * resolution have. An old or low-resolution upload answers 404, and without
 * this its cover went blank in exactly the places it is drawn largest.
 *
 * A URL YouTube answers 404 for is remembered for the process, so the same cover isn't
 * asked for in vain on every recomposition. Every other request passes through
 * untouched.
 *
 * JM: one size at a time instead of straight to the smallest, a dropped
 * connection gets a second go, and large covers are loaded live: kept in
 * memory, never written to the phone.
 */
class YouTubeThumbnailFallback : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed()
        val smallest = youTubeThumbnailFallback(url) ?: return playerCover(chain, url)
        var candidate: String? = url
        while (candidate != null && candidate != smallest) {
            if (candidate !in missing) {
                var result = live(chain, candidate)
                if (result is ErrorResult && !result.notFound() && online()) result = live(chain, candidate)
                if (result !is ErrorResult) return result
                // Only YouTube saying the size doesn't exist is worth remembering.
                // Anything else is the connection, so the copy most likely saved is next.
                if (!result.notFound()) break
                missing.add(candidate)
            }
            candidate = youTubeThumbnailStepDown(candidate)
        }
        return chain.withRequest(chain.request.newBuilder().data(smallest).build()).proceed()
    }

    /** A catalogue cover at the player's size: live too, or the list's saved small copy when offline. */
    private suspend fun playerCover(chain: Interceptor.Chain, url: String): ImageResult {
        val small = url.artworkAt(ROW_ART_PX)
        if (!url.startsWith("http") || small == url || url.artworkAt(PLAYER_ART_PX) != url) return chain.proceed()
        val result = live(chain, url)
        if (result !is ErrorResult || online()) return result
        return chain.withRequest(chain.request.newBuilder().data(small).build()).proceed()
    }

    /** [url] without a copy left on the phone; one saved by an older version is still used. */
    private suspend fun live(chain: Interceptor.Chain, url: String): ImageResult = chain.withRequest(
        chain.request.newBuilder().data(url).diskCachePolicy(CachePolicy.READ_ONLY).build(),
    ).proceed()

    private fun ErrorResult.notFound() = (throwable as? HttpException)?.response?.code == 404

    private fun online() = AppSettings.meteredConnection.value != null

    private companion object {
        val missing: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }
}
