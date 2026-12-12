package com.music.bitchord.jmplayer

import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.playback.AudioRouting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmEqProfilesTest {
    @Test
    fun `a profile survives encoding`() {
        val profile = JmEqProfiles.Profile(
            enabled = true,
            mode = EqualizerMode.MANUAL,
            toneX = -2,
            toneY = 3,
            focused = true,
            balance = -0.25f,
            bands = listOf(1.5f, 0f, -3f, 0f, 2f, 0f, 4.5f),
        )
        assertEquals(profile, JmEqProfiles.Profile.decode(profile.encode()))
    }

    @Test
    fun `a damaged profile is ignored`() {
        assertNull(JmEqProfiles.Profile.decode("true|NOPE|1"))
    }

    @Test
    fun `the phone speaker is one profile, every other output is per device`() {
        assertEquals(
            JmEqProfiles.keyFor(AudioRouting.Kind.PHONE, "Pixel 8"),
            JmEqProfiles.keyFor(AudioRouting.Kind.PHONE, "System default"),
        )
        assertEquals("BLUETOOTH:WH-1000XM5", JmEqProfiles.keyFor(AudioRouting.Kind.BLUETOOTH, "WH-1000XM5"))
        assertEquals("USB:FiiO KA3", JmEqProfiles.keyFor(AudioRouting.Kind.USB, " FiiO KA3 "))
        assertEquals("WIRED:default", JmEqProfiles.keyFor(AudioRouting.Kind.WIRED, ""))
    }
}
