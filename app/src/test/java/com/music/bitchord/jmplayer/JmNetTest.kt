package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmNetTest {
    @Test
    fun switchedOffIntegrationsAreAlwaysRefused() {
        listOf(
            "discord.com", "gateway.discord.gg", "cdn.discordapp.com", "ws.audioscrobbler.com", "libre.fm",
            "api.listenbrainz.org", "bitchord.kushagrasingh.in", "accounts.spotify.com", "api.spotify.com", "accounts.google.com",
        ).forEach { assertTrue(it, JmNet.alwaysOff(it)) }
    }

    @Test
    fun everythingElseFollowsTheOnlineSwitch() {
        listOf(
            "music.youtube.com", "rr1---sn-abc.googlevideo.com", "lrclib.net", "itunes.apple.com", "open.spotify.com",
            "spclient.wg.spotify.com", "api.github.com", "notdiscord.com",
        ).forEach { assertFalse(it, JmNet.alwaysOff(it)) }
    }

    @Test
    fun featuresAreNamedByHost() {
        assertEquals("YouTube", JmNet.featureOf("rr3---sn-x.googlevideo.com", "/videoplayback"))
        assertEquals("Lyrics", JmNet.featureOf("lrclib.net", "/api/get"))
        assertEquals("Check for updates", JmNet.featureOf("api.github.com", "/repos/x/releases/latest"))
        assertEquals("Discord", JmNet.featureOf("gateway.discord.gg", "/"))
        assertEquals("Scrobbling", JmNet.featureOf("ws.audioscrobbler.com", "/2.0/"))
        assertEquals("Motion art (Spotify)", JmNet.featureOf("open.spotify.com", "/"))
        assertEquals("Other", JmNet.featureOf("example.org", "/"))
    }
}
