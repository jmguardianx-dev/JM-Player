package com.music.bitchord.jmplayer

import androidx.media3.common.C
import androidx.media3.exoplayer.audio.DefaultAudioSink
import org.junit.Assert.assertEquals
import org.junit.Test

class JmAudioBufferTest {
    private val frame = 8 // stereo float
    private val rate = 48_000

    private fun seconds(speed: Double, provider: DefaultAudioSink.AudioTrackBufferSizeProvider = JmAudioBuffer) =
        provider.getBufferSizeInBytes(
            rate * frame / 25, C.ENCODING_PCM_FLOAT, DefaultAudioSink.OUTPUT_MODE_PCM, frame, rate, -1, speed,
        ).toDouble() / (rate * frame)

    @Test
    fun `float output holds one second where Media3 holds four`() {
        assertEquals(4.0, seconds(8.0, DefaultAudioSink.AudioTrackBufferSizeProvider.DEFAULT), 0.01)
        assertEquals(1.0, seconds(8.0), 0.01)
    }

    @Test
    fun `16-bit output is as before`() = assertEquals(0.5, seconds(1.0), 0.01)
}
