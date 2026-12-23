package com.music.bitchord.jmplayer

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Closes the app after it has sat idle in the background for a while
 * (Settings, default 30 minutes): nothing playing, no screen of the app
 * showing, and no background job (ReplayGain run, Download for offline,
 * update download). The queue and its place are saved by the player's own
 * shutdown, so the next start carries on where it was.
 */
object JmIdleStop {
    private const val PREFS = "jm_idle_stop"
    private const val KEY = "minutes"
    const val DEFAULT_MINUTES = 30
    val CHOICES = listOf(0, 15, 30, 60)
    private const val CHECK_MS = 60_000L

    private val _minutes = MutableStateFlow(DEFAULT_MINUTES)
    val minutes: StateFlow<Int> = _minutes.asStateFlow()
    private var prefs: android.content.SharedPreferences? = null

    /** Screens of the app started (on screen), and every live one. */
    private var started = 0
    private val activities = mutableListOf<WeakReference<Activity>>()

    /** Background services of JM Player that are at work. */
    private val busy = mutableSetOf<String>()

    private var job: Job? = null

    /** From Application.onCreate: tracks the app's screens. */
    fun install(app: Application) {
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also {
            _minutes.value = it.getInt(KEY, DEFAULT_MINUTES)
        }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) { synchronized(activities) { activities += WeakReference(a) } }
            override fun onActivityStarted(a: Activity) { started++ }
            override fun onActivityStopped(a: Activity) { started = (started - 1).coerceAtLeast(0) }
            override fun onActivityDestroyed(a: Activity) {
                synchronized(activities) { activities.removeAll { it.get() == null || it.get() === a } }
            }
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        })
    }

    fun setMinutes(value: Int) {
        _minutes.value = value
        prefs?.edit()?.putInt(KEY, value)?.apply()
    }

    /** Called by JM Player's background services while they work. */
    fun busy(name: String, on: Boolean) = synchronized(busy) { if (on) busy += name else busy -= name }

    /**
     * From the playback service: checks once a minute, and after [minutes] of
     * idle closes the app's screens and calls [stop] (the service's own stop).
     */
    fun attach(scope: CoroutineScope, player: () -> Player?, stop: () -> Unit) {
        job?.cancel()
        job = scope.launch {
            var idleSince = 0L
            while (true) {
                delay(CHECK_MS)
                val limit = _minutes.value
                val idle = limit > 0 && isIdle(player())
                val now = System.currentTimeMillis()
                if (!idle) { idleSince = 0L; continue }
                if (idleSince == 0L) idleSince = now
                if (shouldClose(idleSince, now, limit)) {
                    closeScreens()
                    stop()
                    return@launch
                }
            }
        }
    }

    fun detach() { job?.cancel(); job = null }

    private fun isIdle(p: Player?): Boolean {
        if (started > 0) return false
        if (synchronized(busy) { busy.isNotEmpty() }) return false
        return p == null || !p.isPlaying && !(p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
    }

    internal fun shouldClose(idleSince: Long, now: Long, limitMinutes: Int): Boolean =
        limitMinutes > 0 && idleSince > 0 && now - idleSince >= limitMinutes * 60_000L

    /** Screens left in the background hold the player open; close them. */
    private fun closeScreens() {
        val live = synchronized(activities) { activities.mapNotNull { it.get() } }
        live.forEach { runCatching { if (!it.isFinishing) it.finish() } }
    }
}
