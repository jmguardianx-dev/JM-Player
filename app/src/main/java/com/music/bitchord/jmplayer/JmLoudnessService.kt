package com.music.bitchord.jmplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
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
 * Keeps a [JmLoudness] run going when Library health or the app is left: a
 * foreground service with a progress notification (and Pause) for as long as
 * the run lasts. It does no work itself; it only keeps the process up.
 */
class JmLoudnessService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        JmIdleStop.busy("JmLoudnessService", true) // keeps the idle close away while this works
        channel()
        promote(JmLoudness.progress.value)
        scope.launch {
            var lastNotifyMs = 0L
            JmLoudness.progress.collectLatest { p ->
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
        promote(JmLoudness.progress.value)
        if (intent?.action == ACTION_PAUSE) JmLoudness.stop()
        if (JmLoudness.progress.value == null) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        JmIdleStop.busy("JmLoudnessService", false)
        scope.cancel()
        super.onDestroy()
    }

    private fun promote(p: JmLoudness.Progress?) {
        val n = build(p)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, n)
        }
    }

    private fun build(p: JmLoudness.Progress?): Notification {
        val pause = PendingIntent.getService(
            this, 0, Intent(this, JmLoudnessService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(getString(R.string.jm_rg_notif_title))
            .setContentText(p?.let { getString(R.string.jm_rg_measuring, it.done, it.total) } ?: "")
            .setProgress(p?.total ?: 0, p?.done ?: 0, p == null || p.total == 0)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, getString(R.string.jm_rg_pause), pause)
            .build()
    }

    private fun channel() {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.jm_rg_notif_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
    }

    companion object {
        private const val CHANNEL = "jm_replaygain"
        private const val ID = 0x7247
        private const val ACTION_PAUSE = "com.jmplayer.replaygain.PAUSE"

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, JmLoudnessService::class.java)) }
                .onFailure { JmCrashLog.recordError("JmLoudness", "Couldn't start the background service", it) }
        }
    }
}
