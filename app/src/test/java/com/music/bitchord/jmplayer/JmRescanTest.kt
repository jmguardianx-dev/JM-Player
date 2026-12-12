package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class JmRescanTest {
    private val known = mapOf(
        "/m/same.mp3" to (100L to 10L),
        "/m/edited.mp3" to (100L to 10L),
        "/m/resized.mp3" to (100L to 10L),
        "/m/gone.mp3" to (100L to 10L),
        "/elsewhere/kept.mp3" to (100L to 10L),
    )
    private val disk = mapOf(
        "/m/same.mp3" to (100L to 10L),
        "/m/edited.mp3" to (250L to 10L),
        "/m/resized.mp3" to (100L to 12L),
        "/m/new.flac" to (300L to 5L),
        "/elsewhere/kept.mp3" to (100L to 10L),
    )

    @Test fun findsEditedNewAndGoneFilesOnly() {
        val onDisk = setOf("/m/same.mp3", "/m/edited.mp3", "/m/resized.mp3", "/m/new.flac")
        val out = JmRescan.changed(known, onDisk) { disk[it] }
        assertEquals(setOf("/m/edited.mp3", "/m/resized.mp3", "/m/new.flac", "/m/gone.mp3"), out.toSet())
    }
}
