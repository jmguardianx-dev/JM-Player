package com.music.bitchord.jmplayer

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.SettingsRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings > Online and artwork > Tidal keys: the owner's own Tidal app keys (see [JmTidalApi]). */
@Composable
internal fun JmTidalKeysRow() {
    val context = LocalContext.current
    val keys by JmTidalApi.keys.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    SettingsRow(
        icon = SfIcons.Key,
        title = stringResource(R.string.jm_tidal_keys),
        subtitle = keys?.let { stringResource(R.string.jm_tidal_keys_on, it.take(6) + "…") }
            ?: stringResource(R.string.jm_tidal_keys_off),
        onClick = { open = true },
    )
    if (!open) return
    val scope = rememberCoroutineScope()
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val checking = stringResource(R.string.jm_tidal_keys_checking)
    val ok = stringResource(R.string.jm_tidal_keys_ok)
    AlertDialog(
        onDismissRequest = { if (!busy) open = false },
        title = { Text(stringResource(R.string.jm_tidal_keys)) },
        text = {
            Column {
                Text(stringResource(R.string.jm_tidal_keys_body), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.tidal.com/dashboard"))) }
                }) { Text(stringResource(R.string.jm_tidal_keys_open)) }
                OutlinedTextField(
                    value = id, onValueChange = { id = it }, singleLine = true,
                    label = { Text(stringResource(R.string.jm_tidal_client_id)) }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = secret, onValueChange = { secret = it }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.jm_tidal_client_secret)) }, modifier = Modifier.fillMaxWidth(),
                )
                note?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && id.isNotBlank() && secret.isNotBlank(), onClick = {
                busy = true; note = checking
                scope.launch {
                    JmTidalApi.save(context, id, secret)
                    val fail = withContext(Dispatchers.IO) { JmTidalApi.check() }
                    busy = false
                    when (fail?.fail) {
                        null -> { note = ok; open = false; JmMotionArt.scheduleBackground(context) }
                        JmTidalApi.Fail.OFFLINE -> { note = context.getString(R.string.jm_motion_offline) }
                        JmTidalApi.Fail.BAD_KEYS -> {
                            JmTidalApi.clear(context)
                            note = context.getString(R.string.jm_tidal_keys_bad, fail.code?.takeIf { it > 0 }?.let { " ($it)" }.orEmpty())
                        }
                        else -> note = context.getString(R.string.jm_motion_tidal_unreachable) +
                            fail.code?.takeIf { it > 0 }?.let { " ($it)" }.orEmpty()
                    }
                }
            }) { Text(stringResource(R.string.jm_tidal_keys_save)) }
        },
        dismissButton = {
            if (keys != null) {
                TextButton(enabled = !busy, onClick = { JmTidalApi.clear(context); open = false }) {
                    Text(stringResource(R.string.jm_tidal_keys_remove), color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(enabled = !busy, onClick = { open = false }) { Text(stringResource(R.string.jm_cancel)) }
            }
        },
    )
}
