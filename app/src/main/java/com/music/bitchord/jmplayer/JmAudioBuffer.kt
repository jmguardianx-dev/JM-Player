package com.music.bitchord.jmplayer

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider

/**
 * How much finished audio waits between the player and the speaker.
 *
 * Where Android changes the playback speed itself (every float output), Media3
 * makes the buffer 8 times longer in case the song is played at 8x: about 4 s
 * instead of 0.5 s. Everything done to the sound (ReplayGain, equaliser) is
 * done before that buffer, so a change was heard about 4 s late. Room for
 * [MAX_SPEED] is enough: about 1 s at normal speed. The samples are the same.
 */
@OptIn(UnstableApi::class)
object JmAudioBuffer : DefaultAudioSink.AudioTrackBufferSizeProvider {
    private const val MAX_SPEED = 2.0

    private val stock = DefaultAudioTrackBufferSizeProvider.Builder().build()

    override fun getBufferSizeInBytes(
        minBufferSizeInBytes: Int,
        encoding: Int,
        outputMode: Int,
        pcmFrameSize: Int,
        sampleRate: Int,
        bitrate: Int,
        maxAudioTrackPlaybackSpeed: Double,
    ): Int = stock.getBufferSizeInBytes(
        minBufferSizeInBytes, encoding, outputMode, pcmFrameSize, sampleRate, bitrate,
        maxAudioTrackPlaybackSpeed.coerceAtMost(MAX_SPEED),
    )
}
