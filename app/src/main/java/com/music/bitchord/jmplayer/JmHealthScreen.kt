package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.Chevron
import com.music.bitchord.ui.screens.GROUP_INSET
import kotlinx.coroutines.launch

/** How each issue is shown: its name, glyph and colour. */
internal class JmIssueLook(val label: Int, val icon: ImageVector, val tint: Color)

internal val jmIssueLooks: Map<JmHealth.Issue, JmIssueLook> = mapOf(
    JmHealth.Issue.LOSSY_SOURCE to JmIssueLook(R.string.jm_health_lossy, SfIcons.Waves, JmTint.Red),
    JmHealth.Issue.MAYBE_LOSSY to JmIssueLook(R.string.jm_health_maybe_lossy, SfIcons.Waves, JmTint.Orange),
    JmHealth.Issue.UPSAMPLED to JmIssueLook(R.string.jm_health_upsampled, SfIcons.GraphicEq, JmTint.Purple),
    JmHealth.Issue.PADDED_BITS to JmIssueLook(R.string.jm_health_padded, SfIcons.BarChart, JmTint.Indigo),
    JmHealth.Issue.WRONG_BITRATE to JmIssueLook(R.string.jm_health_wrong_bitrate, SfIcons.ShowChart, JmTint.Orange),
    JmHealth.Issue.DAMAGED to JmIssueLook(R.string.jm_health_damaged, SfIcons.Warning, JmTint.Red),
    JmHealth.Issue.NO_LYRICS to JmIssueLook(R.string.jm_health_no_lyrics, SfIcons.MusicOff, JmTint.Pink),
    JmHealth.Issue.UNTIMED_LYRICS to JmIssueLook(R.string.jm_health_untimed, SfIcons.Notes, JmTint.Orange),
    JmHealth.Issue.LYRICS_NOT_NEEDED to JmIssueLook(R.string.jm_health_lyrics_not_needed, SfIcons.MusicOff, JmTint.Gray),
    JmHealth.Issue.NO_COVER to JmIssueLook(R.string.jm_health_no_cover, SfIcons.Album, JmTint.Blue),
    JmHealth.Issue.SMALL_COVER to JmIssueLook(R.string.jm_health_small_cover, SfIcons.Album, JmTint.Teal),
    JmHealth.Issue.NO_ARTIST to JmIssueLook(R.string.jm_health_no_artist, SfIcons.Artist, JmTint.Indigo),
    JmHealth.Issue.NO_ALBUM to JmIssueLook(R.string.jm_health_no_album, SfIcons.Album, JmTint.Blue),
    JmHealth.Issue.NO_GENRE to JmIssueLook(R.string.jm_health_no_genre, SfIcons.Label, JmTint.Purple),
    JmHealth.Issue.NO_YEAR to JmIssueLook(R.string.jm_health_no_year, SfIcons.Clock, JmTint.Teal),
    JmHealth.Issue.NO_TRACK to JmIssueLook(R.string.jm_health_no_track, SfIcons.Reorder, JmTint.Gray),
    JmHealth.Issue.NO_REPLAYGAIN to JmIssueLook(R.string.jm_health_no_rg, SfIcons.VolumeUp, JmTint.Green),
    JmHealth.Issue.DUPLICATE to JmIssueLook(R.string.jm_health_dupe, SfIcons.ContentCopy, JmTint.Yellow),
)

private val sections = listOf(
    R.string.jm_health_sec_lyrics to listOf(JmHealth.Issue.NO_LYRICS, JmHealth.Issue.UNTIMED_LYRICS, JmHealth.Issue.LYRICS_NOT_NEEDED),
    R.string.jm_health_sec_art to listOf(JmHealth.Issue.NO_COVER, JmHealth.Issue.SMALL_COVER),
    R.string.jm_health_sec_tags to listOf(
        JmHealth.Issue.NO_ARTIST, JmHealth.Issue.NO_ALBUM, JmHealth.Issue.NO_GENRE,
        JmHealth.Issue.NO_YEAR, JmHealth.Issue.NO_TRACK,
    ),
)

/** One tab of a grouped page: a check, and for covers the size it looks below. */
private data class IssueTab(val issue: JmHealth.Issue, val coverMin: Int? = null, val all: Boolean = false) // all: the Tags page's All tab (2.0)

/** The Artwork page's All tab: every song, whatever its cover. Carried as a cover size no cover reaches. */
private const val ALL_COVERS = Int.MAX_VALUE

/** Sections shown as one row whose page has a tab for each check (counts on the tabs, empty ones too). */
private val groupedSections = setOf(R.string.jm_health_sec_art, R.string.jm_health_sec_tags)

/** The health score counts covers under [HEALTH_COVER_MIN]; the list can also show under 1000 px, for looking only. */
private const val HEALTH_COVER_MIN = 500
private val coverSizes = listOf(HEALTH_COVER_MIN, 1000)

/** Issues that don't count against the score: a soft hint, duplicates (their own page), and songs marked as needing no lyrics. */
private val soft = setOf(JmHealth.Issue.MAYBE_LOSSY, JmHealth.Issue.DUPLICATE, JmHealth.Issue.LYRICS_NOT_NEEDED)

/**
 * Library health: a score for the whole library, then every check grouped
 * into Sound quality, Lyrics, Artwork and Tags with how many songs each
 * finds. A row opens its songs; from there, the tag editor, fetched lyrics
 * or covers for one song or many, and for sound quality the song's spectrum.
 */
@Composable
internal fun JmHealthScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { JmQuality.init(context.applicationContext) }
    val items by JmLibraryScan.items.collectAsStateWithLifecycle()
    val scanning by JmLibraryScan.progress.collectAsStateWithLifecycle()
    val quality by JmQuality.results.collectAsStateWithLifecycle()
    val checking by JmQuality.progress.collectAsStateWithLifecycle()
    val rgRun by JmLoudness.progress.collectAsStateWithLifecycle()
    val rgReview by JmLoudness.review.collectAsStateWithLifecycle()
    val rgAlbum by produceState(0, items, rgRun == null) { value = JmLoudness.albumGainPending(context, items.orEmpty()) }
    val rgReady by produceState(0, items, rgRun == null, rgReview == null) {
        value = if (rgRun == null) JmLoudness.readyCount(context, items.orEmpty()) else 0
    }
    val rgProblem by JmLoudness.problem.collectAsStateWithLifecycle()
    var rgAsk by remember { mutableStateOf<Int?>(null) } // songs waiting, while the batch size is asked
    var rgList by remember { mutableStateOf(false) }
    val coverMin = HEALTH_COVER_MIN
    var coverView by remember { mutableStateOf(HEALTH_COVER_MIN) } // the Small covers list only, never the score
    var allView by remember { mutableStateOf(false) } // the Tags page's All tab
    var open by remember { mutableStateOf<JmHealth.Issue?>(null) }
    var openTabs by remember { mutableStateOf<List<IssueTab>?>(null) } // a grouped section's page: its tabs
    var genreCheck by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { if (JmLibraryScan.items.value == null) JmLibraryScan.scan(context.applicationContext) }

    val list = items.orEmpty()
    // 2.0, once: lyrics that only say "(Instrumental)" get the Instrumental switch's tags.
    LaunchedEffect(items) { items?.let { JmNoLyrics.convertPlaceholders(context.applicationContext, it) } }
    val dupes = remember(list) {
        JmDupes.groups(list, { it.title }, { it.artist }, { it.durationS }, { it.name }).flatMap { g -> g.members.map { it.path } }.toSet()
    }
    val noLyrics by JmNoLyrics.paths.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { JmNoLyrics.init(context.applicationContext) }
    val issues = remember(list, coverMin, dupes, quality, noLyrics) {
        list.associate { it.path to JmHealth.issues(it, coverMin, it.path in dupes, JmQuality.resultFor(it)) }
    }
    val under1000 = remember(list) { list.count { item -> item.info?.cover?.let { minOf(it.first, it.second) < coverSizes.last() } == true } }
    val counts = remember(issues) { JmHealth.Issue.entries.associateWith { i -> issues.values.count { i in it } } }
    val healthy = remember(issues) { issues.values.count { set -> set.none { it !in soft } } }
    val checkable = remember(list) { list.filter(JmQuality::checkable) }
    val checked = remember(checkable, quality) { checkable.count { JmQuality.resultFor(it) != null } }

    JmPage(
        title = stringResource(R.string.jm_health_title),
        onClose = onDone,
        actions = {
            IconButton(enabled = scanning == null, onClick = { scope.launch { JmLibraryScan.scan(context.applicationContext) } }) {
                Icon(SfIcons.Cached, stringResource(R.string.jm_health_rescan), tint = MaterialTheme.colorScheme.primary)
            }
        },
    ) {
        item(key = "hero") {
            Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    // A plain Settings-style row (glyph, count, what needs a look, share healthy on
                    // the right) rather than a score ring, as Settings itself would show it.
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val fraction = if (list.isEmpty()) 0f else healthy / list.size.toFloat()
                        JmIconTile(SfIcons.LibraryHealth, JmTint.Gray)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.jm_health_songs, "%,d".format(list.size)),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            val attention = list.size - healthy
                            Text(
                                if (attention == 0) stringResource(R.string.jm_health_all_good) else stringResource(R.string.jm_health_need_look, attention),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (scanning == null && list.isNotEmpty()) {
                                Text(
                                    "${(fraction * 100).toInt()}% " + stringResource(R.string.jm_health_healthy),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            scanning?.let { (done, total2) ->
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { if (total2 == 0) 0f else done / total2.toFloat() },
                                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                                )
                                Text(stringResource(R.string.jm_health_reading, done, total2), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }

        // Sound quality
        item(key = "sound") {
            Column(Modifier.jmAppear(1).animateContentSize()) {
                JmHeader(stringResource(R.string.jm_health_sec_sound))
                JmCard {
                    val found = JmHealth.QUALITY.filter { (counts[it] ?: 0) > 0 }
                    found.forEachIndexed { i, issue ->
                        if (i > 0) JmDivider(52.dp)
                        IssueRow(issue, counts[issue] ?: 0) { open = issue }
                    }
                    if (found.isEmpty() && checked > 0 && checking == null) {
                        JmRowShell(SfIcons.Check, JmTint.Green, stringResource(R.string.jm_quality_all_fine),
                            stringResource(R.string.jm_quality_checked, checked, checkable.size))
                    }
                    val run = checking
                    if (found.isNotEmpty() || (checked > 0 && checking == null)) JmDivider(52.dp)
                    if (run != null) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.jm_quality_checking, run.first, run.second), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                TextButton(onClick = { JmQuality.stop() }) { Text(stringResource(R.string.jm_quality_stop)) }
                            }
                            val p by animateFloatAsState(if (run.second == 0) 0f else run.first / run.second.toFloat(), label = "check")
                            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().clip(CircleShape))
                        }
                    } else {
                        val fresh = checkable.size - checked
                        when {
                            checked == 0 -> JmRowShell(
                                SfIcons.Waves, JmTint.Blue, stringResource(R.string.jm_quality_check),
                                stringResource(R.string.jm_quality_check_sub, ((checkable.size * 0.15) / 60).toInt().coerceAtLeast(1), checkable.size),
                                accent = true,
                            ) { JmQuality.check(context.applicationContext, checkable) }
                            fresh > 0 -> JmRowShell(SfIcons.Waves, JmTint.Blue, stringResource(R.string.jm_quality_new, fresh), null, accent = true) {
                                JmQuality.check(context.applicationContext, checkable)
                            }
                            else -> JmRowShell(SfIcons.Cached, JmTint.Gray, stringResource(R.string.jm_quality_again), null, accent = true) {
                                JmQuality.check(context.applicationContext, checkable, again = true)
                            }
                        }
                    }
                }
                JmFooter(stringResource(R.string.jm_quality_footer))
            }
        }

        sections.forEachIndexed { s, (header, list2) ->
            item(key = "sec$header") {
                Column(Modifier.jmAppear(2 + s)) {
                    JmHeader(stringResource(header))
                    if (header in groupedSections) {
                        // One row; the page behind it has a tab per check, each with its count.
                        val tabs = if (header == R.string.jm_health_sec_art) {
                            listOf(IssueTab(JmHealth.Issue.NO_COVER), IssueTab(JmHealth.Issue.SMALL_COVER, coverMin), IssueTab(JmHealth.Issue.SMALL_COVER, coverSizes.last()), IssueTab(JmHealth.Issue.SMALL_COVER, ALL_COVERS))
                        } else list2.map { IssueTab(it) } + IssueTab(list2.first(), all = true)
                        val scored = list.count { item -> issues[item.path].orEmpty().any { it in list2 } }
                        val look = jmIssueLooks.getValue(list2.first())
                        val parts = list2.mapNotNull { iss -> (counts[iss] ?: 0).takeIf { it > 0 }?.let { n -> "$n " + tabLabel(IssueTab(iss, coverMin.takeIf { iss == JmHealth.Issue.SMALL_COVER })).lowercase() } }
                        JmCard {
                            JmRowShell(look.icon, if (scored == 0) JmTint.Gray else look.tint,
                                stringResource(if (header == R.string.jm_health_sec_art) R.string.jm_health_group_art else R.string.jm_health_group_tags),
                                parts.joinToString(" · ").ifEmpty { stringResource(R.string.jm_health_group_none) },
                                value = scored) {
                                val first = tabs.firstOrNull { t -> tabCount(t, list, counts, coverMin) > 0 } ?: tabs.first()
                                openTabs = tabs; coverView = first.coverMin ?: coverMin; allView = first.all; open = first.issue
                            }
                            // Genre check: every album's genres against Apple Music's, not only songs with none.
                            if (header == R.string.jm_health_sec_tags) {
                                JmDivider(52.dp)
                                JmRowShell(SfIcons.Label, JmTint.Purple, stringResource(R.string.jm_gc_row), stringResource(R.string.jm_gc_row_sub)) { genreCheck = true }
                            }
                        }
                        return@Column
                    }
                    JmCard {
                        list2.forEachIndexed { i, issue ->
                            if (i > 0) JmDivider(52.dp)
                            IssueRow(issue, counts[issue] ?: 0, coverMin.takeIf { issue == JmHealth.Issue.SMALL_COVER }) { open = issue }
                            if (issue == JmHealth.Issue.SMALL_COVER) {
                                // The optional, stricter size: its own row, for looking only (never in the score).
                                val big = coverSizes.last()
                                JmDivider(52.dp)
                                JmRowShell(SfIcons.Album, if (under1000 == 0) JmTint.Gray else JmTint.Indigo,
                                    stringResource(R.string.jm_health_small_cover_n, big), stringResource(R.string.jm_health_cover_optional),
                                    value = under1000, onClick = if (under1000 > 0) ({ coverView = big; open = issue }) else null)
                            }
                        }
                    }
                }
            }
        }

        item(key = "replaygain") {
            Column(Modifier.jmAppear(5).animateContentSize()) {
                JmHeader(stringResource(R.string.jm_rg_section))
                JmCard {
                    val missing = counts[JmHealth.Issue.NO_REPLAYGAIN] ?: 0
                    // One row for the songs: the list behind it has All, Measured, Tagged and Untagged.
                    JmRowShell(SfIcons.MusicNote, if (missing == 0) JmTint.Gray else JmTint.Green, stringResource(R.string.jm_health_no_rg),
                        stringResource(R.string.jm_rg_list_row_sub), value = missing) { rgList = true }
                    JmDivider(52.dp)
                    val saved by JmLoudness.lastSaved.collectAsStateWithLifecycle()
                    val run = rgRun
                    if (run != null) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(if (run.saving) R.string.jm_rg_saving else R.string.jm_rg_measuring, run.done, run.total), style = MaterialTheme.typography.bodyLarge)
                                    if (!run.saving) Text(stringResource(R.string.jm_rg_ready, run.ready), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    rgProblem?.let { pr ->
                                        Text(pluralStringResource(R.plurals.jm_rg_failed, pr.count, pr.count, pr.reason),
                                            style = MaterialTheme.typography.bodySmall, color = JmTint.Red)
                                    }
                                }
                                if (!run.saving) TextButton(onClick = { JmLoudness.stop() }) { Text(stringResource(R.string.jm_rg_stop_review)) }
                            }
                            val p by animateFloatAsState(if (run.total == 0) 0f else run.done / run.total.toFloat(), label = "rg")
                            LinearProgressIndicator(progress = { p }, color = JmTint.Green, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape))
                        }
                    } else {
                    rgProblem?.let { pr ->
                        JmRowShell(
                            SfIcons.VolumeUp, JmTint.Red, pluralStringResource(R.plurals.jm_rg_failed_row, pr.count, pr.count),
                            stringResource(R.string.jm_rg_failed_sub, pr.song, pr.reason),
                        )
                        JmDivider(52.dp)
                    }
                    if (rgReady > 0) {
                        JmRowShell(
                            SfIcons.VolumeUp, JmTint.Green, pluralStringResource(R.plurals.jm_rg_save_measured, rgReady, rgReady),
                            null, accent = true,
                        ) { if (JmTools.canWrite()) scope.launch { JmLoudness.saveMeasured(context, list) } }
                        if (missing > 0) {
                            JmDivider(52.dp)
                            JmRowShell(
                                SfIcons.VolumeUp, JmTint.Green, pluralStringResource(R.plurals.jm_rg_tag, missing, missing),
                                stringResource(R.string.jm_rg_tag_sub, ((missing * 2.5) / 60).toInt().coerceAtLeast(1)),
                                accent = true,
                            ) { if (JmTools.canWrite()) JmLoudness.run(context.applicationContext, list) }
                        }
                    } else if (missing == 0 && rgAlbum > 0) {
                        JmRowShell(
                            SfIcons.VolumeUp, JmTint.Green, pluralStringResource(R.plurals.jm_rg_album_left, rgAlbum, rgAlbum),
                            stringResource(R.string.jm_rg_album_left_sub), accent = true,
                        ) { if (JmTools.canWrite()) JmLoudness.run(context.applicationContext, list) }
                    } else if (missing == 0) {
                        JmRowShell(SfIcons.Check, JmTint.Green, stringResource(R.string.jm_rg_all),
                            saved?.let { pluralStringResource(R.plurals.jm_rg_saved_last, it, it) })
                    } else {
                        JmRowShell(
                            SfIcons.VolumeUp, JmTint.Green, pluralStringResource(R.plurals.jm_rg_tag, missing, missing),
                            stringResource(R.string.jm_rg_tag_sub, ((missing * 2.5) / 60).toInt().coerceAtLeast(1)),
                            accent = true,
                        ) { if (JmTools.canWrite()) JmLoudness.run(context.applicationContext, list) }
                    }
                    }
                }
                JmFooter(stringResource(R.string.jm_rg_footer))
            }
        }

        item(key = "motion") {
            Box(Modifier.jmAppear(6)) { JmMotionSection(list) }
        }

        item(key = "dupes") {
            Column(Modifier.jmAppear(7)) {
                JmHeader(stringResource(R.string.jm_health_sec_dupes))
                JmCard {
                    JmRowShell(
                        SfIcons.ContentCopy, JmTint.Yellow, stringResource(R.string.jm_health_dupe_row), null,
                        value = (counts[JmHealth.Issue.DUPLICATE] ?: 0),
                    ) { JmTools.show(JmTools.Tool.Duplicates) }
                }
            }
        }
    }

    open?.let { issue ->
        val filteredItems = remember(issue, list, issues, allView, coverView, coverMin, noLyrics) {
            if (allView || (issue == JmHealth.Issue.SMALL_COVER && coverView == ALL_COVERS)) {
                list
            } else if (issue == JmHealth.Issue.SMALL_COVER && coverView != coverMin) {
                list.filter { item -> item.info?.cover?.let { minOf(it.first, it.second) < coverView } == true }
            } else if (issue == JmHealth.Issue.NO_LYRICS) {
                // Songs marked instrumental stay here too, with their switch on, so a mark made by mistake is easy to undo.
                list.filter { JmHealth.Issue.NO_LYRICS in issues[it.path].orEmpty() || (it.lyrics == JmLibraryScan.Lyrics.NONE && (it.path in noLyrics || JmNoLyrics.tagged(it))) }
            } else {
                list.filter { issue in issues[it.path].orEmpty() }
            }
        }
        val tabLabels = openTabs?.map { t -> tabLabel(t) + " " + tabCount(t, list, counts, coverMin) }
        JmIssueList(
            issue = issue,
            items = filteredItems,
            issues = issues,
            coverMin = coverView,
            onCoverMin = { coverView = it },
            onDone = { open = null; openTabs = null; coverView = coverMin; allView = false },
            tabs = tabLabels,
            tab = openTabs?.indexOfFirst { it.all == allView && it.issue == issue && (it.coverMin == null || it.coverMin == coverView) } ?: 0,
            onTab = { i -> openTabs?.getOrNull(i)?.let { t -> coverView = t.coverMin ?: coverMin; allView = t.all; open = t.issue } },
        )
    }
    if (rgList) JmReplayGainList(list, onDone = { rgList = false })
    if (genreCheck) JmGenreCheckPage(list, onDone = { genreCheck = false })
    rgAsk?.let { waiting ->
        JmReplayGainBatchDialog(
            waiting = waiting,
            last = remember { JmLoudness.lastBatch(context) },
            onStart = { n -> rgAsk = null; JmLoudness.run(context.applicationContext, list, n) },
            onDismiss = { rgAsk = null },
        )
    }
    rgReview?.let { JmReplayGainReview(it, onDone = { JmLoudness.dismissReview() }) }
}

/** A grouped page's tab label: the check's name, or "Under 1000 px" for a cover size. */
@Composable
private fun tabLabel(t: IssueTab): String =
    if (t.all || t.coverMin == ALL_COVERS) stringResource(R.string.jm_health_all_covers)
    else if (t.coverMin != null) stringResource(R.string.jm_health_under_px, t.coverMin) else stringResource(jmIssueLooks.getValue(t.issue).label)

/** How many songs a tab holds. */
private fun tabCount(t: IssueTab, list: List<JmLibraryScan.Item>, counts: Map<JmHealth.Issue, Int>, scoreMin: Int): Int =
    if (t.all || t.coverMin == ALL_COVERS) list.size
    else if (t.coverMin != null && t.coverMin != scoreMin) list.count { item -> item.info?.cover?.let { minOf(it.first, it.second) < t.coverMin } == true }
    else counts[t.issue] ?: 0

/** One check: its tile, its name, and how many songs it finds (a green "None" when it finds nothing). */
@Composable
private fun IssueRow(issue: JmHealth.Issue, count: Int, coverMin: Int? = null, onClick: () -> Unit) {
    val look = jmIssueLooks.getValue(issue)
    val title = if (coverMin != null) stringResource(R.string.jm_health_small_cover_n, coverMin) else stringResource(look.label)
    JmRowShell(look.icon, if (count == 0) JmTint.Gray else look.tint, title, null, value = count, onClick = if (count > 0) onClick else null)
}

/** The standard tool row: tile, title and subtitle, then a count and a chevron. */
@Composable
internal fun JmRowShell(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String?,
    value: Int? = null,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        // Laid out as Settings' SettingsRow: 16 dp sides, 52 dp tall at least, a 22 dp glyph.
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        JmIconTile(icon, tint, size = 22.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                fontWeight = if (accent) FontWeight.Medium else FontWeight.Normal)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 5)
        }
        Spacer(Modifier.width(12.dp))
        if (value != null) {
            if (value == 0) {
                Text(stringResource(R.string.jm_health_none), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                JmCount(value, MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onClick != null && !accent) { Spacer(Modifier.width(4.dp)); Chevron() }
    }
}

/**
 * The songs one check finds: search, select, and act on them. A tap opens
 * the tag editor, or for a sound quality check the song's spectrum.
 */
@OptIn(ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun JmIssueList(
    issue: JmHealth.Issue,
    items: List<JmLibraryScan.Item>,
    issues: Map<String, Set<JmHealth.Issue>>,
    coverMin: Int,
    onCoverMin: (Int) -> Unit,
    onDone: () -> Unit,
    /** For a grouped page (Artwork, Tags): a tab per check, with counts; null for a single check. */
    tabs: List<String>? = null,
    tab: Int = 0,
    onTab: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val changes by JmFiles.changes.collectAsStateWithLifecycle()
    var startChanges by remember { mutableStateOf(changes) }
    var query by remember { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var working by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var covers by remember { mutableStateOf<List<Pair<JmLibraryScan.Item, JmFlacTags.Picture>>?>(null) }
    var detail by remember { mutableStateOf<JmLibraryScan.Item?>(null) }
    var genreRun by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var genreJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var genres by remember { mutableStateOf<Pair<List<JmLibraryScan.Item>, Map<String, JmGenreFetch.Found>>?>(null) }
    val look = jmIssueLooks.getValue(issue)
    // Genre, year and track number can be looked up online from their own lists.
    val findField = when (issue) {
        JmHealth.Issue.NO_GENRE -> JmGenreFetch.Field.GENRE
        JmHealth.Issue.NO_YEAR -> JmGenreFetch.Field.YEAR
        JmHealth.Issue.NO_TRACK -> JmGenreFetch.Field.TRACK
        else -> null
    }
    val findTexts = findField?.texts()
    val findGenres: (List<JmLibraryScan.Item>) -> Unit = { all ->
        val batch = all.filter { it.info != null } // only FLACs can be written
        if (findField != null && genreJob == null && batch.isNotEmpty()) {
            genreJob = scope.launch {
                try {
                    val (looked, found) = JmGenreFetch.findAll(findField, batch) { d, t -> genreRun = d to t }
                    if (found.isEmpty()) Toast.makeText(context, findField.texts().none, Toast.LENGTH_LONG).show()
                    else genres = looked to found
                } finally {
                    genreRun = null
                    genreJob = null
                }
            }
        }
    }

    // No lyrics: each song has an Instrumental switch. Songs not marked come first, newest files on top, so new
    // songs are dealt with first; the order is the one at opening, so a song doesn't jump away when switched.
    val instrumental = issue == JmHealth.Issue.NO_LYRICS
    val marks by JmNoLyrics.paths.collectAsStateWithLifecycle()
    val markedAtOpen = remember { items.filter(JmNoLyrics::isMarked).map { it.path }.toSet() }
    // A switch shows its new place at once; the file is written in the background.
    val switched = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val shown = remember(items, query) {
        items.filter { JmHealth.search(it, query) }.let { found ->
            if (instrumental) found.sortedWith(compareBy<JmLibraryScan.Item>({ it.path in markedAtOpen }, { -it.modified }, { it.title.lowercase() }))
            else found.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.title.lowercase() }))
        }
    }
    LaunchedEffect(changes) {
        if (changes != startChanges) {
            startChanges = changes
            JmLibraryScan.reread(shown.map { it.path }.toSet())
        }
    }
    val picked = shown.filter { it.path in selected }
    val title = when {
        tabs != null && issue in setOf(JmHealth.Issue.NO_COVER, JmHealth.Issue.SMALL_COVER) -> stringResource(R.string.jm_health_group_art)
        tabs != null -> stringResource(R.string.jm_health_group_tags)
        issue == JmHealth.Issue.SMALL_COVER -> stringResource(R.string.jm_health_small_cover_n, coverMin)
        else -> stringResource(look.label)
    }

    JmPage(
        title = title,
        onClose = onDone,
        actions = {
            TextButton(onClick = { selecting = !selecting; if (!selecting) selected = emptySet() }) {
                Text(stringResource(if (selecting) R.string.jm_health_done else R.string.jm_health_select), fontWeight = FontWeight.SemiBold)
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = selecting && picked.isNotEmpty(),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 6.dp),
                ) {
                    working?.let { (d, t) -> LinearProgressIndicator(progress = { d / t.toFloat() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        if (issue == JmHealth.Issue.NO_LYRICS || issue == JmHealth.Issue.UNTIMED_LYRICS || issue == JmHealth.Issue.LYRICS_NOT_NEEDED) {
                            val on = issue != JmHealth.Issue.LYRICS_NOT_NEEDED
                            BarAction(
                                if (on) SfIcons.MusicOff else SfIcons.Notes,
                                stringResource(if (on) R.string.jm_health_mark_not_needed else R.string.jm_health_mark_needed),
                                enabled = true,
                            ) {
                                JmNoLyrics.set(context.applicationContext, picked, on)
                                selected = emptySet()
                                selecting = false
                            }
                        }
                        if (findTexts != null) {
                            BarAction(look.icon, stringResource(findTexts.findShort), enabled = genreJob == null) { findGenres(picked) }
                        }
                        BarAction(SfIcons.LocalOffer, stringResource(R.string.jm_health_edit), enabled = true) {
                            JmTools.show(JmTools.Tool.Tags(picked.map { it.song }))
                        }
                        BarAction(SfIcons.Notes, stringResource(R.string.jm_health_fetch_lyrics), enabled = working == null) {
                            val sources = if (AppSettings.syncedLyrics.value) AppSettings.lyricsSources.value else emptySet()
                            if (sources.isEmpty()) {
                                Toast.makeText(context, R.string.jm_health_lyrics_off, Toast.LENGTH_LONG).show()
                                return@BarAction
                            }
                            val batch = picked
                            scope.launch {
                                var found = 0
                                batch.forEachIndexed { i, item ->
                                    working = i to batch.size
                                    val result = runCatching {
                                        LyricsRepository.lyrics(
                                            item.song.videoId, item.title, item.artist, (item.durationS ?: 0) * 1000L, item.album.ifBlank { null },
                                            sources, AppSettings.lyricsSourceOrder.value, prioritizeSyllableSync = true,
                                        )
                                    }.getOrNull()
                                    if (result != null && result.lines.isNotEmpty()) {
                                        found++
                                        JmLyricsStore.fetched(item.song.localUri, item.title, item.artist, result)
                                    }
                                }
                                working = null
                                Toast.makeText(context, context.getString(R.string.jm_health_lyrics_found, found, batch.size), Toast.LENGTH_LONG).show()
                                if (found > 0) JmTools.show(JmTools.Tool.Review)
                            }
                        }
                        BarAction(SfIcons.Album, stringResource(R.string.jm_health_fetch_covers), enabled = working == null) {
                            val batch = picked.filter { it.info != null }
                            scope.launch {
                                val found = ArrayList<Pair<JmLibraryScan.Item, JmFlacTags.Picture>>()
                                batch.forEachIndexed { i, item ->
                                    working = i to batch.size
                                    JmCoverFetch.find(item.tag("ALBUMARTIST") ?: item.artist, item.album, item.title)?.let { found += item to it }
                                }
                                working = null
                                if (found.isEmpty()) Toast.makeText(context, R.string.jm_tag_cover_none_found, Toast.LENGTH_SHORT).show()
                                else covers = found
                            }
                        }
                    }
                }
            }
        },
    ) {
        if (tabs != null) item(key = "tabs") { JmTabStrip(tabs, tab) { i -> selected = emptySet(); selecting = false; onTab(i) } }
        item(key = "search") { JmSearchField(query, { query = it }, stringResource(R.string.jm_health_search)) }
        if (findTexts != null && (!selecting || genreRun != null)) {
            item(key = "genres") {
                Column(Modifier.animateContentSize().padding(top = 8.dp)) {
                    JmCard {
                        val run = genreRun
                        if (run != null) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.jm_genre_looking, run.first, run.second), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { JmGenreFetch.stop() }) { Text(stringResource(R.string.jm_quality_stop)) }
                                }
                                val p by animateFloatAsState(if (run.second == 0) 0f else run.first / run.second.toFloat(), label = "genres")
                                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().clip(CircleShape))
                            }
                        } else {
                            JmRowShell(
                                look.icon, look.tint, stringResource(findTexts.find, shown.size),
                                stringResource(findTexts.findSub), accent = true,
                            ) { findGenres(shown) }
                        }
                    }
                }
            }
        }
        if (issue == JmHealth.Issue.SMALL_COVER && tabs == null) {
            item(key = "sizes") {
                Column {
                    JmSegmented(coverSizes.map { context.getString(R.string.jm_health_px, it) }, coverSizes.indexOf(coverMin).coerceAtLeast(0), { onCoverMin(coverSizes[it]) },
                        Modifier.padding(vertical = 4.dp))
                    Text(
                        stringResource(if (coverMin == HEALTH_COVER_MIN) R.string.jm_health_cover_counts else R.string.jm_health_cover_view_only, HEALTH_COVER_MIN),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET, top = 2.dp),
                    )
                }
            }
        }
        item(key = "count") {
            Row(Modifier.fillMaxWidth().padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (selecting) stringResource(R.string.jm_health_selected, picked.size) else stringResource(R.string.jm_health_list_count, shown.size),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
                if (selecting) {
                    TextButton(onClick = {
                        selected = if (picked.size == shown.size && shown.isNotEmpty()) emptySet() else shown.map { it.path }.toSet()
                    }) {
                        Text(stringResource(if (picked.size == shown.size && shown.isNotEmpty()) R.string.jm_health_select_none else R.string.jm_health_select_all))
                    }
                }
            }
        }
        itemsIndexed(shown, key = { _, it -> it.path }) { index, item ->
            val isOn = item.path in selected
            Column(Modifier.animateItem().jmAppear(index + 2)) {
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                when {
                                    selecting -> selected = if (isOn) selected - item.path else selected + item.path
                                    issue in JmHealth.QUALITY -> detail = item
                                    else -> JmTools.show(JmTools.Tool.Tags(listOf(item.song)))
                                }
                            },
                            onLongClick = { selecting = true; selected = selected + item.path },
                        )
                        .padding(horizontal = GROUP_INSET, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(selecting, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                        Box(Modifier.padding(end = 12.dp)) { JmCheck(isOn) }
                    }
                    JmArt(item.song.thumbnailUrl)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(item.artist.ifBlank { "?" }, item.album.ifBlank { item.folder }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        val others = issues[item.path].orEmpty().filter { it != issue && !(instrumental && it == JmHealth.Issue.LYRICS_NOT_NEEDED) }.sortedBy { it.ordinal }.take(3)
                        val q = JmQuality.resultFor(item)
                        if (others.isNotEmpty() || (issue in JmHealth.QUALITY && q != null)) {
                            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (issue in JmHealth.QUALITY && q != null) {
                                    val cut = q.cutoffHz
                                    if (cut != null) JmPill(context.getString(R.string.jm_quality_khz, "%.1f".format(cut / 1000f)), look.tint, strong = true)
                                    JmQualityMath.estimateKbps(cut)?.let { JmPill("≈ " + context.getString(R.string.jm_quality_kbps, it), look.tint) }
                                }
                                others.forEach { o -> JmPill(stringResource(jmIssueLooks.getValue(o).label), jmIssueLooks.getValue(o).tint) }
                            }
                        }
                    }
                    if (instrumental && !selecting) {
                        val on = switched[item.path] ?: (item.path in marks || JmNoLyrics.tagged(item))
                        Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            androidx.compose.material3.Switch(checked = on, onCheckedChange = { switched[item.path] = it; JmNoLyrics.set(context.applicationContext, listOf(item), it) })
                            Text(stringResource(R.string.jm_health_instrumental), style = MaterialTheme.typography.labelSmall,
                                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else if (!selecting) Chevron()
                }
                JmDivider(GROUP_INSET + 60.dp)
            }
        }
    }

    covers?.let { found -> JmCoverReview(found, onDone = { covers = null }) }
    detail?.let { item -> JmQualityDetail(item, onDone = { detail = null }) }
    genres?.let { (asked, found) -> JmGenreReview(findField ?: JmGenreFetch.Field.GENRE, asked, found, onDone = { genres = null; selecting = false; selected = emptySet() }) }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A round tick, filled when on. */
@Composable
internal fun JmCheck(on: Boolean) {
    val fill by animateFloatAsState(if (on) 1f else 0f, label = "tick")
    Box(
        Modifier.size(24.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = fill))
            .border(1.5.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(SfIcons.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp).graphicsLayer { scaleX = fill; scaleY = fill })
    }
}

/** Covers found online for the chosen songs: tick the right ones, then save them into the files. */
@Composable
private fun JmCoverReview(found: List<Pair<JmLibraryScan.Item, JmFlacTags.Picture>>, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keep by remember { mutableStateOf(found.map { it.first.path }.toSet()) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val thumbs by produceState<Map<String, android.graphics.Bitmap?>>(emptyMap(), found) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            found.associate { (item, pic) ->
                item.path to runCatching {
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(pic.data, 0, pic.data.size, bounds)
                    var sample = 1
                    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                    while (maxDim / (sample * 2) >= 192) sample *= 2
                    android.graphics.BitmapFactory.decodeByteArray(
                        pic.data, 0, pic.data.size,
                        android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
                    )
                }.getOrNull()
            }
        }
    }
    JmPage(
        title = stringResource(R.string.jm_health_covers_title),
        onClose = onDone,
        bottomBar = {
            Column {
                progress?.let { (d, t) -> LinearProgressIndicator(progress = { d / t.toFloat() }, modifier = Modifier.fillMaxWidth()) }
                Button(
                    enabled = keep.isNotEmpty() && progress == null,
                    onClick = {
                        if (!JmTools.canWrite()) return@Button
                        val batch = found.filter { it.first.path in keep }
                        scope.launch {
                            val tally = IntArray(JmTagWriter.Outcome.entries.size)
                            batch.forEachIndexed { i, (item, pic) ->
                                progress = i to batch.size
                                tally[JmTagWriter.write(context.applicationContext, item.path, JmFlacTags.Edit(cover = pic)).ordinal]++
                            }
                            progress = null
                            report(context, tally)
                            onDone()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(50.dp),
                ) { Text(stringResource(R.string.jm_health_save_covers, keep.size), fontWeight = FontWeight.SemiBold) }
            }
        },
    ) {
        itemsIndexed(found, key = { _, it -> it.first.path }) { index, (item, pic) ->
            val on = item.path in keep
            Row(
                Modifier.jmAppear(index).fillMaxWidth().clickable { keep = if (on) keep - item.path else keep + item.path }
                    .padding(horizontal = GROUP_INSET, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                JmCheck(on)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    thumbs[item.path]?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${item.artist} · ${item.album}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.padding(top = 4.dp)) { JmPill("${pic.width} × ${pic.height}", JmTint.Blue) }
                }
            }
        }
    }
}
