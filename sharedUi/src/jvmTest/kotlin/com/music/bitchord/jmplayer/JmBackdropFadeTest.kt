package com.music.bitchord.jmplayer

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JmBackdropFadeTest {
    @Test fun shadeFadesWithThePicture() {
        assertEquals(0.6f, JmBackdropShade.over(0.6f, 0f, 0f), 0.0001f)
        assertEquals(0.3f, JmBackdropShade.over(0.6f, 0f, 0.5f), 0.0001f)
        assertEquals(0f, JmBackdropShade.over(0.6f, 0f, 1.2f), 0.0001f)
    }

    /** A clip swinging between white and black, a new colour every 200 ms into a 280 ms fade, at 120 Hz. */
    @Test fun quickClipNeverJumps() {
        var brightness = 1f
        var shade = JmBackdropShade.forBrightness(1f)
        var last = brightness * (1 - shade)
        repeat(6) { turn ->
            val next = if (turn % 2 == 0) 0f else 1f
            val nextShade = JmBackdropShade.forBrightness(next)
            val fromBrightness = brightness
            val fromShade = shade
            for (step in 0..24) {
                val t = step / 33.6f
                brightness = fromBrightness + (next - fromBrightness) * t
                shade = JmBackdropShade.over(fromShade, nextShade, t)
                val seen = brightness * (1 - shade)
                assertTrue(abs(seen - last) < 0.04f, "jumped from $last to $seen")
                last = seen
            }
        }
    }
}
