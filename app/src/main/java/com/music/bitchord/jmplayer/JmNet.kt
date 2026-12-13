package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.util.Locale

/**
 * JM Player's one gate for the internet. Every OkHttp client and Ktor engine
 * in the app carries [Http.jmGateInterceptor]; this decides each request:
 *
 * - Hosts of integrations JM Player has switched off for good (Discord,
 *   scrobbling, Listen Together, Spotify and Google sign-in) are always
 *   refused.
 * - A request marked [Pass] (something the user taps, such as Check for
 *   updates) goes out whatever the Online switch says.
 * - Everything else goes out only while Online ([JmOnline]) is on.
 *
 * Each request, sent or refused, is kept in a log for the Network activity
 * page (host, path without the query, which feature, result), on the phone
 * only, the newest [KEEP].
 */
object JmNet {
    /** Tag a request with this (OkHttp `tag(Pass::class.java, ...)`) when the user asked for it directly. */
    data class Pass(val feature: String)

    @Serializable
    data class Entry(
        val time: Long,
        val host: String,
        val path: String,
        val method: String,
        val feature: String,
        /** HTTP status; 0 when the connection failed; -1 when JM Player refused it. */
        val code: Int,
        val why: String? = null,
    ) {
        val blocked: Boolean get() = code == -1
    }

    private const val KEEP = 2000
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var file: File? = null
    private var saving: Job? = null
    private val lock = Any()
    private val ring = ArrayDeque<Entry>()

    private val _version = MutableStateFlow(0L)
    /** Bumps on every entry; read [snapshot] for the list (built only when asked, not per request). */
    val version: StateFlow<Long> = _version.asStateFlow()

    /** The log, newest first. */
    fun snapshot(): List<Entry> = synchronized(lock) { ring.reversed() }

    /** Hosts that are always refused: integrations switched off in JM Player. */
    private val offHosts = listOf(
        "discord.com", "discordapp.com", "discord.gg", "discordapp.net",
        "audioscrobbler.com", "last.fm", "libre.fm", "listenbrainz.org",
        "bitchord.kushagrasingh.in",
        "accounts.spotify.com", "api.spotify.com",
        "accounts.google.com",
    )

    internal fun alwaysOff(host: String): Boolean = offHosts.any { host == it || host.endsWith(".$it") }

    fun install(context: Context) {
        val f = File(context.filesDir, "jm_network_log.json")
        file = f
        scope.launch {
            val old = runCatching { json.decodeFromString<List<Entry>>(f.readText()) }.getOrDefault(emptyList())
            synchronized(lock) {
                // Oldest first in the ring; anything logged before the file was read stays newest.
                val now = ring.toList()
                ring.clear()
                old.sortedBy { it.time }.takeLast(KEEP).forEach(ring::addLast)
                now.forEach(ring::addLast)
                while (ring.size > KEEP) ring.removeFirst()
                _version.value++
            }
        }
        JmOnline.read(context)
        Http.jmGate = ::decide
        Http.jmLog = { request, code, why -> record(request, code, why) }
    }

    private fun decide(request: Request): String? {
        if (!JmOffline.ENABLED) return null
        if (alwaysOff(request.url.host)) return "switched off in JM Player"
        if (request.tag(Pass::class.java) != null) return null
        if (!JmOnline.enabled.value) return "Online is off"
        return null
    }

    /** For code that doesn't use OkHttp: throws when [url] may not be fetched now, and logs it. */
    fun check(url: String, feature: String) {
        val request = runCatching { Request.Builder().url(url).build() }.getOrNull() ?: return
        decide(request)?.let { why ->
            record(request, -1, why, feature)
            throw java.io.IOException("Blocked by JM Player: $why")
        }
    }

    /** Logs a request made without OkHttp (see [check]). */
    fun done(url: String, feature: String, code: Int) {
        val request = runCatching { Request.Builder().url(url).build() }.getOrNull() ?: return
        record(request, code, null, feature)
    }

    private fun record(request: Request, code: Int, why: String?, feature: String? = null) {
        val url = request.url
        val e = Entry(
            time = System.currentTimeMillis(),
            host = url.host,
            path = url.encodedPath.take(120),
            method = request.method,
            feature = feature ?: request.tag(Pass::class.java)?.feature ?: featureOf(url.host, url.encodedPath),
            code = code,
            why = why,
        )
        synchronized(lock) {
            ring.addLast(e)
            while (ring.size > KEEP) ring.removeFirst()
            _version.value++
        }
        saveLater()
    }

    fun clear() {
        synchronized(lock) {
            ring.clear()
            _version.value++
        }
        saveLater()
    }

    private fun saveLater() {
        if (saving?.isActive == true) return
        saving = scope.launch {
            delay(5_000)
            val f = file ?: return@launch
            val list = synchronized(lock) { ring.toList() }
            runCatching {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(json.encodeToString(list))
                tmp.renameTo(f)
            }
        }
    }

    /** Which part of the app a host belongs to, for the log. */
    internal fun featureOf(host: String, path: String): String {
        val h = host.lowercase(Locale.ROOT)
        fun on(vararg d: String) = d.any { h == it || h.endsWith(".$it") }
        return when {
            alwaysOff(h) -> when {
                on("discord.com", "discordapp.com", "discord.gg", "discordapp.net") -> "Discord"
                on("audioscrobbler.com", "last.fm", "libre.fm", "listenbrainz.org") -> "Scrobbling"
                on("bitchord.kushagrasingh.in") -> "Listen Together"
                on("accounts.google.com") -> "Google sign-in"
                else -> "Spotify sign-in"
            }
            on("api.github.com", "github.com", "githubusercontent.com") -> "Check for updates"
            on("youtube.com", "youtubei.googleapis.com", "googlevideo.com", "ytimg.com", "ggpht.com", "googleusercontent.com", "youtube-nocookie.com") -> "YouTube"
            on("lrclib.net", "musixmatch.com", "genius.com", "kugou.com", "netease.com", "music.163.com", "petitlyrics.com") ||
                path.contains("lyric", ignoreCase = true) -> "Lyrics"
            on("mzstatic.com", "itunes.apple.com", "music.apple.com", "apple.com") -> "Artwork and motion art (Apple)"
            on("spotify.com", "scdn.co", "spotifycdn.com") -> "Motion art (Spotify)"
            on("tidal.com") -> "Motion art (Tidal)"
            on("workers.dev") -> "Motion art (community list)"
            on("musicbrainz.org", "coverartarchive.org") -> "Tags and covers (MusicBrainz)"
            on("wikimedia.org", "wikipedia.org") -> "Artist pictures (Wikipedia)"
            on("jiosaavn.com", "saavn.com", "saavncdn.com") -> "JioSaavn"
            else -> "Other"
        }
    }
}
