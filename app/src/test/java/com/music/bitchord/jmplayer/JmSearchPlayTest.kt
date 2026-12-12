package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmSearchPlayTest {
    @Test fun goesRightAfterThePlayingSong() = assertEquals(4, JmSearchPlay.target(10, 3, false))

    @Test fun goesFirstInAnEmptyQueue() = assertEquals(0, JmSearchPlay.target(0, -1, false))

    @Test fun lastSongPlayingAppendsAtTheEnd() = assertEquals(10, JmSearchPlay.target(10, 9, false))

    @Test fun theSongAlreadyPlayingIsNotAddedAgain() = assertNull(JmSearchPlay.target(10, 3, true))
}
