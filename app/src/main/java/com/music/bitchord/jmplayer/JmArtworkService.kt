package com.music.bitchord.jmplayer

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.music.bitchord.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps a Download for offline run ([JmArtwork]) going when Settings or the
 * app is left or the phone is locked, as [JmLoudnessService] does for
 * ReplayGain: a foreground service with a progress notification and Stop. It
 * also holds the CPU and Wi-Fi awake for the run, so a locked phone doesn't
 * sleep or drop Wi-Fi half way. It does no work itself.
 */
class JmArtworkService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        JmIdleStop.busy("JmArtworkService", true) // keeps the idle close away while this works
        channel()
        promote(JmArtwork.progress.value)
        hold()
        scope.launch {
            var lastNotifyMs = 0L
            JmArtwork.progress.collectLatest { p ->
                if (p == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    val now = android.os.SystemClock.elapsedRealtime()
                    val wait = 500L - (now - lastNotifyMs)
                    if (wait > 0 && lastNotifyMs != 0L) kotlinx.coroutines.delay(wait)
                    lastNotifyMs = android.os.SystemClock.elapsedRealtime()
                    runCatching { getSystemService(NotificationManager::class.java)?.notify(ID, build(p)) }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promote(JmArtwork.progress.value)
        if (intent?.action == ACTION_STOP) JmArtwork.stop()
        if (JmArtwork.progress.value == null) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        JmIdleStop.busy("JmArtworkService", false)
        scope.cancel()
        release()
        super.onDestroy()
    }

    @SuppressLint("WakelockTimeout")
    @Suppress("DEPRECATION")
    private fun hold() {
        runCatching {
            wake = getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JMPlayer:offline")
                ?.apply { setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L) }
        }
        runCatching {
            wifi = applicationContext.getSystemService(WifiManager::class.java)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "JMPlayer:offline")
                ?.apply { setReferenceCounted(false); acquire() }
        }
    }

    private fun release() {
        runCatching { wake?.takeIf { it.isHeld }?.release() }
        runCatching { wifi?.takeIf { it.isHeld }?.release() }
        wake = null
        wifi = null
    }

    private fun promote(p: JmArtwork.Progress?) {
        val n = build(p)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, n)
        }
    }

    private fun build(p: JmArtwork.Progress?): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, JmArtworkService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val text = when {
            p == null || p.total == 0 -> getString(R.string.jm_offline_reading)
            p.waiting -> getString(R.string.jm_offline_notif_waiting, p.done, p.total)
            else -> getString(R.string.jm_offline_notif_progress, p.done, p.total)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(getString(R.string.jm_offline_download))
            .setContentText(text)
            .setProgress(p?.total ?: 0, p?.done ?: 0, p == null || p.total == 0)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, getString(R.string.jm_offline_stop), stop)
            .build()
    }

    private fun channel() {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.jm_offline_notif_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
    }

    companion object {
        private const val CHANNEL = "jm_offline"
        private const val ID = 0x4f46
        private const val ACTION_STOP = "com.jmplayer.offline.STOP"

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, JmArtworkService::class.java)) }
                .onFailure { JmCrashLog.recordError("JmArtwork", "Couldn't start the background service", it) }
        }
    }
}
