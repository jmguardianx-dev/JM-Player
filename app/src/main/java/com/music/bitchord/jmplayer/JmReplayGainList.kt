package com.music.bitchord.jmplayer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.launch

private const val RG_ALL = 0
private const val RG_MEASURED = 1
private const val RG_TAGGED = 2
private const val RG_UNTAGGED = 3

/**
 * Library health > ReplayGain > Songs: every FLAC with where it stands
 * (tagged, measured and waiting for review, untagged, couldn't be measured
 * and why), the song being measured now, and tabs All, Measured, Tagged and
 * Untagged. Tick songs and Measure to run just those (songs that already
 * have ReplayGain are measured again and offered in the review too).
 */
@Composable
internal fun JmReplayGainList(items: List<JmLibraryScan.Item>, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val run by JmLoudness.progress.collectAsStateWithLifecycle()
    val now by JmLoudness.measuring.collectAsStateWithLifecycle()
    val failures by JmLoudness.failures.collectAsStateWithLifecycle()
    val review by JmLoudness.review.collectAsStateWithLifecycle()
    val rows by produceState<List<JmLoudness.Row>?>(null, items, run?.done, run == null, failures, review == null) {
        value = JmLoudness.rows(context, items)
            .sortedWith(compareBy({ it.item.artist.lowercase() }, { it.item.album.lowercase() }, { it.item.path }))
    }
    var tab by remember { mutableStateOf(RG_ALL) }
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(emptySet<String>()) }

    val all = rows.orEmpty()
    val shown = remember(all, tab, query) {
        all.filter {
            when (tab) {
                RG_MEASURED -> it.state == JmLoudness.State.MEASURED
                RG_TAGGED -> it.state == JmLoudness.State.TAGGED
                RG_UNTAGGED -> it.state == JmLoudness.State.UNTAGGED || it.state == JmLoudness.State.FAILED
                else -> true
            }
        }.filter {
            query.isBlank() || it.item.title.contains(query, true) || it.item.artist.contains(query, true) || it.item.album.contains(query, true)
        }
    }
    val measured = all.count { it.state == JmLoudness.State.MEASURED }

    JmPage(
        stringResource(R.string.jm_rg_list_title), onDone,
        actions = {
            val allShown = shown.isNotEmpty() && shown.all { it.item.path in chosen }
            TextButton(enabled = shown.isNotEmpty(), onClick = {
                chosen = if (allShown) chosen - shown.map { it.item.path }.toSet() else chosen + shown.map { it.item.path }
            }) { Text(stringResource(if (allShown) R.string.jm_rg_list_none else R.string.jm_rg_list_all)) }
        },
        bottomBar = {
            val busy = run != null
            if (chosen.isNotEmpty() || measured > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (measured > 0 && chosen.isEmpty()) {
                        Button(enabled = !busy, onClick = { if (JmTools.canWrite()) scope.launch { JmLoudness.saveMeasured(context, items) } }, modifier = Modifier.weight(1f)) {
                            Text(pluralStringResource(R.plurals.jm_rg_save_measured, measured, measured))
                        }
                    }
                    if (chosen.isNotEmpty()) {
                        TextButton(onClick = { chosen = emptySet() }) { Text(stringResource(R.string.jm_rg_list_clear)) }
                        Button(
                            enabled = !busy,
                            onClick = {
                                if (JmTools.canWrite()) {
                                    JmLoudness.run(context.applicationContext, items, only = chosen)
                                    chosen = emptySet()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(pluralStringResource(R.plurals.jm_rg_list_measure, chosen.size, chosen.size)) }
                    }
                }
            }
        },
    ) {
        item(key = "seg") {
            Column(Modifier.padding(top = 4.dp)) {
                JmSegmented(
                    listOf(
                        stringResource(R.string.jm_rg_tab_all),
                        stringResource(R.string.jm_rg_tab_measured),
                        stringResource(R.string.jm_rg_tab_tagged),
                        stringResource(R.string.jm_rg_tab_untagged),
                    ),
                    tab, { tab = it },
                )
                run?.let { r ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(if (r.saving) R.string.jm_rg_saving else R.string.jm_rg_measuring, r.done, r.total), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    listOfNotNull(
                                        stringResource(R.string.jm_rg_ready, r.ready).substringBefore(" ("),
                                        r.failed.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.jm_rg_failed_row, it, it) },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!r.saving) TextButton(onClick = { JmLoudness.stop() }) {
                                Text(stringResource(R.string.jm_rg_stop_review))
                            }
                        }
                        val p by animateFloatAsState(if (r.total == 0) 0f else r.done / r.total.toFloat(), label = "rgList")
                        LinearProgressIndicator(progress = { p }, color = JmTint.Green, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(CircleShape))
                    }
                }
                Text(
                    pluralStringResource(R.plurals.jm_rg_list_count, shown.size, shown.size) +
                        (if (chosen.isNotEmpty()) " · " + stringResource(R.string.jm_rg_list_chosen, chosen.size) else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                JmSearchField(query, { query = it }, stringResource(R.string.jm_rg_list_search))
            }
        }
        if (rows == null) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        } else if (shown.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.padding(top = 8.dp)) {
                    JmCard { JmRowShell(SfIcons.Check, JmTint.Green, stringResource(R.string.jm_rg_list_empty), null) }
                }
            }
        }
        itemsIndexed(shown, key = { _, it -> it.item.path }) { i, row ->
            val path = row.item.path
            val picked = path in chosen
            val toggle = { chosen = if (picked) chosen - path else chosen + path }
            Column(Modifier.animateItem().jmAppear(i)) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = toggle).padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = picked, onCheckedChange = { toggle() })
                    JmArt(row.item.song.thumbnailUrl, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(row.item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(row.item.artist, row.item.album).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (path in now) {
                                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = JmTint.Teal)
                                JmPill(stringResource(R.string.jm_rg_state_now), JmTint.Teal)
                            } else {
                                val (label, tint) = when (row.state) {
                                    JmLoudness.State.TAGGED -> R.string.jm_rg_state_tagged to JmTint.Green
                                    JmLoudness.State.MEASURED -> R.string.jm_rg_state_measured to JmTint.Blue
                                    JmLoudness.State.FAILED -> R.string.jm_rg_state_failed to JmTint.Red
                                    JmLoudness.State.UNTAGGED -> R.string.jm_rg_state_untagged to JmTint.Gray
                                }
                                JmPill(stringResource(label), tint)
                            }
                            row.gain?.let { JmPill(stringResource(R.string.jm_rg_pill_track, it), JmTint.Gray) }
                        }
                        row.why?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = JmTint.Red, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                JmDivider(108.dp)
            }
        }
    }
}
