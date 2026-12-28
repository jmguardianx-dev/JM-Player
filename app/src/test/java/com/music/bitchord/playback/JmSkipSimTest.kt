package com.music.bitchord.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

/** [CrossfadeController.skip] over two simulated players: who plays what, and how loud. */
@OptIn(ExperimentalCoroutinesApi::class)
class JmSkipSimTest {
    private class Fake(val name: String) {
        var items = listOf<MediaItem>(); var index = 0; var pos = 0L; var vol = 1f
        var pwr = false; var state = Player.STATE_IDLE; var stops = 0
        val listeners = mutableListOf<Player.Listener>()
        val player = Proxy.newProxyInstance(ExoPlayer::class.java.classLoader, arrayOf(ExoPlayer::class.java)) { self, m, a ->
            when (m.name) {
                "addListener" -> { listeners += a[0] as Player.Listener; null }
                "removeListener" -> { listeners -= a[0] as Player.Listener; null }
                "getMediaItemCount" -> items.size
                "getMediaItemAt" -> items[a[0] as Int]
                "getCurrentMediaItem" -> items.getOrNull(index)
                "getCurrentMediaItemIndex" -> index
                "getNextMediaItemIndex" -> if (index + 1 < items.size) index + 1 else -1
                "hasNextMediaItem" -> index + 1 < items.size
                "getCurrentPosition" -> pos
                "getCurrentTimeline" -> androidx.media3.common.Timeline.EMPTY
                "getDuration" -> 200_000L
                "getVolume" -> vol
                "setVolume" -> { vol = a[0] as Float; null }
                "getPlayWhenReady" -> pwr
                "setPlayWhenReady" -> { pwr = a[0] as Boolean; null }
                "getPlaybackState" -> state
                "isPlaying" -> pwr && state == Player.STATE_READY
                "prepare" -> { state = Player.STATE_BUFFERING; null }
                "stop" -> { state = Player.STATE_IDLE; stops++; null }
                "setMediaItems" -> { @Suppress("UNCHECKED_CAST") (a[0] as List<MediaItem>).let { items = it }; index = a[1] as Int; pos = a[2] as Long; null }
                "seekTo" -> { index = a[0] as Int; pos = a[1] as Long; state = if (state == Player.STATE_IDLE) state else Player.STATE_BUFFERING; bailOnSeek(); null }
                "getRepeatMode" -> 0
                "getSkipSilenceEnabled", "getShuffleModeEnabled", "getPauseAtEndOfMediaItems" -> false
                "getPlaybackParameters" -> PlaybackParameters.DEFAULT
                "equals" -> self === a[0]
                "hashCode" -> name.hashCode()
                "toString" -> name
                else -> null
            }
        } as ExoPlayer
        fun bailOnSeek() = listeners.toList().forEach { it.onMediaItemTransition(items.getOrNull(index), Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) }
    }

    private val a = Fake("A"); private val b = Fake("B")
    private var session = a
    private fun other() = if (session === a) b else a
    private fun TestScope.controller() = CrossfadeController(
        scope = backgroundScope, active = { session.player }, standby = { other().player }, onHandoff = { _, _ -> fail("not a natural handoff") },
        onSkipHandoff = { out, into -> assertSame(session.player, out); session = other(); assertSame(session.player, into) },
    )
    private fun next(c: CrossfadeController) = c.skip(session.player, true) { (it as ExoPlayer).seekTo(it.currentMediaItemIndex + 1, 0L) }
    private fun TestScope.step(ms: Long) { var left = ms; while (left > 0) { android.os.SystemClock.now += 10; advanceTimeBy(10); runCurrent(); left -= 10 } }

    @Before fun set() {
        AppSettings.crossfadeSeconds.value = 6
        a.items = List(6) { MediaItem.Builder().setMediaId("s$it").build() }
        a.pwr = true; a.state = Player.STATE_READY; a.pos = 60_000
        android.os.SystemClock.now = 100_000
    }
    @After fun reset() { AppSettings.crossfadeSeconds.value = 0 }

    @Test fun oneSkipFadesOverTwoSecondsOnceTheNewSongSounds() = runTest {
        val c = controller(); c.start(); runCurrent()
        next(c)
        assertSame(b, session); assertEquals(1, b.index); assertEquals(0, a.index); assertEquals(0L, b.pos)
        assertTrue(c.isTransitioning())
        step(500); assertEquals("old song waits for the new", 1f, a.vol, .001f); assertEquals(0f, b.vol, .001f)
        b.state = Player.STATE_READY
        step(1_000); assertTrue(a.vol in .3f..0.7f && b.vol in .3f..0.7f)
        step(1_150); assertFalse(c.isTransitioning()); assertEquals(1f, b.vol, .001f); assertEquals(1, a.stops)
        assertEquals(1, b.index); assertTrue(b.pwr)
    }

    @Test fun quickSkipsKeepTheFirstSongFadingAndLandOnTheLast() = runTest {
        val c = controller(); c.start(); runCurrent()
        next(c); step(200); next(c); step(200); next(c)
        assertSame(b, session); assertEquals(3, b.index); assertEquals(0, a.index); assertEquals(1f, a.vol, .001f)
        b.state = Player.STATE_READY; step(500)
        assertFalse(c.isTransitioning()); assertEquals(1f, b.vol, .001f); assertEquals(1, a.stops)
    }

    @Test fun aSkipLateInTheFadeFadesTheNewerSong() = runTest {
        val c = controller(); c.start(); runCurrent()
        next(c); b.state = Player.STATE_READY; step(1_600); val was = b.vol; assertTrue(was > a.vol)
        next(c)
        assertSame(a, session); assertEquals(2, a.index); assertEquals(1, b.index); assertEquals(was, b.vol, .001f)
        a.state = Player.STATE_READY; step(500)
        assertFalse(c.isTransitioning()); assertEquals(1f, a.vol, .001f); assertEquals(1, b.stops)
    }

    @Test fun pauseHoldsTheFadeAndStopsBoth() = runTest {
        val c = controller(); c.start(); runCurrent()
        next(c); b.state = Player.STATE_READY; step(600); val v = a.vol
        b.pwr = false; step(3_000); assertFalse(a.pwr); assertEquals(v, a.vol, .05f); assertTrue(c.isTransitioning())
        b.pwr = true; step(1_600); assertFalse(c.isTransitioning()); assertEquals(1f, b.vol, .001f)
    }

    @Test fun aSeekInTheNewSongEndsTheFadeAndNeverResumesTheOld() = runTest {
        val c = controller(); c.start(); runCurrent()
        next(c); b.state = Player.STATE_READY; step(300)
        b.bailOnSeek(); step(200)
        assertFalse(c.isTransitioning()); assertEquals(1f, b.vol, .001f); assertEquals(1, a.stops)
    }

    @Test fun noFadeWhenPausedOrTurnedOff() = runTest {
        val c = controller(); c.start(); runCurrent()
        a.pwr = false; next(c); assertSame(a, session); assertEquals(1, a.index)
        a.pwr = true; a.state = Player.STATE_READY; AppSettings.crossfadeSeconds.value = 0
        next(c); assertSame(a, session); assertEquals(2, a.index); assertFalse(c.isTransitioning())
    }

    @Test fun aSongThatNeverLoadsStillLetsTheOldOneGo() = runTest {
        val c = controller(); c.start(); runCurrent()
        next(c); step(3_800)
        assertFalse(c.isTransitioning()); assertEquals(1, a.stops); assertEquals(1f, b.vol, .001f)
    }

    @Test fun aSongEndingInSilenceIsFadedBeforeTheSilence() = runTest {
        // Heard until 190 s of a 200 s file; the next song opens with 2 s of silence.
        val c = CrossfadeController(
            scope = backgroundScope, active = { session.player }, standby = { other().player },
            onHandoff = { _, into -> session = other(); assertSame(session.player, into) },
            soundEdges = { item, _ ->
                if (item.mediaId == "s0") com.music.bitchord.jmplayer.JmSoundEdges.Edges(0L, 190_000L)
                else com.music.bitchord.jmplayer.JmSoundEdges.Edges(2_000L, 200_000L)
            },
        )
        a.pos = 178_000; c.start(); runCurrent()
        var startedAt = 0L
        while (a.pos < 196_000) {
            if (b.state == Player.STATE_BUFFERING) b.state = Player.STATE_READY
            step(10); if (a.pwr) a.pos += 10
            if (b.pwr && b.state == Player.STATE_READY) { if (startedAt == 0L) { startedAt = a.pos; assertEquals(2_000L, b.pos) }; b.pos += 10 }
            if (a.stops > 0) break
        }
        assertEquals(184_000.0, startedAt.toDouble(), 300.0)
        assertEquals("the old song is gone when its sound ends", 190_000.0, a.pos.toDouble(), 400.0)
        assertSame(b, session); assertEquals(1f, b.vol, .001f)
    }
}
