package com.music.bitchord.jmplayer

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * How long motion art takes to show, step by step, for the Performance page:
 * from the track asking for its clip, to the clip being found, to the video
 * player opening it, to its first frame on screen. Kept for this run only.
 */
object JmMotionTiming {
    data class Done(
        val title: String,
        /** A clip saved on the phone (else one streamed). */
        val saved: Boolean,
        val findMs: Long,
        val openMs: Long,
        val frameMs: Long,
    ) {
        val totalMs: Long get() = findMs + openMs + frameMs
    }

    private class Run(val title: String, val asked: Long) {
        var found = 0L
        var opened = 0L
        var saved = false
    }

    private const val KEEP = 10
    private const val STALE_MS = 60_000L
    private val asking = ConcurrentHashMap<String, Run>()
    private val byUrl = ConcurrentHashMap<String, Run>()
    private val _recent = MutableStateFlow<List<Done>>(emptyList())
    val recent: StateFlow<List<Done>> = _recent.asStateFlow()

    private fun now() = SystemClock.elapsedRealtime()

    /** A track asked for its clip ([key] is the song's store key). */
    fun asked(key: String, title: String) {
        val t = now()
        val prior = asking[key]
        if (prior == null || t - prior.asked > STALE_MS) asking[key] = Run(title, t)
    }

    /** The clip for [key] is known: [url], saved on the phone or not. */
    fun found(key: String, url: String, saved: Boolean) {
        val run = asking.remove(key) ?: return
        run.found = now()
        run.saved = saved
        byUrl[url] = run
    }

    /** The video player was given [url]. */
    fun opening(url: String) {
        byUrl[url]?.takeIf { it.opened == 0L }?.opened = now()
    }

    /** [url]'s first frame is on screen. */
    fun firstFrame(url: String) {
        val run = byUrl.remove(url) ?: return
        val t = now()
        val opened = if (run.opened == 0L) run.found else run.opened
        val done = Done(run.title, run.saved, run.found - run.asked, opened - run.found, t - opened)
        _recent.value = (listOf(done) + _recent.value).take(KEEP)
    }
}
