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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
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
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.player.AndroidCanvasArtworkPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class StateLook(val label: Int, val tint: Color)

private fun lookOf(state: JmMotionAlbums.State) = when (state) {
    JmMotionAlbums.State.HAS -> StateLook(R.string.jm_motion_state_has, JmTint.Green)
    JmMotionAlbums.State.OTHER_RELEASE -> StateLook(R.string.jm_motion_state_other, JmTint.Teal)
    JmMotionAlbums.State.PICKED -> StateLook(R.string.jm_motion_state_picked, JmTint.Blue)
    JmMotionAlbums.State.NONE -> StateLook(R.string.jm_motion_state_none, JmTint.Orange)
    JmMotionAlbums.State.NONE_ANYWHERE -> StateLook(R.string.jm_motion_state_nowhere, JmTint.Gray)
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
 * Library health > Motion art: how many albums have a clip, which don't,
 * and "Look in other releases". Each opens its own page. Nothing runs unless
 * one of them is tapped.
 */
@Composable
internal fun JmMotionSection(items: List<JmLibraryScan.Item>) {
    val context = LocalContext.current
    val albums = rememberMotionAlbums(items)
    val progress by JmMotionFinder.progress.collectAsStateWithLifecycle()
    val last by JmMotionFinder.last.collectAsStateWithLifecycle()
    val online by JmOnline.enabled.collectAsStateWithLifecycle()
    var list by remember { mutableStateOf<Int?>(null) }

    val all = albums.orEmpty()
    val with = all.count { it.hasClip }
    val missing = all.filter { !it.hasClip }
    // "Look in other releases" goes through those not looked through yet (and not left alone on purpose).
    val toLook = missing.filter { it.state != JmMotionAlbums.State.NONE_ANYWHERE }

    Column(Modifier.animateContentSize()) {
        JmHeader(stringResource(R.string.jm_motion_section))
        JmCard {
            JmRowShell(SfIcons.Animation, if (with > 0) JmTint.Green else JmTint.Gray, stringResource(R.string.jm_motion_with), null,
                value = with, onClick = if (with > 0) ({ list = 1 }) else null)
            JmDivider(58.dp)
            JmRowShell(SfIcons.Album, if (missing.isNotEmpty()) JmTint.Orange else JmTint.Gray, stringResource(R.string.jm_motion_without), null,
                value = missing.size, onClick = if (missing.isNotEmpty()) ({ list = 0 }) else null)
            JmDivider(58.dp)
            val run = progress
            if (run != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.jm_motion_looking, run.done, run.total), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOfNotNull(run.current, pluralStringResource(R.plurals.jm_motion_found_n, run.found, run.found)).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { JmMotionFinder.stop() }) { Text(stringResource(R.string.jm_quality_stop)) }
                    }
                    val p by animateFloatAsState(if (run.total == 0) 0f else run.done / run.total.toFloat(), label = "motion")
                    LinearProgressIndicator(progress = { p }, color = JmTint.Teal, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape))
                }
            } else {
                JmRowShell(
                    SfIcons.Cached, if (online && toLook.isNotEmpty()) JmTint.Teal else JmTint.Gray,
                    stringResource(R.string.jm_motion_look_all),
                    when {
                        !online -> stringResource(R.string.jm_motion_offline_short)
                        toLook.isEmpty() -> stringResource(R.string.jm_motion_look_none)
                        else -> listOfNotNull(
                            pluralStringResource(R.plurals.jm_motion_look_sub, toLook.size, toLook.size),
                            last?.let { pluralStringResource(R.plurals.jm_motion_last, it.found, it.found) },
                        ).joinToString(" ")
                    },
                    accent = true,
                    onClick = if (online && toLook.isNotEmpty()) ({ JmMotionFinder.lookAll(context, toLook) }) else null,
                )
            }
        }
        JmFooter(stringResource(R.string.jm_motion_footer))
    }

    list?.let { tab ->
        JmMotionList(all, tab, onDone = { list = null })
    }
}

/** Albums with or without motion art, with search; a tap opens the finder. */
@Composable
private fun JmMotionList(albums: List<JmMotionAlbums.Album>, startTab: Int, onDone: () -> Unit) {
    var tab by remember { mutableStateOf(startTab) }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val shown = remember(albums, tab, query) {
        albums.filter { if (tab == 0) !it.hasClip else it.hasClip }
            .filter { query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true) }
    }
    JmPage(stringResource(R.string.jm_motion_section), onDone) {
        item(key = "seg") {
            Column(Modifier.padding(top = 4.dp)) {
                JmSegmented(
                    listOf(stringResource(R.string.jm_motion_tab_without), stringResource(R.string.jm_motion_tab_with)),
                    tab, { tab = it },
                )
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
                        val look = lookOf(a.state)
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            JmPill(stringResource(look.label), look.tint)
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
        albums.firstOrNull { it.key == key }?.let { JmMotionFinderPage(it, onDone = { open = null }) }
    }
}

/**
 * One album (or song): why it has no motion art, every release it is on with
 * which of them has a clip, a preview, and Use this.
 */
@Composable
private fun JmMotionFinderPage(album: JmMotionAlbums.Album, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val online by JmOnline.enabled.collectAsStateWithLifecycle()
    var lookup by remember { mutableStateOf<JmMotionFinder.Lookup?>(null) }
    var looking by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    val index by JmMotionArt.index.collectAsStateWithLifecycle()
    val first = album.songs.first().song
    val saved = remember(index, album.key) {
        album.album?.let { JmMotionArt.localAlbum(it, album.artist) } ?: JmMotionArt.local(first)
    }
    val clip = remember(index, album.key) {
        if (album.album != null) index.albums[album.key] else index.songs[JmMotionArt.songKey(first.title, first.artist, null)]
    }
    val state = JmMotionAlbums.stateOf(clip)

    // Looked up when the page opens (and only then), if JM Player may go online.
    LaunchedEffect(album.key, online) {
        if (!online || !JmOnline.allowed() || lookup != null) return@LaunchedEffect
        looking = true
        val l = runCatching { JmMotionFinder.lookupFor(album) }.getOrNull()
        lookup = l
        looking = false
        if (l != null && l.withMotion.isEmpty()) JmMotionArt.markLooked(context, album.album, album.artist, album.searchTitle, l.reached)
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
                            val look = lookOf(state)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                JmPill(stringResource(look.label), look.tint, strong = saved != null)
                            }
                            clip?.release?.takeIf { saved != null }?.let {
                                Text(stringResource(R.string.jm_motion_from, it), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp), maxLines = 2)
                            }
                        }
                    }
                    if (clip?.pinned == true && saved != null) {
                        JmDivider(16.dp)
                        Text(
                            stringResource(R.string.jm_motion_unpin),
                            color = JmTint.Red,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable {
                                scope.launch { JmMotionArt.unpin(context, album.album, album.artist, first.title) }
                            }.padding(horizontal = 16.dp, vertical = 13.dp),
                        )
                    }
                }
            }
        }

        item(key = "why") {
            Column(Modifier.jmAppear(1).animateContentSize()) {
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
                        else -> WhyLines(album, l)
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

        val releases = lookup?.releases.orEmpty()
        if (releases.isNotEmpty()) {
            item(key = "rel-head") {
                JmHeader(pluralStringResource(R.plurals.jm_motion_releases, releases.size, releases.size))
            }
            itemsIndexed(releases, key = { _, r -> r.storefront + r.id }) { i, r ->
                Column(Modifier.jmAppear(i + 2).padding(bottom = 10.dp)) {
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
                                Button(
                                    enabled = saving == null,
                                    onClick = {
                                        saving = r.id
                                        failed = null
                                        scope.launch {
                                            val ok = JmMotionArt.use(context, album.album, album.artist, first.title, r, picked = true)
                                            saving = null
                                            if (ok) expanded = null else failed = r.id
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 46.dp),
                                ) {
                                    if (saving == r.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                    else Text(
                                        stringResource(if (album.album != null) R.string.jm_motion_use_album else R.string.jm_motion_use_song),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                if (failed == r.id) {
                                    Text(stringResource(R.string.jm_motion_use_failed), style = MaterialTheme.typography.bodySmall,
                                        color = JmTint.Red, modifier = Modifier.padding(top = 6.dp))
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
    }
}

/** The plain-words reason, one line per fact (option 1 of the motion art plan). */
@Composable
private fun WhyLines(album: JmMotionAlbums.Album, l: JmMotionFinder.Lookup) {
    val tagged = l.tagged
    val others = l.withMotion.filter { it !== tagged }
    val lines = buildList {
        when {
            album.album == null -> add(Triple(SfIcons.LocalOffer, JmTint.Gray, stringResource(R.string.jm_motion_why_no_tag)))
            tagged == null -> add(Triple(SfIcons.Album, JmTint.Orange, stringResource(R.string.jm_motion_why_not_found, album.album, album.artist)))
            tagged.motion == null -> add(Triple(SfIcons.Album, JmTint.Orange, stringResource(R.string.jm_motion_why_tagged_none, tagged.name)))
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
        if (i > 0) JmDivider(58.dp)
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
