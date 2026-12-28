package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class JmReplayGainTest {

    private fun le32(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write(v shr 8 and 0xFF); out.write(v shr 16 and 0xFF); out.write(v shr 24 and 0xFF)
    }

    private fun vorbis(vararg comments: String): ByteArray {
        val out = ByteArrayOutputStream()
        val vendor = "reference libFLAC 1.4.3".toByteArray()
        le32(out, vendor.size); out.write(vendor)
        le32(out, comments.size)
        comments.forEach { c -> val b = c.toByteArray(); le32(out, b.size); out.write(b) }
        return out.toByteArray()
    }

    private fun block(out: ByteArrayOutputStream, type: Int, body: ByteArray, last: Boolean) {
        out.write((if (last) 0x80 else 0) or type)
        out.write(body.size shr 16 and 0xFF); out.write(body.size shr 8 and 0xFF); out.write(body.size and 0xFF)
        out.write(body)
    }

    private fun flac(comments: ByteArray?, id3: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream()
        if (id3) {
            out.write("ID3".toByteArray()); out.write(byteArrayOf(4, 0, 0, 0, 0, 0, 20)); out.write(ByteArray(20))
        }
        out.write("fLaC".toByteArray())
        block(out, 0, ByteArray(34), last = false) // STREAMINFO
        block(out, 6, ByteArray(5000), last = comments == null) // PICTURE, skipped
        if (comments != null) block(out, 4, comments, last = true)
        out.write(ByteArray(100)) // audio frames
        return out.toByteArray()
    }

    @Test
    fun `reads all four ReplayGain tags`() {
        val tags = JmReplayGain.readFlacTags(
            ByteArrayInputStream(
                flac(
                    vorbis(
                        "TITLE=Song",
                        "REPLAYGAIN_TRACK_GAIN=-7.85 dB",
                        "replaygain_track_peak=0.988525",
                        "REPLAYGAIN_ALBUM_GAIN=+1.20 dB",
                        "REPLAYGAIN_ALBUM_PEAK=0.5",
                    ),
                ),
            ),
        )!!
        assertEquals(-7.85, tags.trackGainDb!!, 1e-9)
        assertEquals(0.988525, tags.trackPeak!!, 1e-9)
        assertEquals(1.20, tags.albumGainDb!!, 1e-9)
        assertEquals(0.5, tags.albumPeak!!, 1e-9)
    }

    @Test
    fun `skips an ID3 header and copes with no tags`() {
        val tagged = JmReplayGain.readFlacTags(ByteArrayInputStream(flac(vorbis("REPLAYGAIN_TRACK_GAIN=-3 dB"), id3 = true)))!!
        assertEquals(-3.0, tagged.trackGainDb!!, 1e-9)
        val none = JmReplayGain.readFlacTags(ByteArrayInputStream(flac(null)))!!
        assertNull(none.trackGainDb)
    }

    @Test
    fun `not a FLAC gives null`() {
        assertNull(JmReplayGain.readFlacTags(ByteArrayInputStream("OggS and more bytes".toByteArray())))
    }

    @Test
    fun `track and album modes pick their gain and fall back to the other`() {
        val both = JmReplayGain.Tags(trackGainDb = -6.0, albumGainDb = -4.0)
        assertEquals(-6.0, JmReplayGain.gainDbFor(both, JmReplayGain.Mode.TRACK)!!, 1e-9)
        assertEquals(-4.0, JmReplayGain.gainDbFor(both, JmReplayGain.Mode.ALBUM)!!, 1e-9)
        assertEquals(-6.0, JmReplayGain.gainDbFor(JmReplayGain.Tags(trackGainDb = -6.0), JmReplayGain.Mode.ALBUM)!!, 1e-9)
        assertNull(JmReplayGain.gainDbFor(both, JmReplayGain.Mode.OFF))
        assertNull(JmReplayGain.gainDbFor(JmReplayGain.Tags(), JmReplayGain.Mode.TRACK))
    }

    @Test
    fun `a positive gain is held back so the peak does not clip`() {
        // Peak 0.5 leaves 6.02 dB of headroom; a +9 dB tag is cut to that.
        val tags = JmReplayGain.Tags(trackGainDb = 9.0, trackPeak = 0.5)
        assertEquals(6.0206, JmReplayGain.gainDbFor(tags, JmReplayGain.Mode.TRACK)!!, 1e-3)
        // A cut needs no headroom.
        assertEquals(-5.0, JmReplayGain.gainDbFor(JmReplayGain.Tags(-5.0, 1.0), JmReplayGain.Mode.TRACK)!!, 1e-9)
    }

    @Test
    fun `parses tag number spellings`() {
        assertEquals(-6.2, JmReplayGain.parseNumber(" -6.20 dB")!!, 1e-9)
        assertEquals(1.5, JmReplayGain.parseNumber("+1.5")!!, 1e-9)
        assertEquals(-2.5, JmReplayGain.parseNumber("-2,5 dB")!!, 1e-9)
        assertNull(JmReplayGain.parseNumber("loud"))
    }

    /** Tag to sound: a -6 dB track gain read from the comments halves the samples the DSP plays. */
    @Test
    fun trackGainTagScalesTheAudio() {
        val tags = JmReplayGain.parseVorbisComments(vorbis("REPLAYGAIN_TRACK_GAIN=-6.02 dB", "REPLAYGAIN_TRACK_PEAK=0.99"))
        val mb = (JmReplayGain.gainDbFor(tags, JmReplayGain.Mode.TRACK)!! * 100).let(Math::round).toInt()
        val linear = Math.pow(10.0, mb / 2000.0).toFloat() // as PlaybackService.loudnessGainFor
        val frames = 4096
        val block = com.music.bitchord.playback.audio.AudioBlock(channelCount = 2, capacityFrames = frames)
        for (i in 0 until frames * 2) block.samples[i] = if (i % 4 < 2) 0.8f else -0.8f
        block.setFrameCount(frames)
        com.music.bitchord.playback.LoudnessProcessor().apply {
            gainFor = { linear }
            configure(44_100, 2)
            track("song", null)
        }.process(block)
        assertEquals(0.4f, block.samples.take(frames * 2).maxOf { kotlin.math.abs(it) }, 0.01f)
    }

    /** A positive gain is held to the peak's headroom, so a loud master is not boosted at all. */
    @Test
    fun boostIsHeldToThePeak() {
        val tags = JmReplayGain.parseVorbisComments(vorbis("REPLAYGAIN_TRACK_GAIN=+4.00 dB", "REPLAYGAIN_TRACK_PEAK=1.0"))
        assertEquals(0.0, JmReplayGain.gainDbFor(tags, JmReplayGain.Mode.TRACK)!!, 0.001)
    }

    @Test
    fun `a gain read before playing is there at once and survives a tag write until read again`() {
        val id = "content://media/external/audio/media/9001"
        assertNull(JmReplayGain.gainMb(id))
        JmReplayGain.read(id) { ByteArrayInputStream(flac(vorbis("REPLAYGAIN_TRACK_GAIN=-7.85 dB"))) }
        assertEquals(-785, JmReplayGain.gainMb(id))
        JmReplayGain.forgetAll()
        assertEquals(-785, JmReplayGain.gainMb(id))
        JmReplayGain.read(id) { ByteArrayInputStream(flac(vorbis("REPLAYGAIN_TRACK_GAIN=-3.00 dB"))) }
        assertEquals(-300, JmReplayGain.gainMb(id))
    }
}
