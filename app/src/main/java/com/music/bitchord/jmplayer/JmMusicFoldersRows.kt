package com.music.bitchord.jmplayer

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SettingsRow

/**
 * Settings > Local Music > Music folders: one row per chosen folder with a
 * remove button, then Add folder. Built from BitChord's [SettingsRow].
 */
@Composable
internal fun JmMusicFoldersRows() {
    val context = LocalContext.current
    val folders by JmMusicFolders.folders.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        JmMusicFolders.add(context, folder.toString())
    }
    Column {
        if (folders.isEmpty()) {
            SettingsRow(
                icon = SfIcons.Folder,
                title = stringResource(R.string.jm_music_folders),
                subtitle = stringResource(R.string.jm_music_folders_none),
            )
        }
        folders.forEach { uri ->
            SettingsRow(
                icon = SfIcons.Folder,
                title = JmMusicFolders.label(uri),
                subtitle = JmMusicFolders.displayPath(uri),
                trailing = {
                    IconButton(onClick = { JmMusicFolders.remove(context, uri) }) {
                        Icon(
                            SfIcons.Trash,
                            contentDescription = stringResource(R.string.jm_music_folders_remove),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            )
            RowDivider()
        }
        if (folders.isEmpty()) RowDivider()
        SettingsRow(
            icon = SfIcons.Add,
            title = stringResource(R.string.jm_music_folders_add),
            subtitle = stringResource(R.string.jm_music_folders_add_subtitle),
            onClick = { picker.launch(null) },
        )
    }
}
