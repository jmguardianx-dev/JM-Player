package com.music.bitchord.jmplayer

import android.os.Build
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/**
 * JM Player's manual update check. Runs only when Check for updates is pressed
 * in Settings, never on its own: it reads the latest release of JM Player's own
 * GitHub repo ([BuildConfig.JM_UPDATE_REPO]) and, when it is newer than this
 * build, hands it to BitChord's existing update dialog, which downloads the
 * APK, checks its SHA-256 and opens the system installer.
 */
object JmUpdateCheck {

    sealed interface Result {
        data class Available(val version: String) : Result
        data object UpToDate : Result
        data object NoReleases : Result
        data class Failed(val message: String) : Result
    }

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(context: android.content.Context): Result = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://api.github.com/repos/${BuildConfig.JM_UPDATE_REPO}/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .tag(JmNet.Pass::class.java, JmNet.Pass("Check for updates")) // you tapped it: allowed with Online off
                .build()
            val body = Http.client.newCall(request).execute().use { response ->
                if (response.code == 404) return@withContext Result.NoReleases
                if (!response.isSuccessful) return@withContext Result.Failed("HTTP ${response.code}")
                response.body?.string()
            } ?: return@withContext Result.Failed("Empty response")
            val release = json.parseToJsonElement(body) as? JsonObject
                ?: return@withContext Result.Failed("Unreadable response")
            val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull
                ?: return@withContext Result.Failed("Release has no tag")
            val url = release["html_url"]?.jsonPrimitive?.contentOrNull
                ?: "https://github.com/${BuildConfig.JM_UPDATE_REPO}/releases"
            val latest = tag.removePrefix("v")
            if (!isNewer(latest, BuildConfig.VERSION_NAME)) return@withContext Result.UpToDate

            val asset = AppUpdateChecker.selectUpdateApk(
                release,
                Build.SUPPORTED_ABIS.toList(),
                BuildConfig.UPDATE_APK_PREFIX,
            )
            JmUpdateService.offer(
                context.applicationContext,
                AppUpdateChecker.UpdateInfo(
                    version = latest,
                    releaseUrl = url,
                    apkUrl = asset?.url,
                    apkSha256 = asset?.sha256,
                    apkSize = asset?.size,
                    notes = release["body"]?.jsonPrimitive?.contentOrNull,
                ),
            )
            Result.Available(latest)
        } catch (e: Exception) {
            Result.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Dot-separated numeric comparison: "1.0.12" is newer than "1.0.9". */
    internal fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.trim().toIntOrNull() ?: 0 }
        val l = parts(latest)
        val c = parts(current)
        for (i in 0 until maxOf(l.size, c.size)) {
            val a = l.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}
