package com.music.bitchord.jmplayer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.toSong
import com.music.bitchord.ui.components.ActionRow
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.SheetHeading
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.StepButton
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.SettingsRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** Key the Queues tab uses for a playing queue the store has no name for yet. */
private const val PLAYING = "\u0000playing"

/**
 * The Queues tab (Phase 3): every saved queue, the playing one first, plus
 * queue settings. Opening a queue reviews it without switching playback:
 * search it, reorder by the handle, move or remove songs. Tapping a song in a
 * queue that isn't playing switches to that queue and plays from it.
 */
@Composable
internal fun JmQueuesScreen(
    controller: MediaController?,
    playerQueue: List<Song>,
    playerIndex: Int,
    isPlaying: Boolean,
    contentPadding: PaddingValues,
) {
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = openKey != null) { openKey = null }
    val active by JmSavedQueues.active.collectAsStateWithLifecycle()
    val key = openKey
    if (key == null) {
        QueueList(playerQueue, playerIndex, contentPadding) { openKey = it }
    } else {
        val playing = key == PLAYING || key == active
        QueueReview(
            key = key,
            playing = playing,
            controller = controller,
            playerQueue = playerQueue,
            playerIndex = playerIndex,
            isPlaying = isPlaying,
            contentPadding = contentPadding,
            onBack = { openKey = null },
        )
    }
}

@Composable
private fun QueueList(
    playerQueue: List<Song>,
    playerIndex: Int,
    contentPadding: PaddingValues,
    onOpen: (String) -> Unit,
) {
    val queues by JmSavedQueues.queues.collectAsStateWithLifecycle()
    val active by JmSavedQueues.active.collectAsStateWithLifecycle()
    val others = queues.filter { it.key != active }
    val playingInfo = queues.firstOrNull { it.key == active }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Text(
                text = stringResource(R.string.jm_tab_queues),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 8.dp),
            )
        }
        if (playerQueue.isNotEmpty()) {
            item(key = "playing") {
                QueueRow(
                    title = playingInfo?.title ?: playerQueue.getOrNull(playerIndex)?.playbackSource
                        ?: stringResource(R.string.jm_queue_untitled),
                    detail = listOfNotNull(
                        pluralStringResource(R.plurals.song_count_plural, playerQueue.size, playerQueue.size),
                        playerQueue.getOrNull(playerIndex)?.title,
                    ).joinToString(" · "),
                    playing = true,
                    onClick = { onOpen(active ?: PLAYING) },
                    onRemove = null,
                )
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            }
        }
        itemsIndexed(others, key = { _, q -> q.key }) { _, queue ->
            QueueRow(
                title = queue.title,
                detail = listOfNotNull(
                    pluralStringResource(R.plurals.song_count_plural, queue.songCount, queue.songCount),
                    queue.currentTitle,
                ).joinToString(" · "),
                playing = false,
                onClick = { onOpen(queue.key) },
                onRemove = { JmSavedQueues.remove(queue.key) },
            )
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
        }
        if (playerQueue.isEmpty() && others.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.jm_queues_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                )
            }
        }
        if (others.isNotEmpty()) {
            item { ActionRow(SfIcons.Trash, stringResource(R.string.jm_queues_clear_others)) { JmSavedQueues.clearOthers() } }
        }
        item { QueueSettings() }
    }
}

@Composable
private fun QueueSettings() {
    val max by JmSavedQueues.maxQueues.collectAsStateWithLifecycle()
    val showHistory by AppSettings.showQueueHistory.collectAsStateWithLifecycle()
    val swipeNext by AppSettings.swipeToPlayNext.collectAsStateWithLifecycle()
    Column {
        SheetHeading(stringResource(R.string.jm_queue_settings).uppercase(Locale.getDefault()))
        SettingsRow(
            title = stringResource(R.string.jm_queues_keep, max),
            subtitle = stringResource(R.string.jm_queues_keep_subtitle),
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepButton("−", stringResource(R.string.less), enabled = max > JmSavedQueues.MIN_QUEUES) {
                        JmSavedQueues.setMaxQueues(max - 1)
                    }
                    StepButton("+", stringResource(R.string.more), enabled = max < JmSavedQueues.MAX_QUEUES_LIMIT) {
                        JmSavedQueues.setMaxQueues(max + 1)
                    }
                }
            },
        )
        SettingsRow(
            title = stringResource(R.string.show_queue_history),
            trailing = { IosSwitch(checked = showHistory, onCheckedChange = AppSettings::setShowQueueHistory) },
            onClick = { AppSettings.setShowQueueHistory(!showHistory) },
        )
        SettingsRow(
            title = stringResource(R.string.jm_queue_swipe),
            value = stringResource(if (swipeNext) R.string.jm_queue_move_next else R.string.jm_queue_swipe_end),
            onClick = { AppSettings.setSwipeToPlayNext(!swipeNext) },
        )
    }
}

@Composable
private fun QueueReview(
    key: String,
    playing: Boolean,
    controller: MediaController?,
    playerQueue: List<Song>,
    playerIndex: Int,
    isPlaying: Boolean,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val queues by JmSavedQueues.queues.collectAsStateWithLifecycle()
    val info = queues.firstOrNull { it.key == key }
    // A saved queue is edited here and written back; the playing one is the player's.
    val saved = remember(key) { mutableStateListOf<Song>() }
    var savedIndex by remember(key) { mutableIntStateOf(0) }
    var savedPosition by remember(key) { mutableStateOf(0L) }
    LaunchedEffect(key, playing) {
        if (!playing) JmSavedQueues.snapshot(key)?.let {
            saved.clear(); saved.addAll(it.songs); savedIndex = it.index; savedPosition = it.positionMs
        }
    }
    val songs: List<Song> = if (playing) playerQueue else saved
    val current = if (playing) playerIndex else savedIndex
    val title = info?.title ?: playerQueue.getOrNull(playerIndex)?.playbackSource ?: stringResource(R.string.jm_queue_untitled)

    fun persist() = JmSavedQueues.saveEdited(key, saved.toList(), savedIndex, savedPosition)
    fun move(from: Int, to: Int) {
        if (from == to || from !in songs.indices || to !in songs.indices) return
        if (playing) controller?.moveMediaItem(from, to) else {
            saved.add(to, saved.removeAt(from))
            savedIndex = JmQueueEdits.indexAfterMove(savedIndex, from, to)
            persist()
        }
    }
    fun remove(i: Int) {
        if (i !in songs.indices) return
        if (playing) controller?.removeMediaItem(i) else if (saved.size > 1) {
            saved.removeAt(i)
            savedIndex = JmQueueEdits.indexAfterRemove(savedIndex, i, saved.size)
            persist()
        }
    }
    fun playFrom(i: Int) {
        val c = controller ?: return
        if (playing) {
            c.seekTo(i, 0L)
            c.play()
        } else scope.launch {
            val timeline = playerQueue.takeIf { it.size == c.mediaItemCount }
                ?: (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            JmSavedQueues.switchTo(key, c, timeline, startIndex = i, play = true)
        }
    }

    val listState = rememberLazyListState()
    var query by rememberSaveable(key) { mutableStateOf("") }
    var highlight by remember(key) { mutableIntStateOf(-1) }
    LaunchedEffect(highlight) {
        if (highlight >= 0) {
            listState.animateScrollToItem(highlight)
            delay(2_500)
            highlight = -1
        }
    }
    LaunchedEffect(key) { if (current in songs.indices) listState.scrollToItem(current) }
    var menuFor by remember { mutableIntStateOf(-1) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (playing) stringResource(R.string.jm_queue_playing, pluralStringResource(R.plurals.song_count_plural, songs.size, songs.size))
                    else pluralStringResource(R.plurals.song_count_plural, songs.size, songs.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!playing && songs.isNotEmpty()) {
                TextButton(onClick = { playFrom(current) }) { Text(stringResource(R.string.jm_queue_play_this)) }
            }
        }
        QueueSearchField(query) { query = it }
        val results = remember(query, songs.size, songs.firstOrNull(), songs.lastOrNull()) { JmQueueEdits.search(songs, query) }
        if (query.isNotBlank()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())) {
                if (results.isEmpty()) item {
                    Text(stringResource(R.string.jm_queue_no_match, query.trim()), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(22.dp))
                }
                itemsIndexed(results, key = { _, i -> "r$i" }) { _, i ->
                    // Shows where the song is; never plays it.
                    SongRow(
                        song = songs[i],
                        trackNumber = i + 1,
                        isCurrent = i == current,
                        isPlaying = playing && isPlaying,
                        onClick = { query = ""; highlight = i },
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
            ) {
                itemsIndexed(songs, key = { i, s -> s.queueEntryId ?: "$i:${s.videoId}" }) { i, song ->
                    val dragging = i == dragFrom
                    Box(
                        Modifier
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                            .background(
                                if (i == highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                else MaterialTheme.colorScheme.background,
                            ),
                    ) {
                        SongRow(
                            song = song,
                            trackNumber = i + 1,
                            isCurrent = i == current,
                            isPlaying = playing && isPlaying,
                            onClick = { playFrom(i) },
                            onLongPress = { menuFor = i },
                            onMore = { menuFor = i },
                            trailing = {
                                Icon(
                                    Icons.Rounded.DragHandle,
                                    contentDescription = stringResource(R.string.jm_queue_drag),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .padding(6.dp)
                                        .pointerInput(key, i, songs.size) {
                                            detectDragGestures(
                                                onDragStart = { dragFrom = i; dragOffset = 0f },
                                                onDrag = { change, amount -> change.consume(); dragOffset += amount.y },
                                                onDragEnd = {
                                                    val rowPx = listState.layoutInfo.visibleItemsInfo
                                                        .firstOrNull { it.index == dragFrom }?.size?.toFloat() ?: 1f
                                                    val to = (dragFrom + (dragOffset / rowPx).roundToInt()).coerceIn(songs.indices)
                                                    move(dragFrom, to)
                                                    dragFrom = -1; dragOffset = 0f
                                                },
                                                onDragCancel = { dragFrom = -1; dragOffset = 0f },
                                            )
                                        },
                                )
                            },
                        )
                        DropdownMenu(expanded = menuFor == i, onDismissRequest = { menuFor = -1 }) {
                            if (i != current) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.jm_queue_move_next)) }, onClick = {
                                    menuFor = -1
                                    if (playing) controller?.let { JmQueue.moveToNext(it, i, song) }
                                    else move(i, if (i < current) current else current + 1)
                                })
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.jm_queue_move_end)) }, onClick = {
                                menuFor = -1
                                if (playing) controller?.let { JmQueue.moveToEnd(it, i, song) } else move(i, songs.lastIndex)
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.jm_queue_remove_song)) }, onClick = {
                                menuFor = -1
                                remove(i)
                            })
                        }
                    }
                }
            }
        }
    }
}

/** Search box over a queue, styled like BitChord's playlist search. */
@Composable
internal fun QueueSearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.jm_queue_search), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, stringResource(R.string.clear), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp))
            }
        }
    }
}
