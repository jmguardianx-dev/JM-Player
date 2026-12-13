package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import coil3.SingletonImageLoader
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.SettingsRow

/**
 * Settings' Clear image cache, which sits under the saved motion art row: it
 * now asks before clearing. It only ever cleared cover thumbnails; saved motion
 * art, artist photos and the files' own covers are not touched.
 */
@Composable
fun JmClearImageCacheRow(title: String) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    SettingsRow(
        icon = SfIcons.DeleteSweep,
        title = title,
        subtitle = stringResource(R.string.clear_image_cache_subtitle),
        onClick = { asking = true },
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.jm_cache_clear_title)) },
            text = { Text(stringResource(R.string.jm_cache_clear_body)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    val loader = SingletonImageLoader.get(context)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                    Toast.makeText(context, context.getString(R.string.image_cache_cleared), Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.jm_cache_clear_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.jm_cancel)) } },
        )
    }
}
