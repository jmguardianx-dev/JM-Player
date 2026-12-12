package com.music.bitchord.playback.cast

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope

class CastStream(val url: String, val mimeType: String)

/** Told when the receiver changes something the session player reports as its own. */
interface CastSink {
    fun onRemotePlaybackChanged()
    fun onRemoteRouteChanged()
    fun onRemoteVolumeChanged()
}

/**
 * JM: Chromecast is deleted with the Cast framework. This stub is a receiver
 * that is never the speaker, so PlaybackService keeps BitChord's code and
 * always plays on the phone. Kept as JM Player's version by the upstream sync
 * (jm-sync-keep-ours.txt).
 */
@Suppress("UNUSED_PARAMETER")
class CastPlayback(
    scope: CoroutineScope,
    localPlayer: () -> ExoPlayer?,
    resolve: suspend (MediaItem) -> CastStream?,
    say: (Int) -> Unit,
) : RemoteSpeaker {
    override var sink: CastSink? = null
    override val active: Boolean = false
    var resumeHereOnEnd = false
    override val isPlaying: Boolean = false
    override val playWhenReady: Boolean = false
    override val playbackState: Int = Player.STATE_IDLE
    override val positionMs: Long = 0L
    override val durationMs: Long = C.TIME_UNSET
    override val deviceVolume: Int = 0
    override fun setVolume(fraction: Float) = Unit
    override fun play() = Unit
    override fun pause() = Unit
    override fun seekTo(positionMs: Long) = Unit
    fun release() = Unit
    override fun onLocalTransition(item: MediaItem?, reason: Int) = Unit
    override fun onLocalQueueChanged() = Unit
    override fun onLocalRepeatChanged(repeatMode: Int) = Unit
    override fun onLocalStartedPlaying(player: Player) = Unit

    companion object {
        fun mimeTypeOf(uri: Uri): String = "audio/mp4"
    }
}
