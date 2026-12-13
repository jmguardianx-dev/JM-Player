package com.music.bitchord.jmplayer

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import androidx.core.content.FileProvider
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.DebugLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * JM Player's crash log. Crashes and logged errors are saved on the phone only;
 * nothing is ever sent anywhere. Settings > Miscellaneous > Export crash logs
 * gathers them into one text file and opens the share sheet, so the file can be
 * attached to a bug report by hand.
 *
 * Wired in from [com.music.bitchord.BitChordApplication.onCreate] by two `// JM:`
 * hooks: [install] first thing, [captureErrors] once BitChord has set up its
 * own log sink.
 */
object JmCrashLog {

    private const val DIR = "jm_crash_logs"
    private const val ERROR_FILE = "errors.log"
    private const val ERROR_FILE_OLD = "errors.old.log"
    private const val MAX_CRASH_FILES = 30
    private const val MAX_ERROR_BYTES = 256 * 1024L
    private const val EXPORT_SUBDIR = "shared"

    @Volatile
    private var appContext: Context? = null

    /** Saves every uncaught exception to its own file, then lets the app die as it would have. */
    fun install(context: Context) {
        val app = context.applicationContext ?: context
        appContext = app
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { writeCrash(app, thread, error) }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    /**
     * Keeps the errors BitChord logs through [DebugLog] (level E only), in
     * release builds too, where BitChord itself discards them. Whatever sink
     * BitChord installed still receives every line.
     */
    fun captureErrors() {
        val previous = DebugLog.sink
        DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
            previous?.log(level, tag, message, error)
            if (level == 'E') recordError(tag, message, error)
        }
    }

    /** Saves one non-fatal error. Safe to call from any thread. */
    fun recordError(tag: String, message: String, error: Throwable? = null) {
        val context = appContext ?: return
        runCatching {
            val dir = dir(context)
            val file = File(dir, ERROR_FILE)
            synchronized(this) {
                if (file.length() > MAX_ERROR_BYTES) {
                    val old = File(dir, ERROR_FILE_OLD)
                    old.delete()
                    file.renameTo(old)
                }
                file.appendText(buildString {
                    append(timestamp()).append(" E/").append(tag).append(": ").append(message).append('\n')
                    if (error != null) append(stackTrace(error)).append('\n')
                })
            }
        }
    }

    /** True when there is anything to export. */
    fun hasLogs(context: Context): Boolean =
        dir(context).listFiles()?.any { it.isFile && it.length() > 0 } == true || exitReasons(context).isNotEmpty()

    /**
     * Writes every saved crash, error and recent abnormal exit into one text
     * file in the app's share cache and returns a share-sheet intent for it, or
     * null when nothing has been recorded.
     */
    suspend fun exportIntent(context: Context): Intent? = withContext(Dispatchers.IO) {
        val dir = dir(context)
        val crashes = dir.listFiles { f -> f.isFile && f.name.startsWith("crash-") }
            .orEmpty()
            .sortedByDescending { it.name }
        val errors = listOf(File(dir, ERROR_FILE_OLD), File(dir, ERROR_FILE)).filter { it.isFile && it.length() > 0 }
        val exits = exitReasons(context)
        if (crashes.isEmpty() && errors.isEmpty() && exits.isEmpty()) return@withContext null

        val outDir = File(context.cacheDir, EXPORT_SUBDIR).apply { mkdirs() }
        outDir.listFiles { f -> f.name.startsWith("jmplayer-crash-logs-") }?.forEach { it.delete() }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        val out = File(outDir, "jmplayer-crash-logs-$stamp.txt")
        out.bufferedWriter().use { w ->
            w.write("JM Player crash logs\n")
            w.write(deviceHeader())
            w.write("Exported: ${timestamp()}\n\n")
            w.write("==== Crashes (${crashes.size}, newest first) ====\n\n")
            crashes.forEach { w.write(it.readText()); w.write("\n") }
            w.write("==== Recent abnormal exits reported by Android (${exits.size}) ====\n\n")
            exits.forEach { w.write(it); w.write("\n") }
            w.write("==== Logged errors ====\n\n")
            errors.forEach { w.write(it.readText()) }
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "JM Player crash logs ($stamp)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(send, "Export crash logs").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun writeCrash(context: Context, thread: Thread, error: Throwable) {
        val dir = dir(context)
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS", Locale.US).format(Date())
        val text = buildString {
            append("---- Crash at ").append(timestamp()).append(" ----\n")
            append(deviceHeader())
            append("Thread: ").append(thread.name).append('\n')
            append(stackTrace(error)).append('\n')
        }
        File(dir, "crash-$stamp.txt").writeText(text)
        // A copy in Download/JM Player crash logs, readable from a file manager
        // even when a crash stops the app from opening far enough to export.
        runCatching {
            if (JmFiles.canWrite()) {
                val public = File(
                    android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
                    "JM Player crash logs",
                ).apply { mkdirs() }
                File(public, "crash-$stamp.txt").writeText(text)
                public.listFiles { f -> f.name.startsWith("crash-") }
                    ?.sortedByDescending { it.name }?.drop(MAX_CRASH_FILES)?.forEach { it.delete() }
            }
        }
        dir.listFiles { f -> f.name.startsWith("crash-") }
            ?.sortedByDescending { it.name }
            ?.drop(MAX_CRASH_FILES)
            ?.forEach { it.delete() }
    }

    /** Crashes, native crashes and ANRs Android recorded for this app (Android 11+). */
    private fun exitReasons(context: Context): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val am = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        return runCatching {
            am.getHistoricalProcessExitReasons(null, 0, 10)
                .filter {
                    it.reason == ApplicationExitInfo.REASON_CRASH ||
                        it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                        it.reason == ApplicationExitInfo.REASON_ANR
                }
                .map { info ->
                    val kind = when (info.reason) {
                        ApplicationExitInfo.REASON_CRASH -> "Crash"
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
                        else -> "ANR (app not responding)"
                    }
                    "$kind at ${timestamp(info.timestamp)} in ${info.processName}: ${info.description.orEmpty()}\n"
                }
        }.getOrDefault(emptyList())
    }

    private fun deviceHeader(): String = buildString {
        append("App: JM Player ").append(BuildConfig.VERSION_NAME)
        append(" (build ").append(BuildConfig.VERSION_CODE).append(", ").append(BuildConfig.FLAVOR).append(' ')
        append(BuildConfig.BUILD_TYPE).append(", based on BitChord ").append(BuildConfig.JM_UPSTREAM_VERSION).append(")\n")
        append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
        append(", Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
    }

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    private fun timestamp(millis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date(millis))

    private fun stackTrace(error: Throwable): String =
        StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
}
