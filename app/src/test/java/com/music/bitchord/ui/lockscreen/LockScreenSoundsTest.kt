package com.music.bitchord.ui.lockscreen

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenSoundsTest {
    @Test fun playingOrBufferingShows() {
        assertTrue(LockScreenController.sounds(3, true, Player.STATE_READY))
        assertTrue(LockScreenController.sounds(3, true, Player.STATE_BUFFERING))
    }

    @Test fun pausedFinishedOrEmptyDoesNot() {
        assertFalse(LockScreenController.sounds(3, false, Player.STATE_READY))
        assertFalse(LockScreenController.sounds(3, true, Player.STATE_ENDED))
        assertFalse(LockScreenController.sounds(3, true, Player.STATE_IDLE))
        assertFalse(LockScreenController.sounds(0, true, Player.STATE_READY))
    }
}
