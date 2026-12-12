package com.music.bitchord.wear

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.playback.cast.NoSpeaker
import com.music.bitchord.playback.cast.RemoteSpeaker
import com.music.bitchord.widget.MediaWidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * JM: the Wear OS app is deleted. This stub keeps BitChord's WearBridge calls
 * in PlaybackService and the player compiling, and does nothing: there is never
 * a watch. Kept as JM Player's version by the upstream sync
 * (jm-sync-keep-ours.txt).
 */
object WearBridge {
    internal fun publish(context: Context, snapshot: MediaWidgetSnapshot, player: Player, playing: Boolean?) = Unit

    internal fun republish(context: Context, player: Player) = Unit

    private val _watchSession = MutableStateFlow(false)

    /** Never true: there is no watch. */
    val watchSession: StateFlow<Boolean> = _watchSession.asStateFlow()

    fun attachStreams(factory: DataSource.Factory?) = Unit

    private val _watchOutput = MutableStateFlow(WatchOutputState())

    /** Never available: there is no watch. */
    val watchOutput: StateFlow<WatchOutputState> = _watchOutput.asStateFlow()

    fun refreshWatchOutput(context: Context) = Unit

    fun selectWatchOutput() = Unit

    fun leaveWatchOutput() = Unit

    fun setWatchVolume(fraction: Float) = Unit

    @Suppress("UNUSED_PARAMETER")
    fun createSpeaker(
        context: Context,
        scope: CoroutineScope,
        localPlayer: () -> ExoPlayer?,
        onChanged: () -> Unit,
    ): RemoteSpeaker = NoSpeaker

    fun releaseSpeaker() = Unit
}
