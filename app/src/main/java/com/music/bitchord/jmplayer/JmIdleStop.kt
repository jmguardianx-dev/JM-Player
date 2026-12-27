package com.music.bitchord.jmplayer

import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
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
 *
 * A timer inside the app isn't enough: with the music paused Android freezes
 * the app in the background, timers included. So the moment it goes idle an
 * alarm is set with Android ([JmIdleAlarm]), which wakes it to close. Times are
 * counted on the clock that runs while the phone sleeps. Main thread only.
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

    private const val KEY_LAST = "last_closed"

    private var job: Job? = null
    private var app: Application? = null
    private var player: () -> Player? = { null }
    private var stopService: (() -> Unit)? = null

    /** When the app went idle ([SystemClock.elapsedRealtime]); 0 while it's in use. */
    private var idleSince = 0L

    /** When it last closed itself (wall clock), for the Settings row; 0 for never. */
    fun lastClosed(): Long = prefs?.getLong(KEY_LAST, 0L) ?: 0L

    /** From Application.onCreate: tracks the app's screens. */
    fun install(app: Application) {
        this.app = app
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also {
            _minutes.value = it.getInt(KEY, DEFAULT_MINUTES)
        }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) { synchronized(activities) { activities += WeakReference(a) } }
            override fun onActivityStarted(a: Activity) { if (counts(a)) { started++; review() } }
            override fun onActivityStopped(a: Activity) { if (counts(a)) { started = (started - 1).coerceAtLeast(0); review() } }
            override fun onActivityDestroyed(a: Activity) {
                synchronized(activities) { activities.removeAll { it.get() == null || it.get() === a } }
            }
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        })
    }

    /**
     * The lock screen player comes up by itself with every wake of the phone,
     * so it isn't a sign of the app being used: counting it began the idle
     * time over with each glance at the clock.
     */
    private fun counts(a: Activity) = a !is com.music.bitchord.ui.lockscreen.LockScreenActivity

    fun setMinutes(value: Int) {
        _minutes.value = value
        prefs?.edit()?.putInt(KEY, value)?.apply()
        review()
    }

    /** Called by JM Player's background services while they work. */
    fun busy(name: String, on: Boolean) {
        synchronized(busy) { if (on) busy += name else busy -= name }
        review()
    }

    /**
     * From the playback service: looks once a minute whether the music has
     * stopped or started. Closing calls [stop] (the service's own stop).
     */
    fun attach(scope: CoroutineScope, player: () -> Player?, stop: () -> Unit) {
        job?.cancel()
        this.player = player
        stopService = stop
        job = scope.launch {
            while (true) {
                delay(CHECK_MS)
                review()
            }
        }
    }

    /** The playback service is going. The alarm stays: the app's screens may still need closing. */
    fun detach() {
        job?.cancel()
        job = null
        player = { null }
        stopService = null
    }

    /** Starts, keeps or drops the idle count, and closes the app once it's up. */
    internal fun review() {
        val limit = _minutes.value
        if (limit <= 0 || !isIdle(player())) {
            if (idleSince != 0L) { idleSince = 0L; alarm(null) }
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (idleSince == 0L) idleSince = now
        if (shouldClose(idleSince, now, limit)) close() else alarm(idleSince + limit * 60_000L)
    }

    /** From [JmIdleAlarm]. In a process Android has started just for the alarm there is nothing to close. */
    internal fun onAlarm() {
        alarmAt = 0L
        if (idleSince != 0L) review()
    }

    private fun close() {
        idleSince = 0L
        alarm(null)
        prefs?.edit()?.putLong(KEY_LAST, System.currentTimeMillis())?.apply()
        val stop = stopService
        closeScreens()
        stop?.invoke()
    }

    private var alarmAt = 0L

    private fun alarm(at: Long?) {
        val app = app ?: return
        if ((at ?: 0L) == alarmAt) return
        alarmAt = at ?: 0L
        runCatching {
            val manager = app.getSystemService(AlarmManager::class.java) ?: return
            val intent = PendingIntent.getBroadcast(
                app, 0, Intent(app, JmIdleAlarm::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (at == null) manager.cancel(intent)
            else manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, intent)
        }
    }

    private fun isIdle(p: Player?): Boolean {
        if (started > 0) return false
        if (synchronized(busy) { busy.isNotEmpty() }) return false
        return p == null || !p.isPlaying && !(p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
    }

    internal fun shouldClose(idleSince: Long, now: Long, limitMinutes: Int): Boolean =
        limitMinutes > 0 && idleSince > 0 && now - idleSince >= limitMinutes * 60_000L

    /** Screens left in the background hold the player open; close them, and their card in Recents. */
    private fun closeScreens() {
        val live = synchronized(activities) { activities.mapNotNull { it.get() } }
        live.forEach { runCatching { if (!it.isFinishing) it.finishAndRemoveTask() } }
    }
}

/** Android's wake-up call for [JmIdleStop]. */
class JmIdleAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = JmIdleStop.onAlarm()
}
