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
    SettingsRow(
        icon = SfIcons.Upgrade,
        title = stringResource(R.string.jm_check_for_updates),
        subtitle = if (checking) {
            stringResource(R.string.jm_checking_for_updates)
        } else {
            stringResource(R.string.jm_current_version, BuildConfig.VERSION_NAME)
        },
        enabled = !checking,
        onClick = {
            checking = true
            scope.launch {
                val message = when (val result = JmUpdateCheck.check()) {
                    is JmUpdateCheck.Result.Available ->
                        context.getString(R.string.jm_update_available, result.version)
                    JmUpdateCheck.Result.UpToDate -> context.getString(R.string.jm_up_to_date)
                    JmUpdateCheck.Result.NoReleases -> context.getString(R.string.jm_no_releases)
                    is JmUpdateCheck.Result.Failed ->
                        context.getString(R.string.jm_update_check_failed, result.message)
                }
                checking = false
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        },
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
