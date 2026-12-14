package com.music.bitchord.jmplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.GROUP_INSET
import kotlinx.coroutines.launch

/** The tag editor's label for a field the fetcher fills. */
private fun fieldName(key: String): Int = when (key) {
    "DATE" -> R.string.jm_tag_year
    "TRACKNUMBER" -> R.string.jm_tag_track
    "DISCNUMBER" -> R.string.jm_tag_disc
    "COMPOSER" -> R.string.jm_tag_composer
    "LABEL" -> R.string.jm_tag_label
    else -> R.string.jm_tag_isrc
}

private const val TAB_DIFFER = 0
private const val TAB_ELSEWHERE = 1
private const val TAB_MATCH = 2

/**
 * Library health > Tag fetcher: each album's genres next to Apple Music's,
 * and the other tags Apple Music has for its songs (year, track and disc
 * number, composer, label, ISRC) filled into the fields the files have empty.
 * Differ lists albums whose genres aren't Apple Music's; Not on Apple Music
 * lists albums Apple Music doesn't have, with Deezer's and MusicBrainz's
 * suggestions; Match lists the rest. Tap genres to choose what the album gets
 * (several can be picked and are saved as separate tags); Save writes only
 * the albums whose choice differs from what the files hold.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JmGenreCheckPage(items: List<JmLibraryScan.Item>, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { JmGenreCheck.load(context) }
    val results by JmGenreCheck.results.collectAsStateWithLifecycle()
    val run by JmGenreCheck.progress.collectAsStateWithLifecycle()
    val online by JmOnline.enabled.collectAsStateWithLifecycle()
    val albums = remember(items) { JmGenreCheck.albums(items) }
    var tab by remember { mutableStateOf(TAB_DIFFER) }
    // The genres chosen per album (key); absent: the default for its tab.
    var chosen by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var saving by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Albums whose empty fields are left alone (Fill switched off); by default every found value fills its empty field.
    var noFill by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun tabOf(a: JmGenreCheck.Album): Int? {
        val r = results[a.key]?.takeIf { it.version >= JmGenreCheck.VERSION } ?: return null
        return when {
            r.apple.isEmpty() -> TAB_ELSEWHERE
            JmGenreCheck.same(a.yours, r.apple) -> TAB_MATCH
            else -> TAB_DIFFER
        }
    }
    // Until a genre is tapped (or Use Apple Music's), an album keeps what its files hold: nothing is saved for it.
    fun choice(a: JmGenreCheck.Album) = chosen[a.key] ?: a.yours
    val byTab = albums.groupBy { tabOf(it) }
    val unchecked = byTab[null].orEmpty()
    fun fillsOf(a: JmGenreCheck.Album) = if (a.key in noFill) emptyMap() else JmGenreCheck.fills(a, results[a.key])
    fun genreChange(a: JmGenreCheck.Album) = a.key in chosen && choice(a).isNotEmpty() && !JmGenreCheck.same(choice(a), a.yours)
    val toSave = albums.filter { a -> tabOf(a) != null && (genreChange(a) || fillsOf(a).isNotEmpty()) }
    val shown = byTab[tab].orEmpty()

    JmPage(
        title = stringResource(R.string.jm_gc_title),
        onClose = onDone,
        bottomBar = {
            if (toSave.isNotEmpty()) Column {
                saving?.let { (d, t) -> LinearProgressIndicator(progress = { d / t.toFloat() }, modifier = Modifier.fillMaxWidth()) }
                Button(
                    enabled = saving == null,
                    onClick = {
                        if (!JmTools.canWrite()) return@Button
                        // Per song: the album's chosen genres (when changed) and the empty fields Apple Music filled.
                        val edits = toSave.flatMap { a ->
                            val g = if (genreChange(a)) choice(a) else null
                            val fills = fillsOf(a)
                            a.songs.mapNotNull { song ->
                                val set = LinkedHashMap<String, String?>()
                                if (g != null && !JmGenreCheck.same(song.info?.all("GENRE").orEmpty(), g)) set["GENRE"] = JmFlacTags.multi(g)
                                fills[song.path]?.let { set.putAll(it) }
                                if (set.isEmpty()) null else song.path to set
                            }
                        }
                        scope.launch {
                            val tally = IntArray(JmTagWriter.Outcome.entries.size)
                            edits.forEachIndexed { i, (path, set) ->
                                saving = i to edits.size
                                tally[JmTagWriter.write(context.applicationContext, path, JmFlacTags.Edit(set = set)).ordinal]++
                            }
                            saving = null
                            JmLibraryScan.reread(edits.map { it.first }.toSet())
                            chosen = chosen - toSave.map { it.key }.toSet()
                            report(context, tally)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(50.dp),
                ) {
                    Text(
                        saving?.let { stringResource(R.string.jm_genre_saving, it.first + 1, it.second) }
                            ?: pluralStringResource(R.plurals.jm_gc_save, toSave.size, toSave.size),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        item(key = "hero") {
            Column(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    val p = run
                    JmRowShell(
                        SfIcons.Label, JmTint.Purple,
                        stringResource(R.string.jm_gc_checked, albums.size - unchecked.size, albums.size),
                        when {
                            p != null -> stringResource(R.string.jm_gc_running, p.done + 1, p.total, p.current.orEmpty())
                            !online -> stringResource(R.string.jm_offline_needs_online)
                            else -> stringResource(R.string.jm_gc_hint)
                        },
                    )
                    if (p != null) {
                        LinearProgressIndicator(
                            progress = { if (p.total == 0) 0f else p.done / p.total.toFloat() }, color = JmTint.Purple,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(CircleShape),
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                        when {
                            p != null -> TextButton(onClick = { JmGenreCheck.stop() }) { Text(stringResource(R.string.jm_quality_stop)) }
                            unchecked.isNotEmpty() -> TextButton(enabled = online, onClick = { JmGenreCheck.run(context, unchecked) }) {
                                Text(pluralStringResource(R.plurals.jm_gc_check_n, unchecked.size, unchecked.size))
                            }
                            else -> TextButton(enabled = online, onClick = { JmGenreCheck.run(context, albums, again = true) }) {
                                Text(stringResource(R.string.jm_gc_again))
                            }
                        }
                    }
                }
                JmFooter(stringResource(R.string.jm_gc_foot))
            }
        }
        item(key = "tabs") {
            JmTabStrip(
                listOf(
                    stringResource(R.string.jm_gc_tab_differ) + " " + byTab[TAB_DIFFER].orEmpty().size,
                    stringResource(R.string.jm_gc_tab_elsewhere) + " " + byTab[TAB_ELSEWHERE].orEmpty().size,
                    stringResource(R.string.jm_gc_tab_match) + " " + byTab[TAB_MATCH].orEmpty().size,
                ),
                tab, { tab = it },
            )
        }
        val differ = byTab[TAB_DIFFER].orEmpty()
        if (tab == TAB_DIFFER && differ.isNotEmpty()) item(key = "all-apple") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                val allApple = differ.all { a -> results[a.key]?.apple?.let { JmGenreCheck.same(choice(a), it) } == true }
                TextButton(onClick = {
                    chosen = if (allApple) chosen - differ.map { it.key }.toSet()
                    else chosen + differ.associate { a -> a.key to results.getValue(a.key).apple }
                }) {
                    Text(if (allApple) stringResource(R.string.jm_gc_keep_all) else pluralStringResource(R.plurals.jm_gc_apple_all, differ.size, differ.size))
                }
            }
        }
        itemsIndexed(shown, key = { _, a -> a.key }) { index, a ->
            val r = results[a.key]
            val pick = choice(a)
            fun toggle(g: String) {
                val now = choice(a)
                chosen = chosen + (a.key to if (now.any { it.equals(g, true) }) now.filterNot { it.equals(g, true) } else now + g)
            }
            Column(Modifier.jmAppear(index + 2)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = GROUP_INSET, vertical = 10.dp)) {
                    JmArt(a.songs.firstNotNullOfOrNull { it.song.thumbnailUrl })
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(a.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            a.artist + " · " + pluralStringResource(R.plurals.jm_motion_songs, a.songs.size, a.songs.size),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.jm_gc_will_save, pick.joinToString("; ").ifEmpty { stringResource(R.string.jm_gc_nothing) }),
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                            color = if (JmGenreCheck.same(pick, a.yours)) MaterialTheme.colorScheme.onSurfaceVariant else JmTint.Purple,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        @Composable
                        fun Source(label: String, genres: List<String>) {
                            if (genres.isEmpty()) return
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp))
                            FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                genres.forEach { g ->
                                    val on = pick.any { it.equals(g, true) }
                                    Row(Modifier.clip(RoundedCornerShape(5.dp)).clickable { toggle(g) }) {
                                        JmPill(if (on) "✓ $g" else g, if (on) JmTint.Purple else MaterialTheme.colorScheme.onSurfaceVariant, strong = on)
                                    }
                                }
                            }
                        }
                        Source(stringResource(R.string.jm_gc_apple), r?.apple.orEmpty())
                        // The other tags: how many of the album's songs get each empty field filled, with a switch.
                        val fills = JmGenreCheck.fills(a, r)
                        if (fills.isNotEmpty()) {
                            val counts = JmGenreCheck.FILL_KEYS.mapNotNull { k ->
                                fills.values.count { k in it }.takeIf { it > 0 }?.let { n -> stringResource(fieldName(k)) + " " + n }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.jm_tf_fills), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(counts.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                        color = if (a.key in noFill) MaterialTheme.colorScheme.onSurfaceVariant else JmTint.Purple)
                                }
                                androidx.compose.material3.Switch(checked = a.key !in noFill, onCheckedChange = { on -> noFill = if (on) noFill - a.key else noFill + a.key })
                            }
                        }
                        Source(stringResource(R.string.jm_gc_yours), a.yours)
                        r?.others.orEmpty().forEach { s -> Source(s.source, s.genres) }
                        if (r != null && r.apple.isEmpty() && r.others.isEmpty()) {
                            Text(stringResource(R.string.jm_gc_none_found), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!JmGenreCheck.same(pick, a.yours)) TextButton(onClick = { chosen = chosen + (a.key to a.yours) }) {
                                Text(stringResource(R.string.jm_gc_keep_mine))
                            }
                            if (r != null && r.apple.isNotEmpty() && !JmGenreCheck.same(pick, r.apple)) TextButton(onClick = { chosen = chosen + (a.key to r.apple) }) {
                                Text(stringResource(R.string.jm_gc_use_apple))
                            }
                        }
                    }
                }
                JmDivider(GROUP_INSET + 60.dp)
            }
        }
        if (shown.isEmpty()) item(key = "empty") {
            Text(
                stringResource(if (unchecked.size == albums.size) R.string.jm_gc_empty_unchecked else R.string.jm_gc_empty),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = GROUP_INSET, vertical = 24.dp),
            )
        }
        item(key = "end") { Spacer(Modifier.width(1.dp).height(24.dp)) }
    }
}
