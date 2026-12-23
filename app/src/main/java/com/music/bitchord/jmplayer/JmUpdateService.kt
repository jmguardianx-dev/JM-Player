package com.music.bitchord.jmplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.music.bitchord.R
import com.music.bitchord.data.AppUpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Downloads an update in the background. The download runs in the app's own
 * scope (not the screen's), and this foreground service keeps the app alive
 * while it does, with a progress notification and Cancel, so leaving the app
 * or locking the phone doesn't stop it. When the APK is ready the notification
 * becomes "Tap to install". [sweep] deletes downloaded APKs once they're
 * installed (or older than what's installed), at every app start.
 */
class JmUpdateService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        JmIdleStop.busy("JmUpdateService", true) // keeps the idle close away while this works
        channel()
        promote(AppUpdateChecker.download.value)
        scope.launch {
            AppUpdateChecker.download.collectLatest { state ->
                when (state) {
                    is AppUpdateChecker.DownloadState.Downloading -> notify(ID, progress(state))
                    is AppUpdateChecker.DownloadState.Ready -> { finish(); notify(READY_ID, ready(state.file)) }
                    is AppUpdateChecker.DownloadState.Failed -> { finish(); notify(READY_ID, failed(state.message)) }
                    AppUpdateChecker.DownloadState.Idle -> if (job?.isActive != true) finish()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promote(AppUpdateChecker.download.value)
        if (intent?.action == ACTION_CANCEL) AppUpdateChecker.cancelDownload()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        JmIdleStop.busy("JmUpdateService", false)
        scope.cancel()
        super.onDestroy()
    }

    private fun finish() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notify(id: Int, n: Notification) {
        runCatching { getSystemService(NotificationManager::class.java)?.notify(id, n) }
    }

    private fun promote(state: AppUpdateChecker.DownloadState) {
        val n = progress(state as? AppUpdateChecker.DownloadState.Downloading)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(ID, n)
        }
    }

    private fun base() = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification_logo)
        .setContentTitle(getString(R.string.jm_update_notif_title, AppUpdateChecker.available.value?.version.orEmpty()))
        .setSilent(true)

    private fun progress(state: AppUpdateChecker.DownloadState.Downloading?): Notification {
        val cancel = PendingIntent.getService(
            this, 0, Intent(this, JmUpdateService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pct = ((state?.fraction ?: 0f) * 100).toInt()
        return base()
            .setContentText(getString(R.string.jm_update_notif_progress, pct))
            .setProgress(100, pct, state == null || state.fraction <= 0f)
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, getString(R.string.cancel), cancel)
            .build()
    }

    private fun ready(file: File): Notification = base()
        .setContentText(getString(R.string.jm_update_notif_ready))
        .setContentIntent(installIntent(file) ?: openApp())
        .setAutoCancel(true)
        .setSilent(false)
        .build()

    private fun failed(message: String): Notification = base()
        .setContentText(getString(R.string.jm_update_notif_failed, message))
        .setContentIntent(openApp())
        .setAutoCancel(true)
        .build()

    private fun openApp(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** The system installer for [file]; first the "install unknown apps" switch when it's still off. */
    private fun installIntent(file: File): PendingIntent? = runCatching {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).setData(Uri.parse("package:$packageName"))
        } else {
            @Suppress("DEPRECATION")
            Intent(Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(
                    FileProvider.getUriForFile(this, "$packageName.fileprovider", file),
                    "application/vnd.android.package-archive",
                )
                .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }.getOrNull()

    private fun channel() {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.jm_update_notif_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
    }

    companion object {
        private const val CHANNEL = "jm_update"
        private const val ID = 0x5550
        private const val READY_ID = 0x5551
        private const val ACTION_CANCEL = "com.jmplayer.update.CANCEL"

        /** AppUpdateChecker's download folder (its CACHE_SUBDIR). */
        private const val CACHE_SUBDIR = "updates"

        private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile private var job: Job? = null

        /** Starts (or keeps) the download of the offered update, outside any screen. */
        fun start(context: Context) {
            val app = context.applicationContext
            if (job?.isActive == true) return
            runCatching { app.getSystemService(NotificationManager::class.java)?.cancel(READY_ID) }
            job = appScope.launch { AppUpdateChecker.downloadApk(app) }
            runCatching { ContextCompat.startForegroundService(app, Intent(app, JmUpdateService::class.java)) }
                .onFailure { JmCrashLog.recordError("JmUpdate", "Couldn't start the background download service", it) }
        }

        /**
         * Deletes downloaded update APKs that are installed already (or
         * older), and any file that isn't a readable APK. One for a newer
         * version than this app stays, so "Tap to install" still works after
         * the app was closed.
         */
        suspend fun sweep(context: Context) = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val installed = runCatching { pm.getPackageInfo(context.packageName, 0).longVersionCodeCompat() }.getOrDefault(Long.MAX_VALUE)
            File(context.cacheDir, CACHE_SUBDIR).listFiles()?.forEach { f ->
                val code = runCatching { pm.getPackageArchiveInfo(f.absolutePath, 0)?.longVersionCodeCompat() }.getOrNull()
                if (code == null || code <= installed) f.delete()
            }
        }

        @Suppress("DEPRECATION")
        private fun android.content.pm.PackageInfo.longVersionCodeCompat(): Long =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else versionCode.toLong()
    }
}
