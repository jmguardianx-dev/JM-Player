package com.music.bitchord.jmplayer

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * What JM Player itself uses, for the Performance page in About.
 *
 * Costs nothing worth measuring: there is no timer and no service. The
 * figures are read when the app goes to or comes back from the background
 * (a few cheap reads of the process's own counters), and every two seconds
 * only while the Performance page is open. When the app isn't running there
 * is no process, so nothing is read at all. The figures for this run are
 * forgotten when the app closes; each stretch also goes into [JmPerfLog],
 * the by-day history.
 *
 * Android only lets its own battery screen split battery use by app. What
 * can be shown here is how far the phone's battery fell while JM Player was
 * running, split by on screen and in the background, with a button to
 * Android's own page for the app.
 */
@OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
object JmPerf {
    class Snapshot(
        val pssKb: Long,
        val peakPssKb: Long,
        val javaKb: Long,
        val nativeKb: Long,
        val deviceKb: Long,
        val runMs: Long,
        val foregroundMs: Long,
        val backgroundMs: Long,
        val cpuMs: Long,
        val cpuForegroundMs: Long,
        val cpuBackgroundMs: Long,
        val batteryNow: Int?,
        val batteryUsed: Int,
        val batteryForeground: Int,
        val batteryBackground: Int,
        val charged: Boolean,
        val cores: Int,
    )

    private var started = 0
    private var app: Context? = null

    // Totals for the closed stretches; the open one is added when read.
    private var stretchStart = SystemClock.elapsedRealtime()
    private var stretchCpu = Process.getElapsedCpuTime()
    private var stretchBattery: Int? = null
    private var foregroundMs = 0L
    private var backgroundMs = 0L
    private var cpuForegroundMs = 0L
    private var cpuBackgroundMs = 0L
    private var batteryForeground = 0
    private var batteryBackground = 0
    private var charged = false
    @Volatile private var peakPssKb = 0L

    fun start(application: Application) {
        app = application
        stretchBattery = battery(application)?.first
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (started++ == 0) closeStretch(wasForeground = false)
            }
            override fun onActivityStopped(activity: Activity) {
                if (--started == 0) closeStretch(wasForeground = true)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private val ioScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /** Ends the stretch that was on screen ([wasForeground]) or in the background, and starts the other. */
    @Synchronized
    private fun closeStretch(wasForeground: Boolean, sampleMemory: Boolean = wasForeground) {
        val now = SystemClock.elapsedRealtime()
        val wallEnd = System.currentTimeMillis()
        val cpu = Process.getElapsedCpuTime()
        val context = app
        val level = context?.let(::battery)
        val ms = now - stretchStart
        val cpuUsed = cpu - stretchCpu
        if (wasForeground) {
            foregroundMs += ms; cpuForegroundMs += cpuUsed
        } else {
            backgroundMs += ms; cpuBackgroundMs += cpuUsed
        }
        val drop = batteryDrop(level)
        if (wasForeground) batteryForeground += drop else batteryBackground += drop
        stretchStart = now
        stretchCpu = cpu
        stretchBattery = level?.first
        // Off the main thread: reading memory and writing the day log can take a few milliseconds.
        if (context != null) ioScope.launch {
            JmPerfLog.init(context)
            JmPerfLog.add(wallEnd - ms, wallEnd, wasForeground, cpuUsed, drop.toFloat())
            if (sampleMemory) samplePss()
            JmPerfLog.save()
        }
    }

    /**
     * Hands the stretch so far to the day log without changing anything else:
     * at each song change, when the player closes, and every half minute while
     * the Performance page is open. Nothing runs on a timer otherwise.
     */
    fun checkpoint() {
        if (app != null) closeStretch(wasForeground = started > 0, sampleMemory = false)
    }

    /** Battery fallen since the stretch began; a phone on charge counts nothing. */
    private fun batteryDrop(level: Pair<Int, Boolean>?): Int {
        val from = stretchBattery ?: return 0
        val (now, plugged) = level ?: return 0
        if (plugged) { charged = true; return 0 }
        return (from - now).coerceAtLeast(0)
    }

    private fun samplePss(): Long {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        val pss = info.totalPss.toLong()
        if (pss > peakPssKb) peakPssKb = pss
        JmPerfLog.peak(pss)
        return pss
    }

    private fun battery(context: Context): Pair<Int, Boolean>? = runCatching {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return null
        (level * 100 / scale) to (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }.getOrNull()

    fun snapshot(context: Context): Snapshot {
        // Sample PSS outside the lock so activity start/stop callbacks never block behind Debug.getMemoryInfo.
        val pss = samplePss()
        val level = battery(context)
        val mem = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mem)
        val rt = Runtime.getRuntime()
        val now = SystemClock.elapsedRealtime()
        val cpu = Process.getElapsedCpuTime()
        return synchronized(this) {
            val foreground = started > 0
            val openDrop = batteryDrop(level)
            val openMs = now - stretchStart
            val openCpu = cpu - stretchCpu
            val fgMs = foregroundMs + if (foreground) openMs else 0
            val bgMs = backgroundMs + if (foreground) 0 else openMs
            val fgBattery = batteryForeground + if (foreground) openDrop else 0
            val bgBattery = batteryBackground + if (foreground) 0 else openDrop
            Snapshot(
                pssKb = pss,
                peakPssKb = peakPssKb,
                javaKb = (rt.totalMemory() - rt.freeMemory()) / 1024,
                nativeKb = Debug.getNativeHeapAllocatedSize() / 1024,
                deviceKb = mem.totalMem / 1024,
                runMs = now - Process.getStartElapsedRealtime(),
                foregroundMs = fgMs,
                backgroundMs = bgMs,
                cpuMs = cpu,
                cpuForegroundMs = cpuForegroundMs + if (foreground) openCpu else 0,
                cpuBackgroundMs = cpuBackgroundMs + if (foreground) 0 else openCpu,
                batteryNow = level?.first,
                batteryUsed = fgBattery + bgBattery,
                batteryForeground = fgBattery,
                batteryBackground = bgBattery,
                charged = charged || level?.second == true,
                cores = rt.availableProcessors(),
            )
        }
    }

    fun mb(kb: Long): String = if (kb >= 1024 * 1024) "%.1f GB".format(Locale.ROOT, kb / 1048576f) else "%d MB".format(kb / 1024)

    fun duration(ms: Long): String {
        val s = ms / 1000
        return when {
            s >= 3600 -> "%d h %d min".format(s / 3600, s / 60 % 60)
            s >= 60 -> "%d min %d s".format(s / 60, s % 60)
            else -> "$s s"
        }
    }

    /** CPU time as a share of one core over [wallMs]. */
    fun load(cpuMs: Long, wallMs: Long): String =
        if (wallMs <= 0) "0%" else "%.1f%%".format(Locale.ROOT, cpuMs * 100f / wallMs)
}

/** About > Performance. */
@Composable
internal fun JmPerformanceScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var snap by remember { mutableStateOf<JmPerf.Snapshot?>(null) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            // Refreshed only while this page is visible; the day log gets the time so far every half minute.
            var tick = 0
            while (true) {
                if (tick++ % 15 == 0) JmPerf.checkpoint()
                snap = withContext(Dispatchers.Default) { JmPerf.snapshot(context.applicationContext) }
                delay(2000)
            }
        }
    }
    JmPage(stringResource(R.string.jm_perf_title), onDone) {
        val s = snap ?: return@JmPage
        item(key = "hero") {
            Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                            JmRing(s.pssKb.toFloat() / s.deviceKb.coerceAtLeast(1), JmTint.Blue, Modifier.fillMaxSize())
                            Text("%.1f%%".format(Locale.ROOT, s.pssKb * 100f / s.deviceKb.coerceAtLeast(1)),
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(JmPerf.mb(s.pssKb), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.jm_perf_ram_of, JmPerf.mb(s.deviceKb)), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.jm_perf_running_for, JmPerf.duration(s.runMs)), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        item(key = "history") {
            Box(Modifier.jmAppear(1)) { JmPerfHistory() }
        }
        item(key = "memory") {
            Column(Modifier.jmAppear(2)) {
                JmHeader(stringResource(R.string.jm_perf_this_run_memory))
                JmCard {
                    PerfRow(R.string.jm_perf_ram_now, JmPerf.mb(s.pssKb))
                    JmDivider(16.dp)
                    PerfRow(R.string.jm_perf_ram_peak, JmPerf.mb(maxOf(s.peakPssKb, s.pssKb)))
                    JmDivider(16.dp)
                    PerfRow(R.string.jm_perf_ram_java, JmPerf.mb(s.javaKb))
                    JmDivider(16.dp)
                    PerfRow(R.string.jm_perf_ram_native, JmPerf.mb(s.nativeKb))
                }
            }
        }
        item(key = "cpu") {
            Column(Modifier.jmAppear(3)) {
                JmHeader(stringResource(R.string.jm_perf_this_run_cpu))
                JmCard {
                    PerfRow(R.string.jm_perf_cpu_total, JmPerf.duration(s.cpuMs), JmPerf.load(s.cpuMs, s.runMs))
                    JmDivider(16.dp)
                    PerfRow(R.string.jm_perf_on_screen, JmPerf.duration(s.cpuForegroundMs), JmPerf.load(s.cpuForegroundMs, s.foregroundMs))
                    JmDivider(16.dp)
                    PerfRow(R.string.jm_perf_background, JmPerf.duration(s.cpuBackgroundMs), JmPerf.load(s.cpuBackgroundMs, s.backgroundMs))
                }
                JmFooter(stringResource(R.string.jm_perf_cpu_foot))
            }
        }
        item(key = "battery") {
            Column(Modifier.jmAppear(4)) {
                JmHeader(stringResource(R.string.jm_perf_this_run_battery))
                JmCard {
                    s.batteryNow?.let { PerfRow(R.string.jm_perf_battery_now, "$it%") ; JmDivider(16.dp) }
                    PerfRow(R.string.jm_perf_battery_fell, "${s.batteryUsed}%", JmPerf.duration(s.runMs))
                    JmDivider(16.dp)
                    PerfRow(R.string.jm_perf_on_screen, "${s.batteryForeground}%", JmPerf.duration(s.foregroundMs))
                    JmDivider(16.dp)
                    PerfRow(R.string.jm_perf_background, "${s.batteryBackground}%", JmPerf.duration(s.backgroundMs))
                    JmDivider(16.dp)
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        JmIconTile(SfIcons.Info, JmTint.Green, 26.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.jm_perf_battery_android), style = MaterialTheme.typography.bodyLarge, color = JmTint.Blue)
                    }
                }
                JmFooter(stringResource(if (s.charged) R.string.jm_perf_battery_foot_charged else R.string.jm_perf_battery_foot))
            }
        }
        item(key = "motion") {
            val starts by JmMotionTiming.recent.collectAsStateWithLifecycle()
            Column(Modifier.jmAppear(5)) {
                JmHeader(stringResource(R.string.jm_perf_motion))
                JmCard {
                    if (starts.isEmpty()) {
                        Text(stringResource(R.string.jm_perf_motion_none), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp))
                    }
                    starts.forEachIndexed { i, d ->
                        if (i > 0) JmDivider(16.dp)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(d.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    stringResource(
                                        R.string.jm_perf_motion_steps,
                                        stringResource(if (d.saved) R.string.jm_perf_motion_saved else R.string.jm_perf_motion_streamed),
                                        secs(d.findMs), secs(d.openMs), secs(d.frameMs),
                                    ),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(secs(d.totalMs), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                                color = if (d.totalMs > 2_000) JmTint.Orange else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                JmFooter(stringResource(R.string.jm_perf_motion_foot))
            }
        }
        item(key = "how") {
            Box(Modifier.jmAppear(6).padding(bottom = 24.dp)) { JmFooter(stringResource(R.string.jm_perf_how)) }
        }
    }
}

@Composable
private fun PerfRow(label: Int, value: String, detail: String? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private fun secs(ms: Long): String = "%.1f s".format(Locale.ROOT, ms.coerceAtLeast(0) / 1000f)
