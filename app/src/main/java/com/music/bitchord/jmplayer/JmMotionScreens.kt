package com.music.bitchord.jmplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.canvas.CommunityCanvas
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.player.AndroidCanvasArtworkPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class StateLook(val label: Int, val tint: Color)

private fun lookOf(state: JmMotionAlbums.State) = when (state) {
    JmMotionAlbums.State.HAS -> StateLook(R.string.jm_motion_state_has, JmTint.Green)
    JmMotionAlbums.State.NONE -> StateLook(R.string.jm_motion_state_none, JmTint.Orange)
    JmMotionAlbums.State.NOT_CHECKED -> StateLook(R.string.jm_motion_state_unchecked, JmTint.Gray)
}

/** The library grouped into albums, worked out off the main thread whenever the songs or the store change. */
@Composable
private fun rememberMotionAlbums(items: List<JmLibraryScan.Item>): List<JmMotionAlbums.Album>? {
    val index by JmMotionArt.index.collectAsStateWithLifecycle()
    val albums by produceState<List<JmMotionAlbums.Album>?>(null, items, index) {
        value = withContext(Dispatchers.IO) { JmMotionAlbums.group(items, index) }
    }
    return albums
}

/**
 * Library health > Motion art: how many albums have a clip, which don't, and
 * which could have one from another release. Look in other releases and
 * Refresh run only when tapped. Search and look only: nothing found in other
 * releases is downloaded, tagged or embedded.
 */
@Composable
internal fun JmMotionSection(items: List<JmLibraryScan.Item>) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { JmMotionFinder.load(context) }
    val albums = rememberMotionAlbums(items)
    val found by JmMotionFinder.found.collectAsStateWithLifecycle()
    val progress by JmMotionFinder.progress.collectAsStateWithLifecycle()
    val last by JmMotionFinder.last.collectAsStateWithLifecycle()
    val online by JmOnline.enabled.collectAsStateWithLifecycle()
    var list by remember { mutableStateOf<Int?>(null) }

    val all = albums.orEmpty()
    // An album whose own release has motion art counts as With, saved yet or not.
    val with = all.count { JmMotionFinder.hasMotion(it, found[it.key]) }
    val missing = all.filter { !JmMotionFinder.hasMotion(it, found[it.key]) }
    val elsewhere = missing.count { JmMotionFinder.others(it, found[it.key]).isNotEmpty() }
    // Looked through already: left out of the next look, which Refresh or an album's page updates.
    val toLook = missing.filter { it.key !in found }

    Column(Modifier.animateContentSize()) {
        JmHeader(stringResource(R.string.jm_motion_section))
        JmCard {
            // One row: the page behind it has the Without, Elsewhere and With tabs, each with its count.
            JmRowShell(SfIcons.Animation, if (missing.isNotEmpty()) JmTint.Orange else if (with > 0) JmTint.Green else JmTint.Gray,
                stringResource(R.string.jm_motion_albums),
                stringResource(R.string.jm_motion_albums_sub, with, missing.size, elsewhere),
                value = all.size,
                onClick = if (all.isNotEmpty()) ({ list = if (elsewhere > 0) TAB_ELSEWHERE else if (missing.isNotEmpty()) TAB_WITHOUT else TAB_WITH }) else null)
            val run = progress
            if (run != null) {
                JmDivider(52.dp)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    run.total == 0 -> stringResource(R.string.jm_motion_refresh_reading)
                                    run.run == JmMotionFinder.Run.LOOK -> stringResource(R.string.jm_motion_looking, run.done, run.total)
                                    else -> stringResource(R.string.jm_motion_refreshing, run.done, run.total)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                listOfNotNull(run.current, pluralStringResource(R.plurals.jm_motion_found_n, run.found, run.found)).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { JmMotionFinder.stop() }) { Text(stringResource(R.string.jm_quality_stop)) }
                    }
                    val p by animateFloatAsState(if (run.total == 0) 0f else run.done / run.total.toFloat(), label = "motion")
                    if (run.total == 0) LinearProgressIndicator(color = JmTint.Teal, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape))
                    else LinearProgressIndicator(progress = { p }, color = JmTint.Teal, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape))
                }
            }
        }
        JmFooter(stringResource(R.string.jm_motion_footer))
    }

    list?.let { tab ->
        JmMotionList(all, found, tab, onDone = { list = null })
    }
}

private const val TAB_WITHOUT = 0
private const val TAB_ELSEWHERE = 1
private const val TAB_WITH = 2

/** Albums with or without motion art, with search; a tap opens the finder. */
@Composable
private fun JmMotionList(
    albums: List<JmMotionAlbums.Album>,
    found: Map<String, JmMotionFinder.Elsewhere>,
    startTab: Int,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val running by JmMotionFinder.progress.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(startTab) }
    var query by remember { mutableStateOf("") }
    // 2.0: Albums mode (one clip per album) or Songs mode (a clip for one song).
    var songMode by rememberSaveable { mutableStateOf(false) }
    val index by JmMotionArt.index.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<String?>(null) }
    fun others(a: JmMotionAlbums.Album) = JmMotionFinder.others(a, found[a.key])
    val online by JmOnline.enabled.collectAsStateWithLifecycle()
    val last by JmMotionFinder.last.collectAsStateWithLifecycle()
    fun has(a: JmMotionAlbums.Album) = JmMotionFinder.hasMotion(a, found[a.key])
    val withCount = albums.count { has(it) }
    val withoutCount = albums.size - withCount
    val elsewhereCount = albums.count { others(it).isNotEmpty() }
    // Looked through already: left out of the next look, which Refresh or an album's page updates.
    val toLook = albums.filter { !has(it) && it.key !in found }
    val songs = remember(albums, index, songMode) { if (songMode) songEntries(albums, index) else emptyList() }
    // Songs mode's tabs: no clip, a clip of the song's own, the album's clip.
    var songTab by rememberSaveable { mutableStateOf(SONG_WITHOUT) }
    val ownKeys = remember(songs, index) {
        songs.filter { e -> index.songs[e.key.removePrefix("track:")]?.let(JmMotionArt::hasFile) == true }.map { it.key }.toSet()
    }
    fun songTabOf(e: JmMotionAlbums.Album) = when {
        !e.hasClip -> SONG_WITHOUT
        e.key in ownKeys -> SONG_OWN
        else -> SONG_ALBUM
    }
    val songCounts = remember(songs, ownKeys) { IntArray(3).also { c -> songs.forEach { c[songTabOf(it)]++ } } }
    val shown = remember(albums, songs, found, tab, query, songMode, songTab, ownKeys) {
        if (songMode) return@remember songs.filter { e ->
            if (query.isNotBlank()) e.title.contains(query, true) || e.artist.contains(query, true) || e.songs.first().song.albumName.orEmpty().contains(query, true)
            else songTabOf(e) == songTab
        }
        albums.filter {
            if (query.isNotBlank()) return@filter true
            when (tab) {
                TAB_WITHOUT -> !has(it)
                TAB_ELSEWHERE -> others(it).isNotEmpty()
                else -> has(it)
            }
        }
            // Album, artist or any of its songs' titles; a search looks at every tab's albums.
            .filter { query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true) || it.songs.any { s -> s.title.contains(query, true) } }
            // Albums with motion art on another release come first.
            .sortedByDescending { others(it).isNotEmpty() }
    }
    JmPage(
        stringResource(R.string.jm_motion_section), onDone,
        actions = {
            // Look in other releases: every album without motion art not looked through yet.
            IconButton(enabled = running == null && online && toLook.isNotEmpty(), onClick = { JmMotionFinder.lookAll(context, toLook) }) {
                Icon(SfIcons.Cloud, stringResource(R.string.jm_motion_look_all),
                    tint = if (online && toLook.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(enabled = running == null, onClick = { JmMotionFinder.refreshAll(context) }) {
                Icon(SfIcons.Cached, stringResource(R.string.jm_motion_refresh), tint = MaterialTheme.colorScheme.primary)
            }
        },
    ) {
        item(key = "seg") {
            Column(Modifier.padding(top = 4.dp)) {
                JmSegmented(
                    listOf(stringResource(R.string.jm_motion_mode_albums), stringResource(R.string.jm_motion_mode_songs)),
                    if (songMode) 1 else 0, { songMode = it == 1 }, Modifier.padding(bottom = 8.dp),
                )
                if (songMode) JmSegmented(
                    listOf(
                        stringResource(R.string.jm_motion_tab_without) + " ${songCounts[SONG_WITHOUT]}",
                        stringResource(R.string.jm_motion_tab_own) + " ${songCounts[SONG_OWN]}",
                        stringResource(R.string.jm_motion_tab_album_clip) + " ${songCounts[SONG_ALBUM]}",
                    ),
                    songTab, { songTab = it },
                )
                if (!songMode) JmSegmented(
                    listOf(
                        stringResource(R.string.jm_motion_tab_without) + " $withoutCount",
                        stringResource(R.string.jm_motion_tab_elsewhere) + " $elsewhereCount",
                        stringResource(R.string.jm_motion_tab_with) + " $withCount",
                    ),
                    tab, { tab = it },
                )
                // What the two buttons in the bar do, and how the last run ended.
                if (running == null) {
                    Text(
                        listOfNotNull(
                            when {
                                !online -> stringResource(R.string.jm_motion_offline_short)
                                toLook.isEmpty() -> stringResource(R.string.jm_motion_look_none)
                                else -> pluralStringResource(R.plurals.jm_motion_look_sub, toLook.size, toLook.size)
                            },
                            last?.let { l ->
                                if (l.run == JmMotionFinder.Run.LOOK) pluralStringResource(R.plurals.jm_motion_last, l.found, l.found)
                                else pluralStringResource(R.plurals.jm_motion_refresh_last, l.found, l.found)
                            },
                        ).joinToString(" "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                running?.let { r ->
                    Text(
                        if (r.total == 0) stringResource(R.string.jm_motion_refresh_reading)
                        else if (r.run == JmMotionFinder.Run.LOOK) stringResource(R.string.jm_motion_looking, r.done, r.total)
                        else stringResource(R.string.jm_motion_refreshing, r.done, r.total),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                JmSearchField(query, { query = it }, stringResource(R.string.jm_motion_search))
            }
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                    JmCard { JmRowShell(SfIcons.Check, JmTint.Green, stringResource(R.string.jm_motion_list_empty), null) }
                }
            }
        }
        itemsIndexed(shown, key = { _, it -> it.key }) { i, a ->
            Column(Modifier.animateItem().jmAppear(i)) {
                Row(
                    Modifier.fillMaxWidth().clickable { open = a.key }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JmArt(a.artUrl, size = 52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            a.artist + " · " + pluralStringResource(R.plurals.jm_motion_songs, a.songs.size, a.songs.size),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        others(a).takeIf { it.isNotEmpty() }?.let { names ->
                            Text(
                                stringResource(R.string.jm_motion_on, names.joinToString(", ")),
                                style = MaterialTheme.typography.bodySmall, color = JmTint.Teal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val look = if (JmMotionFinder.ownWaiting(a, found[a.key])) StateLook(R.string.jm_motion_state_own, JmTint.Blue)
                            else if (songMode && songTabOf(a) == SONG_ALBUM) StateLook(R.string.jm_motion_state_album, JmTint.Green) else lookOf(a.state)
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            JmPill(stringResource(look.label), look.tint)
                            if (a.hasClip) SourcePill(a.clip)
                            if (others(a).isNotEmpty()) JmPill(stringResource(R.string.jm_motion_pill_elsewhere), JmTint.Teal, strong = true)
                            if (!a.isrc.isNullOrBlank()) JmPill(stringResource(R.string.jm_motion_pill_isrc), JmTint.Gray)
                        }
                    }
                    Icon(SfIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
                JmDivider(80.dp)
            }
        }
    }
    open?.let { key ->
        // Follows the store, so a clip picked on the finder shows here at once.
        (albums.firstOrNull { it.key == key } ?: songs.firstOrNull { it.key == key })?.let { JmMotionFinderPage(it, onDone = { open = null }) }
    }
}

/**
 * One album (or song): why it has no motion art, and every release it is on
 * with which of them has a clip and a preview. Search and look only.
 */
@Composable
private fun JmMotionFinderPage(album: JmMotionAlbums.Album, onDone: () -> Unit) {
    val online by JmOnline.enabled.collectAsStateWithLifecycle()
    var lookup by remember { mutableStateOf<JmMotionFinder.Lookup?>(null) }
    var looking by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val unlinkedAll by JmMotionFinder.unlinked.collectAsStateWithLifecycle()
    val unlinked = unlinkedAll[album.key].orEmpty()
    val index by JmMotionArt.index.collectAsStateWithLifecycle()
    val first = album.songs.first().song
    // The clip playing on this page and what the badges say come from the same entry.
    val entry = remember(index, album.key) {
        if (album.album != null) index.albums[album.key]?.takeIf(JmMotionArt::hasFile)?.let { JmMotionArt.Playing(it, true) }
            ?: album.songs.firstNotNullOfOrNull { JmMotionArt.playing(it.song, index) }
        else JmMotionArt.playing(first, index)
    }
    val saved = remember(entry) { entry?.let { JmMotionArt.art(it.clip, first) } }
    val clip = entry?.clip ?: if (album.album != null) index.albums[album.key] else index.songs[JmMotionArt.keyOf(first)]
    val fromAlbum = album.album == null && entry?.ofAlbum == true
    val state = JmMotionAlbums.stateOf(clip)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 2.0: Apple Music, Tidal, or Community support, each with its own clips and previews.
    var source by rememberSaveable { mutableStateOf(0) }
    var tidal by remember { mutableStateOf<JmTidalSearch.Result?>(null) }
    var community by remember { mutableStateOf<CommunityCanvas.Result?>(null) }
    var using by remember { mutableStateOf<String?>(null) }
    // Track mode: a song with an album tag, opened from the Songs list.
    val songAlbum = if (album.album == null) first.albumName?.takeUnless { JmLibraryScan.unknown(it) } else null
    fun use(id: String, art: com.music.bitchord.data.canvas.CanvasArtwork) {
        if (using != null) return
        using = id
        scope.launch {
            val keys = album.songs.map { JmMotionArt.songKey(it.song.title, it.song.artist, it.song.albumName) }
            val ok = JmMotionArt.useClip(album.album, album.artist, first.title, art, keys, songAlbum, album.songs.map { it.path })
            using = null
            expanded = null
            Toast.makeText(context, if (ok) R.string.jm_motion_used else R.string.jm_motion_use_failed, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(album.key, online, source) {
        if (source == 1 && online && JmOnline.allowed() && tidal == null) {
            tidal = withContext(Dispatchers.IO) {
                runCatching {
                    if (album.album != null) JmTidalSearch.albums(album.album, album.artist) else JmTidalSearch.tracks(first.title, album.artist)
                }.getOrElse { JmTidalSearch.Result(emptyList(), false) }
            }
        }
        if (source == 2 && online && JmOnline.allowed() && community == null) {
            community = withContext(Dispatchers.IO) {
                runCatching {
                    CommunityCanvas.findAll(first.title, album.artist, album.album ?: songAlbum)
                }.getOrElse { CommunityCanvas.Result(emptyList(), false) }
            }
        }
    }

    // Looked up when the page opens (and only then), if JM Player may go online.
    LaunchedEffect(album.key, online) {
        if (!online || !JmOnline.allowed() || lookup != null) return@LaunchedEffect
        looking = true
        val l = runCatching { JmMotionFinder.lookupFor(album) }.getOrNull()
        lookup = l
        looking = false
    }

    JmPage(album.title, onDone) {
        item(key = "hero") {
            Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))) {
                            JmArt(album.artUrl, size = 96.dp, corner = 10.dp)
                            // Paused while a release's preview is open, so one clip plays at a time.
                            saved?.let { AndroidCanvasArtworkPlayer(canvas = it, isPlaying = expanded == null, modifier = Modifier.fillMaxSize()) }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(album.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(album.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            val look = if (fromAlbum) StateLook(R.string.jm_motion_state_album, JmTint.Green) else lookOf(state)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                JmPill(stringResource(look.label), look.tint, strong = saved != null)
                                if (saved != null) SourcePill(clip)
                                if (clip?.chosen == true && saved != null) JmPill(stringResource(R.string.jm_motion_pill_chosen), JmTint.Blue)
                            }
                        }
                    }
                }
            }
        }

        // The songs of the library this entry stands for (the count on the list row).
        item(key = "songs") {
            Column(Modifier.jmAppear(1)) {
                JmHeader(pluralStringResource(R.plurals.jm_motion_songs, album.songs.size, album.songs.size))
                JmCard {
                    val sorted = remember(album.songs) {
                        album.songs.sortedWith(compareBy({ it.tag("DISCNUMBER")?.substringBefore('/')?.toIntOrNull() ?: 1 },
                            { it.tag("TRACKNUMBER")?.substringBefore('/')?.toIntOrNull() ?: 999 }, { it.title }))
                    }
                    sorted.forEachIndexed { i, item ->
                        if (i > 0) JmDivider(52.dp)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                item.tag("TRACKNUMBER")?.substringBefore('/')?.trim().orEmpty(),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(24.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(item.artist.takeIf { it.isNotBlank() && it != album.artist }, item.name).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "source") {
            Box(Modifier.jmAppear(2).padding(top = 12.dp)) {
                JmTabStrip(
                    listOf(
                        stringResource(R.string.jm_motion_src_apple),
                        stringResource(R.string.jm_motion_src_tidal),
                        stringResource(R.string.jm_motion_src_community_support),
                    ),
                    source,
                    { source = it; expanded = null },
                )
            }
        }
        if (source == 1) {
            tidalItems(this, album, online, clip.takeIf { saved != null }, tidal, expanded, using, { expanded = if (expanded == it) null else it }, ::use)
            return@JmPage
        }
        if (source == 2) {
            communityItems(this, album, online, clip.takeIf { saved != null }, community, expanded, using, { expanded = if (expanded == it) null else it }, ::use)
            return@JmPage
        }

        item(key = "why") {
            Column(Modifier.jmAppear(2).animateContentSize()) {
                JmHeader(stringResource(R.string.jm_motion_why))
                JmCard {
                    val l = lookup
                    when {
                        !online -> WhyRow(SfIcons.CloudOff, JmTint.Gray, stringResource(R.string.jm_motion_offline))
                        looking || (l == null && JmOnline.allowed()) -> Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.jm_motion_looking_one), style = MaterialTheme.typography.bodyLarge)
                        }
                        l == null -> WhyRow(SfIcons.Wifi, JmTint.Gray, stringResource(R.string.jm_motion_wifi))
                        !l.reached -> WhyRow(SfIcons.Warning, JmTint.Orange, stringResource(R.string.jm_motion_unreachable))
                        else -> WhyLines(album, state, songAlbum, fromAlbum, l.copy(releases = l.releases.filterNot { JmMotionFinder.releaseKey(it) in unlinked }))
                    }
                }
                lookup?.takeIf { it.reached }?.let { l ->
                    JmFooter(
                        stringResource(R.string.jm_motion_searched, l.searched, l.storefronts.joinToString(", ") { it.uppercase() }) +
                            (l.isrc?.let { " · ISRC $it" } ?: ""),
                    )
                }
            }
        }

        // Releases with motion art first, under their own heading, then the rest.
        val releases = lookup?.releases.orEmpty().filterNot { JmMotionFinder.releaseKey(it) in unlinked }.sortedByDescending { it.motion != null }
        val dropped = lookup?.releases.orEmpty().filter { JmMotionFinder.releaseKey(it) in unlinked }
        if (releases.isNotEmpty()) {
            val moving = releases.count { it.motion != null }
            itemsIndexed(releases, key = { _, r -> r.storefront + r.id }) { i, r ->
                Column(Modifier.jmAppear(i + 2).padding(bottom = 10.dp)) {
                    if (i == 0 && moving > 0) JmHeader(pluralStringResource(R.plurals.jm_motion_releases_with, moving, moving))
                    if (i == moving) JmHeader(pluralStringResource(R.plurals.jm_motion_releases_still, releases.size - moving, releases.size - moving))
                    JmCard {
                        Row(
                            Modifier.fillMaxWidth()
                                .then(if (r.motion != null) Modifier.clickable { expanded = if (expanded == r.id) null else r.id } else Modifier)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            JmArt(r.artUrl, size = 56.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(r.year, stringResource(kindLabel(r.kind)), r.tracks.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.jm_motion_songs, it, it) })
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (r.motion != null) JmPill(stringResource(R.string.jm_motion_pill_motion), JmTint.Green, strong = true)
                                    else JmPill(stringResource(R.string.jm_motion_pill_still), JmTint.Gray)
                                    if (saved != null) SavedPill(clip, r.motion)
                                    if (r.tagged) JmPill(stringResource(R.string.jm_motion_pill_yours), JmTint.Blue)
                                    if (r.sameRecording) JmPill(stringResource(R.string.jm_motion_pill_same), JmTint.Teal)
                                }
                            }
                            if (r.motion != null) {
                                val turn by animateFloatAsState(if (expanded == r.id) 90f else 0f, label = "chev")
                                Icon(SfIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp).rotate(turn))
                            }
                        }
                        AnimatedVisibility(
                            visible = expanded == r.id && r.motion != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                    r.motion?.let { AndroidCanvasArtworkPlayer(canvas = it, isPlaying = true, modifier = Modifier.fillMaxSize()) }
                                }
                                if (r.kind == JmMotionFinder.Kind.LIVE || r.kind == JmMotionFinder.Kind.REMIX || r.kind == JmMotionFinder.Kind.COMPILATION) {
                                    Text(stringResource(R.string.jm_motion_other_version), style = MaterialTheme.typography.bodySmall,
                                        color = JmTint.Orange, modifier = Modifier.padding(top = 8.dp))
                                }
                                r.motion?.let { m -> UseButton(using == r.storefront + r.id) { use(r.storefront + r.id, m) } }
                                if (!r.tagged) {
                                    TextButton(
                                        onClick = { expanded = null; JmMotionFinder.unlink(album.key, r) },
                                        modifier = Modifier.padding(top = 4.dp),
                                    ) { Text(stringResource(R.string.jm_motion_unlink), color = JmTint.Red) }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "foot") {
                Box(Modifier.padding(bottom = 24.dp)) { JmFooter(stringResource(R.string.jm_motion_preview_note)) }
            }
        }
        if (dropped.isNotEmpty()) {
            item(key = "unlinked") {
                Column(Modifier.padding(bottom = 24.dp)) {
                    JmHeader(pluralStringResource(R.plurals.jm_motion_unlinked_head, dropped.size, dropped.size))
                    JmCard {
                        dropped.forEachIndexed { i, r ->
                            if (i > 0) JmDivider(16.dp)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                JmArt(r.artUrl, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(r.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                TextButton(onClick = { JmMotionFinder.relink(album.key, r) }) { Text(stringResource(R.string.jm_motion_relink)) }
                            }
                        }
                    }
                    JmFooter(stringResource(R.string.jm_motion_unlinked_foot))
                }
            }
        }
    }
}

/** The plain-words reason, one line per fact (option 1 of the motion art plan). */
@Composable
private fun WhyLines(album: JmMotionAlbums.Album, state: JmMotionAlbums.State, songAlbum: String?, fromAlbum: Boolean, l: JmMotionFinder.Lookup) {
    val found by JmMotionFinder.found.collectAsStateWithLifecycle()
    val tagged = l.tagged
    val others = l.withMotion.filter { it !== tagged }
    val release = album.album ?: songAlbum ?: album.title
    val lines = buildList {
        when {
            fromAlbum -> add(Triple(SfIcons.Animation, JmTint.Green, stringResource(R.string.jm_motion_why_album_clip, release)))
            album.album == null && !album.key.startsWith("track:") -> add(Triple(SfIcons.LocalOffer, JmTint.Gray, stringResource(R.string.jm_motion_why_no_tag)))
            // JM 1.4.6: a clip on the phone that Apple Music doesn't have came from Tidal (or the player's other source).
            state == JmMotionAlbums.State.HAS && tagged?.motion == null -> add(Triple(SfIcons.Animation, JmTint.Green, stringResource(
                if (found[album.key]?.tidal == true) R.string.jm_motion_why_tidal else R.string.jm_motion_why_other_source, release)))
            tagged == null -> add(Triple(SfIcons.Album, JmTint.Orange, stringResource(R.string.jm_motion_why_not_found, release, album.artist)))
            tagged.motion == null -> add(Triple(SfIcons.Album, JmTint.Orange, stringResource(R.string.jm_motion_why_tagged_none, tagged.name)))
            state == JmMotionAlbums.State.HAS -> add(Triple(SfIcons.Animation, JmTint.Green, stringResource(R.string.jm_motion_why_tagged_saved, tagged.name)))
            found[album.key]?.saveFailed == true -> add(Triple(SfIcons.Animation, JmTint.Orange, stringResource(R.string.jm_motion_why_tagged_failed, tagged.name)))
            // Only an album's page saves on its own; a single song's clip is picked below.
            album.album == null -> add(Triple(SfIcons.Animation, JmTint.Blue, stringResource(R.string.jm_motion_why_tagged_pick, tagged.name)))
            else -> add(Triple(SfIcons.Animation, JmTint.Green, stringResource(R.string.jm_motion_why_tagged_has, tagged.name)))
        }
        if (others.isNotEmpty()) {
            add(Triple(SfIcons.Animation, JmTint.Teal, pluralStringResource(R.plurals.jm_motion_why_others, others.size, others.size, album.searchTitle)))
        } else if (tagged?.motion == null) {
            add(Triple(SfIcons.MotionPhotosOff, JmTint.Gray, stringResource(R.string.jm_motion_why_none_anywhere, album.searchTitle)))
        }
        add(
            if (l.isrc != null) Triple(SfIcons.Check, JmTint.Green, stringResource(R.string.jm_motion_why_isrc))
            else Triple(SfIcons.Warning, JmTint.Gray, stringResource(R.string.jm_motion_why_no_isrc)),
        )
    }
    lines.forEachIndexed { i, (icon, tint, text) ->
        if (i > 0) JmDivider(52.dp)
        WhyRow(icon, tint, text)
    }
}

@Composable
private fun WhyRow(icon: ImageVector, tint: Color, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        JmIconTile(icon, tint)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun kindLabel(k: JmMotionFinder.Kind) = when (k) {
    JmMotionFinder.Kind.ALBUM -> R.string.jm_motion_kind_album
    JmMotionFinder.Kind.DELUXE -> R.string.jm_motion_kind_deluxe
    JmMotionFinder.Kind.SINGLE -> R.string.jm_motion_kind_single
    JmMotionFinder.Kind.EP -> R.string.jm_motion_kind_ep
    JmMotionFinder.Kind.LIVE -> R.string.jm_motion_kind_live
    JmMotionFinder.Kind.REMIX -> R.string.jm_motion_kind_remix
    JmMotionFinder.Kind.COMPILATION -> R.string.jm_motion_kind_compilation
}

private const val SONG_WITHOUT = 0
private const val SONG_OWN = 1
private const val SONG_ALBUM = 2

/** Songs mode: one entry per song, its own clip (or the album's) as its state. */
private fun songEntries(albums: List<JmMotionAlbums.Album>, index: JmMotionArt.Index): List<JmMotionAlbums.Album> =
    albums.flatMap { a ->
        a.songs.map { item ->
            val s = item.song
            val tag = s.albumName?.takeUnless { JmLibraryScan.unknown(it) }
            val key = JmMotionArt.songKey(s.title, s.artist, tag)
            // What the song plays, as its page works it out; not another song's clip.
            val clip = JmMotionArt.playing(s, index)?.clip ?: index.songs[key] ?: index.albums[a.key]
            JmMotionAlbums.Album(
                key = "track:$key", album = null, artist = s.artist, title = s.title, searchTitle = s.title,
                isrc = item.tag("ISRC")?.trim()?.takeIf { it.isNotBlank() }, songs = listOf(item),
                artUrl = s.thumbnailUrl ?: a.artUrl, state = JmMotionAlbums.stateOf(clip), clip = clip,
            )
        }
    }.distinctBy { it.key }.sortedBy { it.title.lowercase() }

/** Where a saved clip came from: Apple Music, Tidal or the community source. */
@Composable
private fun SourcePill(clip: JmMotionArt.Clip?) {
    val (label, tint) = when (JmMotionArt.sourceOf(clip)) {
        JmMotionArt.Source.APPLE -> R.string.jm_motion_src_apple to JmTint.Red
        JmMotionArt.Source.TIDAL -> R.string.jm_motion_src_tidal to JmTint.Teal
        JmMotionArt.Source.COMMUNITY -> R.string.jm_motion_src_community to JmTint.Gray
        JmMotionArt.Source.UNKNOWN -> return
    }
    JmPill(stringResource(label), tint)
}

/** Marks the release whose clip is the one saved on the phone. */
@Composable
private fun SavedPill(clip: JmMotionArt.Clip?, motion: com.music.bitchord.data.canvas.CanvasArtwork?) {
    val url = clip?.url ?: return
    if (motion != null && (motion.url == url || motion.fallbackUrl == url)) JmPill(stringResource(R.string.jm_motion_pill_saved), JmTint.Blue, strong = true)
}

/** Makes this clip the one saved: replaces the old one for the whole album (or the song). */
@Composable
private fun UseButton(busy: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(if (busy) R.string.jm_motion_using else R.string.jm_motion_use))
    }
}

/** The Tidal tab: matching releases (or tracks), each with its video cover's preview. */
private fun tidalItems(
    scope: androidx.compose.foundation.lazy.LazyListScope,
    album: JmMotionAlbums.Album,
    online: Boolean,
    saved: JmMotionArt.Clip?,
    result: JmTidalSearch.Result?,
    expanded: String?,
    using: String?,
    onToggle: (String) -> Unit,
    onUse: (String, com.music.bitchord.data.canvas.CanvasArtwork) -> Unit,
) = with(scope) {
    item(key = "tidal-state") {
        Column(Modifier.padding(top = 12.dp)) {
            when {
                !online -> JmCard { WhyRow(SfIcons.CloudOff, JmTint.Gray, stringResource(R.string.jm_motion_offline)) }
                result == null -> JmCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.jm_motion_tidal_looking), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                !result.reached -> JmCard {
                    val code = result.code?.takeIf { it > 0 }?.let { " ($it)" }.orEmpty()
                    when (result.fail) {
                        JmTidalApi.Fail.NO_KEYS -> WhyRow(SfIcons.Key, JmTint.Gray, stringResource(R.string.jm_tidal_keys_needed))
                        JmTidalApi.Fail.BAD_KEYS -> WhyRow(SfIcons.Key, JmTint.Orange, stringResource(R.string.jm_tidal_keys_refused) + code)
                        JmTidalApi.Fail.OFFLINE -> WhyRow(SfIcons.CloudOff, JmTint.Gray, stringResource(R.string.jm_motion_offline))
                        else -> WhyRow(SfIcons.Warning, JmTint.Orange, stringResource(R.string.jm_motion_tidal_unreachable) + code)
                    }
                }
                result.hits.isEmpty() -> JmCard { WhyRow(SfIcons.MotionPhotosOff, JmTint.Gray, stringResource(R.string.jm_motion_tidal_none)) }
                else -> {
                    val moving = result.hits.count { it.motion != null }
                    JmHeader(
                        if (moving > 0) pluralStringResource(R.plurals.jm_motion_releases_with, moving, moving)
                        else stringResource(R.string.jm_motion_tidal_still_only),
                    )
                }
            }
        }
    }
    val hits = result?.hits.orEmpty().sortedByDescending { it.motion != null }
    itemsIndexed(hits, key = { _, h -> "tidal-" + h.id }) { i, h ->
        val id = "tidal-" + h.id
        Column(Modifier.jmAppear(i + 3).padding(bottom = 10.dp)) {
            JmCard {
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (h.motion != null) Modifier.clickable { onToggle(id) } else Modifier)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JmArt(h.artUrl, size = 56.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                h.artists.joinToString(", ").takeIf { it.isNotBlank() },
                                h.album?.let { stringResource(R.string.jm_motion_tidal_on_album, it) },
                                h.year,
                                h.tracks.takeIf { it > 0 && h.album == null }?.let { pluralStringResource(R.plurals.jm_motion_songs, it, it) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (h.motion != null) JmPill(stringResource(R.string.jm_motion_pill_motion), JmTint.Green, strong = true)
                            else JmPill(stringResource(R.string.jm_motion_pill_still), JmTint.Gray)
                            SavedPill(saved, h.motion)
                        }
                    }
                    if (h.motion != null) {
                        val turn by animateFloatAsState(if (expanded == id) 90f else 0f, label = "chev")
                        Icon(SfIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp).rotate(turn))
                    }
                }
                AnimatedVisibility(
                    visible = expanded == id && h.motion != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            h.motion?.let { AndroidCanvasArtworkPlayer(canvas = it, isPlaying = true, modifier = Modifier.fillMaxSize()) }
                        }
                        h.motion?.let { m -> UseButton(using == id) { onUse(id, m) } }
                    }
                }
            }
        }
    }
    item(key = "tidal-foot") {
        Box(Modifier.padding(bottom = 24.dp)) {
            JmFooter(stringResource(if (album.album != null) R.string.jm_motion_use_note_album else R.string.jm_motion_use_note_song))
        }
    }
}

/** The Community support tab: matching clips from the ViviMusic community list with live preview. */
private fun communityItems(
    scope: androidx.compose.foundation.lazy.LazyListScope,
    album: JmMotionAlbums.Album,
    online: Boolean,
    saved: JmMotionArt.Clip?,
    result: CommunityCanvas.Result?,
    expanded: String?,
    using: String?,
    onToggle: (String) -> Unit,
    onUse: (String, com.music.bitchord.data.canvas.CanvasArtwork) -> Unit,
) = with(scope) {
    item(key = "community-state") {
        Column(Modifier.padding(top = 12.dp)) {
            when {
                !online -> JmCard { WhyRow(SfIcons.CloudOff, JmTint.Gray, stringResource(R.string.jm_motion_offline)) }
                result == null -> JmCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.jm_motion_community_looking), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                !result.reached -> JmCard { WhyRow(SfIcons.Warning, JmTint.Orange, stringResource(R.string.jm_motion_community_unreachable)) }
                result.hits.isEmpty() -> JmCard { WhyRow(SfIcons.MotionPhotosOff, JmTint.Gray, stringResource(R.string.jm_motion_community_none)) }
                else -> JmHeader(pluralStringResource(R.plurals.jm_motion_releases_with, result.hits.size, result.hits.size))
            }
        }
    }
    val hits = result?.hits.orEmpty()
    itemsIndexed(hits, key = { _, h -> "community-" + h.id }) { i, h ->
        val id = "community-" + h.id
        Column(Modifier.jmAppear(i + 3).padding(bottom = 10.dp)) {
            JmCard {
                Row(
                    Modifier.fillMaxWidth().clickable { onToggle(id) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JmArt(album.artUrl, size = 56.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.song, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                h.artist.takeIf { it.isNotBlank() },
                                h.album?.let { stringResource(R.string.jm_motion_tidal_on_album, it) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            JmPill(stringResource(R.string.jm_motion_pill_motion), JmTint.Green, strong = true)
                            JmPill(stringResource(R.string.jm_motion_src_community), JmTint.Gray)
                            SavedPill(saved, h.motion)
                        }
                    }
                    val turn by animateFloatAsState(if (expanded == id) 90f else 0f, label = "chev")
                    Icon(SfIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp).rotate(turn))
                }
                AnimatedVisibility(
                    visible = expanded == id,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            AndroidCanvasArtworkPlayer(canvas = h.motion, isPlaying = true, modifier = Modifier.fillMaxSize())
                        }
                        UseButton(using == id) { onUse(id, h.motion) }
                    }
                }
            }
        }
    }
    item(key = "community-foot") {
        Box(Modifier.padding(bottom = 24.dp)) {
            JmFooter(
                stringResource(R.string.jm_motion_community_note) + " " +
                    stringResource(if (album.album != null) R.string.jm_motion_use_note_album else R.string.jm_motion_use_note_song),
            )
        }
    }
}
