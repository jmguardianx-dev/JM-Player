package com.music.bitchord.jmplayer

import android.content.Context
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.SettingsSubRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Phase 6's Download for offline: one pass over the library, on Wi-Fi, that
 * fetches what is missing and skips what is already there:
 *  - motion art for each album (into [JmMotionArt]'s store),
 *  - a `cover.jpg` for album folders whose songs have no cover at all,
 *  - lyrics for songs with no timed lyrics of their own (into [JmLyricsStore];
 *    nothing goes into a song file until Embed).
 * Small covers that are already embedded are left to the health check's
 * Fetch covers, which shows them before anything is written.
 */
object JmArtwork {
    /** [waiting]: paused until Wi-Fi is back (a locked phone can drop it for a moment). */
    data class Progress(val done: Int, val total: Int, val waiting: Boolean = false)
    data class Outcome(val clips: Int, val covers: Int, val lyrics: Int, val stoppedOffWifi: Boolean, val cancelled: Boolean)

    val progress = MutableStateFlow<Progress?>(null)
    val last = MutableStateFlow<Outcome?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private const val WIFI_WAIT_MS = 3 * 60 * 1000L

    private val FOLDER_ART = Regex("""(?i)^(cover|folder|front|albumart.*|album)\.(jpe?g|png)$""")

    fun init(context: Context) {
        JmOnline.init(context)
        JmMotionArt.init(context)
        JmArtistInfo.init(context)
    }

    fun running(): Boolean = job?.isActive == true

    fun start(context: Context) {
        if (running()) return
        val app = context.applicationContext
        job = scope.launch { runCatching { run(app) } ; progress.value = null }
        // Keeps the run going with the app left or the phone locked, as the ReplayGain scanner does.
        JmArtworkService.start(app)
    }

    fun stop() {
        job?.cancel()
        progress.value = null
    }

    private suspend fun run(context: Context) {
        progress.value = Progress(0, 0)
        val items = JmLibraryScan.items.value ?: JmLibraryScan.scan(context)
        val albums = items.groupBy { it.folderPath + "|" + it.album.lowercase() }
        val artists = JmArtistInfo.due(items.map { it.song })
        val total = albums.size + items.size + artists.size
        var done = 0
        var clips = 0
        var covers = 0
        var lyrics = 0
        var offWifi = false
        // Wi-Fi can drop for a moment when the phone locks or roams: wait for it (up to
        // WIFI_WAIT_MS) before giving up, instead of stopping at the first blip.
        suspend fun ok(): Boolean {
            if (job?.isActive == false) return false
            if (!JmOnline.enabled.value) { offWifi = true; return false }
            if (JmOnline.onWifi()) return true
            val until = System.currentTimeMillis() + WIFI_WAIT_MS
            progress.value = progress.value?.copy(waiting = true)
            while (System.currentTimeMillis() < until && job?.isActive != false) {
                delay(2_000)
                if (!JmOnline.enabled.value) break
                if (JmOnline.onWifi()) { progress.value = progress.value?.copy(waiting = false); return true }
            }
            offWifi = true
            return false
        }
        val albumsPerFolder = items.groupBy { it.folderPath }.mapValues { (_, l) -> l.map { it.album.lowercase() }.toSet().size }

        for ((_, group) in albums) {
            if (!ok()) break
            val first = group.first()
            // Motion art: albums that have no clip yet (a saved clip is skipped).
            if (JmMotionArt.saveClips.value && JmMotionArt.local(first.song) == null) { // not when saving motion art is off
                runCatching { JmMotionArt.refresh(first.song) }
                if (JmMotionArt.local(first.song) != null) clips++
            }
            // Cover: only a folder holding one album, none of whose FLACs has a cover, and with no cover image yet.
            if (JmFiles.canWrite() && albumsPerFolder[first.folderPath] == 1 && needsFolderCover(group)) {
                val pic = runCatching {
                    JmCoverFetch.find(first.tag("ALBUMARTIST") ?: first.artist, first.album.ifBlank { null }, first.title)
                }.getOrNull()
                if (pic != null) {
                    val name = if (pic.mime == "image/png") "cover.png" else "cover.jpg"
                    val saved = withContext(Dispatchers.IO) { runCatching { File(first.folderPath, name).writeBytes(pic.data) }.isSuccess }
                    if (saved) {
                        covers++
                        JmTagWriter.rescan(context, group.map { it.path })
                    }
                }
            }
            progress.value = Progress(++done, total)
        }

        val sources = if (AppSettings.syncedLyrics.value) AppSettings.lyricsSources.value else emptySet()
        for (item in items) {
            if (!ok()) break
            val have = item.lyrics == JmLibraryScan.Lyrics.TIMED || JmLyricsStore.entryFor(item.song.localUri) != null
            if (!have && sources.isNotEmpty() && item.song.localUri != null) {
                val result = runCatching {
                    LyricsRepository.lyrics(
                        item.song.videoId, item.title, item.artist, (item.durationS ?: 0) * 1000L, item.album.ifBlank { null },
                        sources, AppSettings.lyricsSourceOrder.value, prioritizeSyllableSync = true,
                    )
                }.getOrNull()
                if (result != null && result.lines.isNotEmpty()) {
                    JmLyricsStore.fetched(item.song.localUri, item.title, item.artist, result)
                    lyrics++
                }
            }
            progress.value = Progress(++done, total)
        }
        // 2.0: each artist's About, subscribers and monthly audience from YouTube Music (only here).
        for (name in artists) {
            if (!ok()) break
            runCatching { JmArtistInfo.fetch(name) }
            progress.value = Progress(++done, total)
        }
        val cancelled = job?.isCancelled == true
        last.value = Outcome(clips, covers, lyrics, offWifi, cancelled)
    }

    private fun needsFolderCover(group: List<JmLibraryScan.Item>): Boolean {
        if (group.any { it.info == null || it.info.cover != null }) return false
        val folder = File(group.first().folderPath)
        val names = folder.list().orEmpty()
        return names.none { FOLDER_ART.matches(it) }
    }
}

/** Settings > Online and artwork > Internet use: the switch for going online at all, and Wi-Fi only. */
@Composable
internal fun JmOnlineRows() {
    val context = LocalContext.current
    val on by JmOnline.enabled.collectAsStateWithLifecycle()
    val wifiOnly by JmOnline.wifiOnly.collectAsStateWithLifecycle()
    SettingsRow(
        icon = SfIcons.Cloud,
        title = stringResource(R.string.jm_online_features),
        subtitle = stringResource(if (on) R.string.jm_online_on else R.string.jm_online_off),
        trailing = { IosSwitch(checked = on, onCheckedChange = { JmOnline.setEnabled(context, it) }) },
        onClick = { JmOnline.setEnabled(context, !on) },
    )
    if (on) {
        SettingsSubRow(
            title = stringResource(R.string.jm_online_wifi_only),
            checked = wifiOnly,
            onCheckedChange = { JmOnline.setWifiOnly(context, it) },
        )
    }
    val netVersion by JmNet.version.collectAsStateWithLifecycle()
    val log = remember(netVersion) { JmNet.snapshot() }
    SettingsRow(
        icon = SfIcons.Wifi,
        title = stringResource(R.string.jm_net_title),
        subtitle = stringResource(R.string.jm_net_row_sub, log.count { !it.blocked }, log.count { it.blocked }),
        onClick = { JmTools.show(JmTools.Tool.Network) },
    )
}

/** Settings > Online and artwork > Artwork: Download for offline and the motion art store. */
@Composable
internal fun JmArtworkRows() {
    val context = LocalContext.current
    val on by JmOnline.enabled.collectAsStateWithLifecycle()
    val progress by JmArtwork.progress.collectAsStateWithLifecycle()
    val last by JmArtwork.last.collectAsStateWithLifecycle()
    val index by JmMotionArt.index.collectAsStateWithLifecycle()
    val usage = remember(index) { JmMotionArt.usage() }
    val p = progress
    SettingsRow(
        icon = SfIcons.Download,
        title = stringResource(R.string.jm_offline_download),
        subtitle = when {
            p != null && p.total == 0 -> stringResource(R.string.jm_offline_reading)
            p != null && p.waiting -> stringResource(R.string.jm_offline_waiting, p.done, p.total)
            p != null -> stringResource(R.string.jm_offline_progress, p.done, p.total)
            !on -> stringResource(R.string.jm_offline_needs_online)
            last != null -> last!!.let {
                stringResource(
                    if (it.stoppedOffWifi) R.string.jm_offline_done_wifi else R.string.jm_offline_done,
                    it.clips, it.covers, it.lyrics,
                )
            }
            else -> stringResource(R.string.jm_offline_download_subtitle)
        },
        value = if (p != null) stringResource(R.string.jm_offline_stop) else null,
        enabled = on || p != null,
        onClick = {
            when {
                p != null -> JmArtwork.stop()
                !JmOnline.onWifi() -> Toast.makeText(context, R.string.jm_offline_wifi_needed, Toast.LENGTH_LONG).show()
                else -> JmArtwork.start(context)
            }
        },
    )
    JmTidalKeysRow()
    val saveClips by JmMotionArt.saveClips.collectAsStateWithLifecycle()
    SettingsRow(
        icon = SfIcons.Download,
        title = stringResource(R.string.jm_motion_save_title),
        subtitle = stringResource(R.string.jm_motion_save_subtitle),
        trailing = {
            IosSwitch(checked = saveClips, onCheckedChange = { turnOn ->
                JmMotionArt.setSaveClips(context, turnOn)
                // Turned on: fetch what's missing straight away, as Download for offline does.
                if (turnOn && on && !JmArtwork.running()) {
                    if (JmOnline.onWifi()) JmArtwork.start(context)
                    else Toast.makeText(context, R.string.jm_offline_wifi_needed, Toast.LENGTH_LONG).show()
                }
            })
        },
    )
    SettingsRow(
        icon = SfIcons.Animation,
        title = stringResource(R.string.jm_motion_saved),
        subtitle = stringResource(
            R.string.jm_motion_saved_subtitle,
            usage.first,
            Formatter.formatShortFileSize(context, usage.second),
            JmMotionArt.folder(context).path.removePrefix("/storage/emulated/0/"),
        ),
    )
}
