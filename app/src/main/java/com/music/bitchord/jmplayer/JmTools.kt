package com.music.bitchord.jmplayer

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.toSong
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.components.ActionRow
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.SettingsRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.update

/**
 * Phase 5's lyrics and library tools (SCOPE.md, Lyrics and Library health):
 * which tool screens are open, the frame they share, and where they're opened
 * from (the song menu and Settings > Local music).
 *
 * Screens stack: the health check can open the tag editor on top of itself,
 * and closing it goes back to the check.
 */
object JmTools {
    sealed interface Tool {
        data class Tags(val songs: List<Song>) : Tool
        data class EditLyrics(val song: Song) : Tool
        data class Spectrogram(val song: Song) : Tool
        data class EmbedOne(val entry: JmLyricsStore.Entry) : Tool
        data object Review : Tool
        data object EmbedLrc : Tool
        data object Health : Tool
        data object Duplicates : Tool
        data object Performance : Tool
        data object Network : Tool
        data class DeleteMany(val songs: List<Song>) : Tool
        data class AddToPlaylist(val songs: List<Song>) : Tool
        data object DeletePlaylists : Tool
        /** The version history, or What's new when [releases] is given. */
        data class Changelog(val releases: List<JmChangelog.Release>?) : Tool
    }

    /** The player, set by the host, for actions started outside it (Play next on a selection). */
    @Volatile var controller: MediaController? = null

    fun playNext(songs: List<Song>) { controller?.jmPlayNext(songs) }

    val open = MutableStateFlow<List<Tool>>(emptyList())

    fun show(tool: Tool) = open.update { it + tool }
    fun close(tool: Tool) = open.update { list -> list.toMutableList().also { it.remove(tool) } }

    /** Asks for All files access first when the tools can't write yet. */
    fun canWrite(): Boolean {
        if (JmFiles.canWrite()) return true
        JmFiles.askAccess.value = true
        return false
    }

    fun toast(context: Context, outcome: JmTagWriter.Outcome) {
        val res = when (outcome) {
            JmTagWriter.Outcome.SAVED -> R.string.jm_tools_saved
            JmTagWriter.Outcome.LATER -> R.string.jm_tools_saved_later
            JmTagWriter.Outcome.NOT_FLAC -> R.string.jm_tools_not_flac
            JmTagWriter.Outcome.FAILED -> R.string.jm_tools_failed
        }
        Toast.makeText(context, res, Toast.LENGTH_LONG).show()
    }
}

/** Full-screen frame every tool screen uses: a back arrow, a title, actions, then the content. */
@Composable
internal fun JmToolScreen(
    title: String,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    JmPages.Host(onClose = onClose) { inDialog ->
        if (!inDialog) BackHandler(enabled = true) { onClose() }
        val bottomInset = JmPages.bottomInset(inDialog)
        Surface(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(bottom = bottomInset),
            ) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(SfIcons.ArrowBack, contentDescription = stringResource(R.string.jm_tools_back))
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    actions()
                }
                Box(Modifier.weight(1f)) { Column(Modifier.fillMaxSize(), content = content) }
            }
        }
    }
}

/** Hosts the open tool screens, and tells [JmTagWriter] which song is playing. */
@Composable
internal fun JmToolsHost(controller: MediaController?, viewModel: MainViewModel) {
    val context = LocalContext.current
    val open by JmTools.open.collectAsStateWithLifecycle()
    DisposableEffect(controller) {
        JmTools.controller = controller
        onDispose { if (JmTools.controller === controller) JmTools.controller = null }
    }
    // The playback service tells JmTagWriter about every song change itself;
    // this only covers the moment the app opens onto a song already playing.
    DisposableEffect(controller) {
        val c = controller
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = JmTagWriter.onTrack(context, mediaItem)
        }
        c?.addListener(listener)
        JmTagWriter.onTrack(context, c?.currentMediaItem)
        onDispose { c?.removeListener(listener) }
    }
    // What's new, once, on the first open after an update (any way it was installed).
    LaunchedEffect(Unit) {
        val news = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { JmChangelog.whatsNew(context.applicationContext) }
        if (news != null) JmTools.show(JmTools.Tool.Changelog(news))
    }
    val notice by JmTagWriter.notices.collectAsStateWithLifecycle()
    LaunchedEffect(notice) {
        val text = notice ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        JmTagWriter.notices.value = null
    }

    for (tool in open) {
        val done = { JmTools.close(tool) }
        when (tool) {
            is JmTools.Tool.Tags -> JmTagEditor(tool.songs, onDone = done)
            is JmTools.Tool.EditLyrics -> JmLyricsEditor(tool.song, controller, viewModel, onDone = done)
            is JmTools.Tool.Spectrogram -> JmSpectrogramScreen(tool.song, onDone = done)
            is JmTools.Tool.EmbedOne -> JmLyricsCompareScreen(tool.entry, onDone = done)
            JmTools.Tool.Review -> JmLyricsReview(onDone = done)
            JmTools.Tool.EmbedLrc -> JmEmbedLrcScreen(onDone = done)
            JmTools.Tool.Health -> JmHealthScreen(onDone = done)
            JmTools.Tool.Duplicates -> JmDuplicatesScreen(controller, onDone = done)
            JmTools.Tool.Performance -> JmPerformanceScreen(onDone = done)
            JmTools.Tool.Network -> JmNetScreen(onDone = done)
            is JmTools.Tool.DeleteMany -> JmDeleteManyDialog(tool.songs, controller, onDone = done)
            is JmTools.Tool.AddToPlaylist -> JmAddToPlaylistDialog(tool.songs, onDone = done)
            JmTools.Tool.DeletePlaylists -> JmDeletePlaylistsDialog(onDone = done)
            is JmTools.Tool.Changelog -> JmChangelogScreen(tool.releases, onDone = done)
        }
    }
}

/** Song menu rows for a song file: Edit tags, Edit lyrics, and Embed lyrics when some were fetched. */
@Composable
internal fun JmToolRows(menu: JmFileMenu, accent: Color) {
    val song = menu.song
    if (!song.localPath.isNullOrBlank()) {
        ActionRow(icon = SfIcons.GraphicEq, label = stringResource(R.string.jm_gram_title), accent = accent) {
            menu.close(); JmTools.show(JmTools.Tool.Spectrogram(song))
        }
    }
    if (song.localPath?.let(JmFlacTags::taggable) != true) return // FLAC or MP3
    val entries by JmLyricsStore.entries.collectAsStateWithLifecycle()
    val fetched = song.localUri?.let { entries[it] }?.takeIf { !it.embedded }
    if (fetched != null) {
        ActionRow(icon = SfIcons.Download, label = stringResource(R.string.jm_lyrics_embed_fetched), accent = accent) {
            menu.close(); JmTools.show(JmTools.Tool.EmbedOne(fetched))
        }
    }
    ActionRow(icon = SfIcons.Notes, label = stringResource(R.string.jm_lyrics_edit), accent = accent) {
        menu.close(); JmTools.show(JmTools.Tool.EditLyrics(song))
    }
    ActionRow(icon = SfIcons.LocalOffer, label = stringResource(R.string.jm_tags_edit), accent = accent) {
        menu.close(); JmTools.show(JmTools.Tool.Tags(listOf(song)))
    }
}

/** Settings > Local music: the library tools. */
@Composable
internal fun JmLibraryToolsRows() {
    val pending by JmLyricsStore.pending.collectAsStateWithLifecycle()
    SettingsRow(
        icon = SfIcons.LibraryHealth,
        title = stringResource(R.string.jm_health),
        subtitle = stringResource(R.string.jm_health_subtitle),
        onClick = { JmTools.show(JmTools.Tool.Health) },
    )
    SettingsRow(
        icon = SfIcons.ContentCopy,
        title = stringResource(R.string.jm_dupes),
        subtitle = stringResource(R.string.jm_dupes_subtitle),
        onClick = { JmTools.show(JmTools.Tool.Duplicates) },
    )
    SettingsRow(
        icon = SfIcons.Notes,
        title = stringResource(R.string.jm_review),
        subtitle = if (pending.isEmpty()) stringResource(R.string.jm_review_none) else stringResource(R.string.jm_review_count, pending.size),
        onClick = { JmTools.show(JmTools.Tool.Review) },
    )
    SettingsRow(
        icon = SfIcons.FileDownload,
        title = stringResource(R.string.jm_lrc_bulk),
        subtitle = stringResource(R.string.jm_lrc_bulk_subtitle),
        onClick = { JmTools.show(JmTools.Tool.EmbedLrc) },
    )
}
