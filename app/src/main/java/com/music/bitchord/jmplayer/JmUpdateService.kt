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
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.music.bitchord.R
import com.music.bitchord.data.AppUpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The update window's open or closed state. It lives here, not in the screen,
 * so it survives the screen being rebuilt, and [Check for updates][JmCheckForUpdatesRow]
 * and the download's notification can always bring it back.
 */
object JmUpdateDialog {
    internal const val EXTRA = "com.jmplayer.update.OPEN"
    val open = androidx.compose.runtime.mutableStateOf(false)

    /** From MainActivity: the update notification was tapped. */
    fun consume(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA, false) != true) return
        intent.removeExtra(EXTRA)
        open.value = true
    }
}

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
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        JmIdleStop.busy("JmUpdateService", true) // keeps the idle close away while this works
        channel()
        promote(AppUpdateChecker.download.value)
        hold()
        scope.launch {
            AppUpdateChecker.download.collectLatest { state ->
                when (state) {
                    is AppUpdateChecker.DownloadState.Downloading -> notify(ID, progress(state))
                    is AppUpdateChecker.DownloadState.Ready -> { finish(); notify(READY_ID, ready(state.file)) }
                    is AppUpdateChecker.DownloadState.Failed -> { finish(); notify(READY_ID, failed(state.message)) }
                    AppUpdateChecker.DownloadState.Idle -> finish()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promote(AppUpdateChecker.download.value)
        if (intent?.action == ACTION_CANCEL) AppUpdateChecker.cancelDownload()
        if (AppUpdateChecker.download.value !is AppUpdateChecker.DownloadState.Downloading) finish()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        JmIdleStop.busy("JmUpdateService", false)
        scope.cancel()
        runCatching { wake?.takeIf { it.isHeld }?.release() }
        runCatching { wifi?.takeIf { it.isHeld }?.release() }
        super.onDestroy()
    }

    /** Processor and Wi-Fi stay on for the download, so a locked phone doesn't stall it. */
    @Suppress("DEPRECATION")
    private fun hold() {
        runCatching {
            wake = getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JMPlayer:update")
                ?.apply { setReferenceCounted(false); acquire(30 * 60 * 1000L) }
        }
        runCatching {
            wifi = applicationContext.getSystemService(WifiManager::class.java)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "JMPlayer:update")
                ?.apply { setReferenceCounted(false); acquire() }
        }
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
        it.putExtra(JmUpdateDialog.EXTRA, true)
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

        /** Starts (or keeps) the download of the offered update, outside any screen. */
        fun start(context: Context) {
            val app = context.applicationContext
            if (AppUpdateChecker.available.value?.apkUrl == null) return
            if (AppUpdateChecker.download.value is AppUpdateChecker.DownloadState.Downloading) return
            AppUpdateChecker.begin()
            runCatching { app.getSystemService(NotificationManager::class.java)?.cancel(READY_ID) }
            appScope.launch { AppUpdateChecker.downloadApk(app) }
            runCatching { ContextCompat.startForegroundService(app, Intent(app, JmUpdateService::class.java)) }
                .onFailure { JmCrashLog.recordError("JmUpdate", "Couldn't start the background download service", it) }
        }

        /**
         * Offers [info] in the update window. A finished download of that same
         * version is used again (after checking its size and SHA-256) instead
         * of fetching it twice; one of an older version is dropped.
         */
        internal suspend fun offer(context: Context, info: AppUpdateChecker.UpdateInfo) = withContext(Dispatchers.IO) {
            AppUpdateChecker.offer(info)
            if (AppUpdateChecker.download.value is AppUpdateChecker.DownloadState.Downloading) return@withContext
            val file = AppUpdateChecker.apkFile(context, info.version)
            if (isWhole(file, info.apkSize, info.apkSha256)) AppUpdateChecker.ready(file) else AppUpdateChecker.resetDownload()
        }

        /** Whether [file] is the release's APK, byte for byte. Without a published SHA-256 it can't be told. */
        internal fun isWhole(file: File, size: Long?, sha256: String?): Boolean {
            if (sha256 == null || !file.isFile || size != null && file.length() != size) return false
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }.equals(sha256, ignoreCase = true)
        }

        /**
         * Deletes downloaded update APKs that are installed already (or
         * older), and any file that isn't a readable APK. One for a newer
         * version than this app stays, so "Tap to install" still works after
         * the app was closed, and is offered again as downloaded. Runs each
         * time the app's screen starts, which can be in the middle of a
         * download: then it touches nothing.
         */
        suspend fun sweep(context: Context) = withContext(Dispatchers.IO) {
            if (AppUpdateChecker.download.value is AppUpdateChecker.DownloadState.Downloading) return@withContext
            var kept: Pair<File, String>? = null
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val installed = runCatching { pm.getPackageInfo(context.packageName, 0).longVersionCodeCompat() }.getOrDefault(Long.MAX_VALUE)
            File(context.cacheDir, CACHE_SUBDIR).listFiles()?.forEach { f ->
                if (AppUpdateChecker.download.value is AppUpdateChecker.DownloadState.Downloading) return@withContext
                val info = if (f.extension == "apk") runCatching { pm.getPackageArchiveInfo(f.absolutePath, 0) }.getOrNull() else null
                if (info == null || info.longVersionCodeCompat() <= installed) f.delete()
                else kept = f to info.versionName.orEmpty()
            }
            kept?.let { (file, version) ->
                if (AppUpdateChecker.available.value != null || AppUpdateChecker.download.value != AppUpdateChecker.DownloadState.Idle) return@let
                AppUpdateChecker.offer(
                    AppUpdateChecker.UpdateInfo(
                        version = version,
                        releaseUrl = "https://github.com/${com.music.bitchord.BuildConfig.JM_UPDATE_REPO}/releases",
                        apkUrl = null,
                        notes = null,
                    ),
                )
                AppUpdateChecker.ready(file)
            }
        }

        @Suppress("DEPRECATION")
        private fun android.content.pm.PackageInfo.longVersionCodeCompat(): Long =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else versionCode.toLong()
    }
}
