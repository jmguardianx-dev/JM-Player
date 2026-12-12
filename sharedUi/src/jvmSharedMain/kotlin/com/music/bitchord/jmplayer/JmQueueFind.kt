package com.music.bitchord.jmplayer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.search
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.player.PlayerBackHandler
import com.music.bitchord.ui.player.QueueTracks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale
import org.jetbrains.compose.resources.stringResource

/** Queue search, Musicolet style: a match shows where it sits in the queue, it never plays. */
object JmQueueSearch {

    /**
     * Positions of the songs matching [query] in title, artist, album or file
     * name, in queue order. Case and accents are ignored; every word must match.
     */
    fun search(songs: List<Song>, query: String): List<Int> {
        val words = fold(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return songs.indices.filter { i ->
            val s = songs[i]
            val hay = fold(listOfNotNull(s.title, s.artist, s.albumName, s.localPath?.substringAfterLast('/')).joinToString(" "))
            words.all { it in hay }
        }
    }

    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
}

/** State behind the player queue's search. One player queue shows at a time. */
internal object JmQueueFind {
    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    /** Key of the row to tint after a result was picked. */
    var highlight by mutableStateOf<String?>(null)

    /**
     * Where the row with [key] sits in InlineQueue's LazyColumn. Mirrors its
     * layout: a heading only takes a slot when it, or a section before it, shows.
     */
    fun lazyIndex(tracks: QueueTracks, key: String, autoplayEnabled: Boolean): Int? {
        var index = 0
        val h = tracks.history
        if (h.isNotEmpty()) index++
        h.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { return index + it }
        index += h.size
        var before = h.isNotEmpty()
        if (before || tracks.user.isNotEmpty()) index++
        tracks.user.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { return index + it }
        index += tracks.user.size
        before = before || tracks.user.isNotEmpty()
        if (before || tracks.context.isNotEmpty()) index++
        tracks.context.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { return index + it }
        index += tracks.context.size
        before = before || tracks.context.isNotEmpty()
        val autoplayShown = autoplayEnabled || tracks.autoplay.isNotEmpty()
        if (before || autoplayShown) index++
        tracks.autoplay.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { return index + it }
        return null
    }

    /** The tint for a queue row; plain while it isn't the picked one. */
    @Composable
    fun tint(key: String): Modifier {
        val color by animateColorAsState(
            if (highlight == key) Color.White.copy(alpha = 0.16f) else Color.Transparent,
            tween(300),
        )
        return Modifier.background(color, RoundedCornerShape(10.dp))
    }
}

/** The search icon in the queue header. */
@Composable
internal fun JmQueueSearchButton(enabled: Boolean) {
    // Search closes with the queue, so it never reopens on its own.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { JmQueueFind.open = false; JmQueueFind.query = "" } }
    IconButton(onClick = { JmQueueFind.open = !JmQueueFind.open; JmQueueFind.query = "" }, enabled = enabled) {
        Icon(Icons.Rounded.Search, contentDescription = stringResource(Res.string.search), tint = Color.White)
    }
}

/**
 * Drawn over the queue list while searching. Picking a result closes the
 * search, scrolls the queue to that song and tints it for a moment.
 */
@Composable
internal fun JmQueueSearchPanel(tracks: QueueTracks, listState: LazyListState, autoplayEnabled: Boolean) {
    if (!JmQueueFind.open) return
    PlayerBackHandler(enabled = true) { JmQueueFind.open = false; JmQueueFind.query = "" }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val rows = remember(tracks) { tracks.history + tracks.user + tracks.context + tracks.autoplay }
    val hits = remember(rows, JmQueueFind.query) { JmQueueSearch.search(rows.map { it.song }, JmQueueFind.query) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f))
            .padding(horizontal = 16.dp),
    ) {
        SearchField(
            query = JmQueueFind.query,
            onQueryChange = { JmQueueFind.query = it },
            onSubmit = {},
            focusRequester = focus,
            placeholder = stringResource(Res.string.search),
            modifier = Modifier.padding(vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            itemsIndexed(hits, key = { _, i -> rows[i].key }) { _, i ->
                val track = rows[i]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            JmQueueFind.open = false
                            JmQueueFind.query = ""
                            JmQueueFind.highlight = track.key
                            lazyScroll(scope, listState, JmQueueFind.lazyIndex(tracks, track.key, autoplayEnabled))
                            scope.launch {
                                delay(2_500)
                                if (JmQueueFind.highlight == track.key) JmQueueFind.highlight = null
                            }
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${track.timelineIndex + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.width(44.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(track.song.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge)
                        Text(track.song.artist, color = Color.White.copy(alpha = 0.6f), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

private fun lazyScroll(scope: kotlinx.coroutines.CoroutineScope, listState: LazyListState, index: Int?) {
    if (index == null) return
    // A row or two of context above the match, as Musicolet does.
    scope.launch { listState.animateScrollToItem((index - 2).coerceAtLeast(0)) }
}
