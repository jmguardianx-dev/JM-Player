package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.SettingsRow
import kotlinx.coroutines.launch

/**
 * JM Player's rows in Settings > Miscellaneous, drawn with BitChord's own
 * [SettingsRow] so they match the rows around them.
 */
@Composable
internal fun JmCheckForUpdatesRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    val download by AppUpdateChecker.download.collectAsStateWithLifecycle()
    val offered by AppUpdateChecker.available.collectAsStateWithLifecycle()
    SettingsRow(
        icon = SfIcons.Upgrade,
        title = stringResource(R.string.jm_check_for_updates),
        subtitle = when (val d = download) {
            is AppUpdateChecker.DownloadState.Downloading ->
                stringResource(R.string.jm_update_row_downloading, offered?.version.orEmpty(), (d.fraction * 100).toInt())
            is AppUpdateChecker.DownloadState.Ready -> stringResource(R.string.jm_update_row_ready, offered?.version.orEmpty())
            is AppUpdateChecker.DownloadState.Failed -> stringResource(R.string.jm_update_row_failed, offered?.version.orEmpty())
            else -> when {
                checking -> stringResource(R.string.jm_checking_for_updates)
                else -> stringResource(R.string.jm_current_version, BuildConfig.VERSION_NAME)
            }
        },
        enabled = !checking,
        onClick = click@{
            // An update being fetched, or one that's waiting: straight to its window.
            if (offered != null && download != AppUpdateChecker.DownloadState.Idle) {
                JmUpdateDialog.open.value = true
                if (download is AppUpdateChecker.DownloadState.Downloading) return@click
            }
            checking = true
            scope.launch {
                val message = when (val result = JmUpdateCheck.check(context)) {
                    is JmUpdateCheck.Result.Available -> {
                        JmUpdateDialog.open.value = true
                        context.getString(R.string.jm_update_available, result.version)
                    }
                    JmUpdateCheck.Result.UpToDate -> context.getString(R.string.jm_up_to_date)
                    JmUpdateCheck.Result.NoReleases -> context.getString(R.string.jm_no_releases)
                    is JmUpdateCheck.Result.Failed ->
                        context.getString(R.string.jm_update_check_failed, result.message)
                }
                checking = false
                if (JmUpdateDialog.open.value) return@launch // its window says it all
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        },
    )
}

/** About > Version history: every release's changes (see JmChangelogScreen.kt). */
@Composable
internal fun JmChangelogRow() {
    SettingsRow(
        icon = SfIcons.Notes,
        title = stringResource(R.string.jm_changelog_title),
        subtitle = stringResource(R.string.jm_changelog_subtitle),
        onClick = { JmTools.show(JmTools.Tool.Changelog(null)) },
    )
}

/** About > Performance: RAM, processor and battery while JM Player runs (see JmPerf.kt). */
@Composable
internal fun JmPerformanceRow() {
    SettingsRow(
        icon = SfIcons.Performance,
        title = stringResource(R.string.jm_perf_title),
        subtitle = stringResource(R.string.jm_perf_subtitle),
        onClick = { JmTools.show(JmTools.Tool.Performance) },
    )
}

@Composable
internal fun JmExportCrashLogsRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    SettingsRow(
        icon = SfIcons.Bug,
        title = stringResource(R.string.jm_export_crash_logs),
        subtitle = stringResource(R.string.jm_export_crash_logs_subtitle),
        enabled = !exporting,
        onClick = {
            exporting = true
            scope.launch {
                val intent = runCatching { JmCrashLog.exportIntent(context) }
                exporting = false
                intent.onSuccess {
                    if (it == null) {
                        Toast.makeText(context, R.string.jm_no_crash_logs, Toast.LENGTH_SHORT).show()
                    } else {
                        context.startActivity(it)
                    }
                }.onFailure { e ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.jm_export_failed, e.message ?: e.javaClass.simpleName),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        },
    )
}

/** Settings > Playback > Transitions: the fade on Next, Previous and queue taps. */
@Composable
internal fun JmSkipFadeRow() {
    val context = LocalContext.current
    val on by JmSkipFade.on.collectAsStateWithLifecycle()
    SettingsRow(
        icon = SfIcons.Waves,
        title = stringResource(R.string.jm_skip_fade),
        subtitle = stringResource(R.string.jm_skip_fade_subtitle),
        trailing = { com.music.bitchord.ui.components.IosSwitch(checked = on, onCheckedChange = { JmSkipFade.set(context, it) }) },
        onClick = { JmSkipFade.set(context, !on) },
    )
}

/** Settings > Playback > ReplayGain: Off / Track / Album, BitChord's segmented control under a row. */
@Composable
internal fun JmReplayGainRow() {
    val context = LocalContext.current
    val mode by JmReplayGain.mode.collectAsStateWithLifecycle()
    val modes = JmReplayGain.Mode.entries
    androidx.compose.foundation.layout.Column {
        SettingsRow(
            icon = SfIcons.VolumeUp,
            title = stringResource(R.string.jm_replaygain),
            subtitle = stringResource(R.string.jm_replaygain_subtitle),
        )
        com.music.bitchord.ui.screens.SegmentedControl(
            options = listOf(
                stringResource(R.string.jm_replaygain_off),
                stringResource(R.string.jm_replaygain_track),
                stringResource(R.string.jm_replaygain_album),
            ),
            selectedIndex = modes.indexOf(mode),
            onSelect = { JmReplayGain.setMode(context, modes[it]) },
            modifier = androidx.compose.ui.Modifier.padding(
                start = com.music.bitchord.ui.screens.TEXT_INSET,
                end = com.music.bitchord.ui.screens.ROW_INSET,
                bottom = 14.dp,
            ),
        )
    }
}

/** "For Phone speaker": the output whose equaliser the Equalizer page is editing. */
@Composable
internal fun jmEqForLabel(): String? =
    JmEqProfiles.currentLabel.collectAsStateWithLifecycle().value?.let { stringResource(R.string.jm_eq_for, it) }

/**
 * Settings > Playback: what 1, 2, 3 and 4+ presses of the headset button do.
 * Tapping a row moves it to the next action.
 */
@Composable
internal fun JmHeadsetRows() {
    val actions by JmHeadset.actions.collectAsStateWithLifecycle()
    val titles = listOf(
        R.string.jm_headset_1, R.string.jm_headset_2, R.string.jm_headset_3, R.string.jm_headset_4,
    )
    actions.forEachIndexed { i, action ->
        SettingsRow(
            icon = if (i == 0) SfIcons.SmartButton else null,
            title = stringResource(titles[i]),
            subtitle = if (i == 0) stringResource(R.string.jm_headset_subtitle) else null,
            value = stringResource(action.label()),
            onClick = {
                val all = JmHeadset.Action.entries
                JmHeadset.set(i + 1, all[(all.indexOf(action) + 1) % all.size])
            },
        )
    }
}

private fun JmHeadset.Action.label(): Int = when (this) {
    JmHeadset.Action.PLAY_PAUSE -> R.string.jm_action_play_pause
    JmHeadset.Action.NEXT -> R.string.jm_action_next
    JmHeadset.Action.PREVIOUS -> R.string.jm_action_previous
    JmHeadset.Action.FAST_FORWARD -> R.string.jm_action_fast_forward
    JmHeadset.Action.REWIND -> R.string.jm_action_rewind
    JmHeadset.Action.NOTHING -> R.string.jm_action_nothing
}

/** Settings > Miscellaneous: how many queues the Queues tab keeps. */
@Composable
internal fun JmKeepQueuesRow() {
    val max by JmSavedQueues.maxQueues.collectAsStateWithLifecycle()
    SettingsRow(
        icon = BitChordIcons.Queue,
        title = stringResource(R.string.jm_queues_keep, max),
        subtitle = stringResource(R.string.jm_queues_keep_subtitle),
        trailing = {
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                com.music.bitchord.ui.components.StepButton("\u2212", stringResource(R.string.less), enabled = max > JmSavedQueues.MIN_QUEUES) {
                    JmSavedQueues.setMaxQueues(max - 1)
                }
                com.music.bitchord.ui.components.StepButton("+", stringResource(R.string.more), enabled = max < JmSavedQueues.MAX_QUEUES_LIMIT) {
                    JmSavedQueues.setMaxQueues(max + 1)
                }
            }
        },
    )
}

/** Settings > About and support: close the app after it sits idle in the background. */
@Composable
internal fun JmIdleStopRow() {
    val minutes by JmIdleStop.minutes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val last = remember { JmIdleStop.lastClosed() }
    val next = JmIdleStop.CHOICES.let { it[(it.indexOf(minutes) + 1).mod(it.size)] }
    SettingsRow(
        icon = SfIcons.SleepTimer,
        title = stringResource(R.string.jm_idle_stop_title),
        subtitle = stringResource(R.string.jm_idle_stop_subtitle) +
            if (last > 0) "\n" + stringResource(
                R.string.jm_idle_stop_last,
                android.text.format.DateUtils.formatDateTime(
                    context, last,
                    android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or
                        android.text.format.DateUtils.FORMAT_ABBREV_ALL,
                ),
            ) else "",
        trailing = {
            androidx.compose.material3.Text(
                if (minutes == 0) stringResource(R.string.jm_idle_stop_off) else stringResource(R.string.jm_idle_stop_minutes, minutes),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = { JmIdleStop.setMinutes(next) },
    )
}

