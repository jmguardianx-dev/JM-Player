package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
