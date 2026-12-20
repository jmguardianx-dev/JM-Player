package com.music.bitchord.jmplayer

import com.music.bitchord.ui.components.liquidGlassRim
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import com.music.bitchord.ui.components.TopBarContentHeight
import com.music.bitchord.ui.components.topBarHeight
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.ui.graphics.Color
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.ArtworkMeshBackdrop
import com.music.bitchord.ui.player.rememberArtworkMesh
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
import androidx.compose.runtime.State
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
import androidx.compose.ui.unit.Dp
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
 * The Queues tab: opens on the playing queue, over the same artwork backdrop
 * as the player. The title is a menu of every queue; the pulsing button finds
 * the playing song. Search a queue, reorder by the handle, and use the song
 * menu for everything else. Tapping a song in a queue that isn't playing
 * switches to that queue and plays from it.
 */
@Composable
internal fun JmQueuesScreen(
    controller: MediaController?,
    playerQueue: List<Song>,
    playerIndex: Int,
    isPlaying: Boolean,
    contentPadding: PaddingValues,
    openSongMenu: (Song) -> Unit,
) {
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    val active by JmSavedQueues.active.collectAsStateWithLifecycle()
    val queues by JmSavedQueues.queues.collectAsStateWithLifecycle()
    // A queue that was removed, or became the playing one, falls back to the playing queue.
    val chosen = openKey?.takeIf { k -> k != active && queues.any { it.key == k } }
    BackHandler(enabled = chosen != null) { openKey = null }
    val key = chosen ?: active ?: PLAYING
    val art = playerQueue.getOrNull(playerIndex)?.thumbnailUrl
    val mesh = rememberArtworkMesh(art)
    Box(Modifier.fillMaxSize()) {
        ArtworkMeshBackdrop(mesh, Modifier.fillMaxSize())
        // The player's colours: light text over the artwork's dark wash.
        val scheme = MaterialTheme.colorScheme.copy(
            background = Color.Transparent,
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.7f),
            outline = Color.White.copy(alpha = 0.2f),
        )
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            QueueReview(
                key = key,
                playing = chosen == null,
                controller = controller,
                playerQueue = playerQueue,
                playerIndex = playerIndex,
                isPlaying = isPlaying,
                contentPadding = contentPadding,
                onChoose = { openKey = it },
                openSongMenu = openSongMenu,
            )
        }
    }
}

/** The queue title as a menu of every queue: the playing one first, the rest with a bin. */
@Composable
private fun QueuePicker(title: String, currentKey: String, playerQueue: List<Song>, onChoose: (String?) -> Unit) {
    val queues by JmSavedQueues.queues.collectAsStateWithLifecycle()
    val active by JmSavedQueues.active.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { open = true }.padding(vertical = 4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.jm_queue_pick), tint = Color.White)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val playingTitle = queues.firstOrNull { it.key == active }?.title
                ?: playerQueue.firstOrNull()?.playbackSource ?: stringResource(R.string.jm_queue_untitled)
            if (playerQueue.isNotEmpty()) DropdownMenuItem(
                text = { QueueItemText(playingTitle, stringResource(R.string.jm_queue_playing, pluralStringResource(R.plurals.song_count_plural, playerQueue.size, playerQueue.size)), current = currentKey == (active ?: PLAYING)) },
                onClick = { open = false; onChoose(null) },
            )
            val others = queues.filter { it.key != active }
            others.forEach { queue ->
                DropdownMenuItem(
                    text = { QueueItemText(queue.title, listOfNotNull(pluralStringResource(R.plurals.song_count_plural, queue.songCount, queue.songCount), queue.currentTitle).joinToString(" · "), current = currentKey == queue.key) },
                    onClick = { open = false; onChoose(queue.key) },
                    trailingIcon = {
                        IconButton(onClick = { JmSavedQueues.remove(queue.key); if (currentKey == queue.key) onChoose(null) }) {
                            Icon(SfIcons.Trash, stringResource(R.string.jm_queue_remove), modifier = Modifier.size(18.dp))
                        }
                    },
                )
            }
            if (others.isNotEmpty()) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.jm_queues_clear_others)) },
                    leadingIcon = { Icon(SfIcons.Trash, null, modifier = Modifier.size(18.dp)) },
                    onClick = { open = false; JmSavedQueues.clearOthers(); onChoose(null) },
                )
            }
            if (playerQueue.isEmpty() && others.isEmpty()) {
                DropdownMenuItem(text = { Text(stringResource(R.string.jm_queues_empty)) }, onClick = { open = false }, enabled = false)
            }
        }
    }
}

@Composable
private fun QueueItemText(title: String, detail: String, current: Boolean) {
    Column {
        Text(title, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A play button that pulses while music plays; it finds the playing song in the list. */
@Composable
private fun PulsingPlayButton(pulsing: Boolean, onClick: () -> Unit) {
    // The endless animation exists only while it pulses: an infinite transition
    // asks for a frame on every refresh (120 a second here) even when its value
    // isn't used, and this button sits on the page the app opens on.
    val scale: State<Float> = if (pulsing) {
        rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 1f,
            targetValue = 1.18f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "scale",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    IconButton(onClick = onClick) {
        Box(
            Modifier
                .size(34.dp)
                .graphicsLayer { val s = scale.value; scaleX = s; scaleY = s }
                .background(Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(BitChordIcons.Play, stringResource(R.string.jm_queue_jump), tint = Color.White, modifier = Modifier.size(16.dp))
        }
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
    onChoose: (String?) -> Unit,
    openSongMenu: (Song) -> Unit,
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
            onChoose(null)
        }
    }
    fun menu(i: Int, song: Song) {
        JmQueue.tabRow = JmTabRow(
            song = song,
            index = i,
            playing = playing,
            moveToNext = {
                if (playing) controller?.let { JmQueue.moveToNext(it, i, song) }
                else move(i, if (i < current) current else current + 1)
            },
            moveToEnd = { if (playing) controller?.let { JmQueue.moveToEnd(it, i, song) } else move(i, songs.lastIndex) },
            remove = { remove(i) },
        )
        openSongMenu(song)
    }

    val listState = rememberLazyListState()
    var query by rememberSaveable(key) { mutableStateOf("") }
    var highlight by remember(key) { mutableIntStateOf(-1) }
    var jumps by remember { mutableIntStateOf(0) }
    LaunchedEffect(highlight, jumps) {
        if (highlight >= 0) {
            listState.animateScrollToItem((highlight - 2).coerceAtLeast(0))
            delay(2_500)
            highlight = -1
        }
    }
    LaunchedEffect(key, songs.isNotEmpty()) { if (current in songs.indices) listState.scrollToItem((current - 2).coerceAtLeast(0)) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragStartCenter by remember { mutableFloatStateOf(0f) }
    var dragTarget by remember { mutableIntStateOf(-1) }
    fun computeDragTarget(): Int {
        if (dragFrom !in songs.indices) return -1
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.isEmpty()) return dragFrom
        val center = dragStartCenter + dragOffset
        val raw = when {
            center <= visible.first().offset -> visible.first().index
            center >= visible.last().offset + visible.last().size -> visible.last().index
            else -> visible.firstOrNull { center < it.offset + it.size }?.index ?: dragFrom
        }
        return raw.coerceIn(songs.indices)
    }

    // The header sits in the app bar's own row, beside the account button,
    // instead of under it: that row is otherwise empty on this tab.
    val barTop = topBarHeight() - TopBarContentHeight
    Column(Modifier.fillMaxSize().padding(top = barTop)) {
        Box(Modifier.height(TopBarContentHeight).padding(start = 22.dp, end = 72.dp), contentAlignment = Alignment.CenterStart) {
            Column {
                QueuePicker(title, key, playerQueue, onChoose)
                Text(
                    text = if (playing) stringResource(R.string.jm_queue_playing, pluralStringResource(R.plurals.song_count_plural, songs.size, songs.size))
                    else pluralStringResource(R.plurals.song_count_plural, songs.size, songs.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
            QueueSearchField(query, Modifier.weight(1f), endPadding = 4.dp) { query = it }
            if (!playing && songs.isNotEmpty()) {
                TextButton(onClick = { playFrom(current) }) { Text(stringResource(R.string.jm_queue_play_this), color = Color.White) }
            }
            if (songs.isNotEmpty()) {
                PulsingPlayButton(pulsing = playing && isPlaying) { query = ""; highlight = current; jumps++ }
            }
        }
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
                        rowBackground = Color.Transparent,
                        isCurrent = i == current,
                        isPlaying = playing && isPlaying,
                        activeTint = Color.White,
                        onClick = { query = ""; highlight = i; jumps++ },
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
                    val dropAbove = dragFrom >= 0 && i == dragTarget && dragTarget < dragFrom
                    val dropBelow = dragFrom >= 0 && i == dragTarget && dragTarget > dragFrom
                    Box(
                        Modifier
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                            .background(
                                when {
                                    i == highlight -> Color.White.copy(alpha = 0.22f)
                                    dragging -> Color.Black.copy(alpha = 0.35f)
                                    else -> Color.Transparent
                                },
                            ),
                    ) {
                        if (dropAbove) {
                            Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp)
                                    .height(2.dp)
                                    .background(Color.White, RoundedCornerShape(1.dp)),
                            )
                        }
                        SongRow(
                            song = song,
                            rowBackground = Color.Transparent,
                            isCurrent = i == current,
                            isPlaying = playing && isPlaying,
                            activeTint = Color.White,
                            onClick = { playFrom(i) },
                            onLongPress = { menu(i, song) },
                            onMore = { menu(i, song) },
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
                                                onDragStart = {
                                                    dragFrom = i
                                                    dragOffset = 0f
                                                    dragStartCenter = listState.layoutInfo.visibleItemsInfo
                                                        .firstOrNull { it.index == i }
                                                        ?.let { it.offset + it.size / 2f }
                                                        ?: 0f
                                                    dragTarget = i
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    dragOffset += amount.y
                                                    dragTarget = computeDragTarget()
                                                },
                                                onDragEnd = {
                                                    val to = computeDragTarget()
                                                    if (dragFrom in songs.indices && to in songs.indices && to != dragFrom) {
                                                        move(dragFrom, to)
                                                    }
                                                    dragFrom = -1
                                                    dragOffset = 0f
                                                    dragStartCenter = 0f
                                                    dragTarget = -1
                                                },
                                                onDragCancel = {
                                                    dragFrom = -1
                                                    dragOffset = 0f
                                                    dragStartCenter = 0f
                                                    dragTarget = -1
                                                },
                                            )
                                        },
                                )
                            },
                        )
                        if (dropBelow) {
                            Box(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp)
                                    .height(2.dp)
                                    .background(Color.White, RoundedCornerShape(1.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Search box over a queue: a glass capsule like the app's bars (translucent
 * white over the dark Queues tab, with the glass rim and hairline edge),
 * not a solid fill.
 */
@Composable
internal fun QueueSearchField(query: String, modifier: Modifier = Modifier, endPadding: Dp = 22.dp, onQueryChange: (String) -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = endPadding, top = 8.dp, bottom = 8.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.12f), shape)
            .liquidGlassRim(shape)
            .border(com.music.bitchord.ui.components.GLASS_EDGE_WIDTH, com.music.bitchord.ui.components.GLASS_EDGE_COLOR, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.jm_queue_search), style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.6f))
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, stringResource(R.string.clear), tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp))
            }
        }
    }
}
