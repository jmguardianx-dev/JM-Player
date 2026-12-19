package com.music.bitchord.jmplayer

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.BuildConfig
import com.music.bitchord.R

/**
 * Settings > About > Version history, and What's new after an update: each
 * release in a card with its version and date, as Apple's version history
 * lists them. In the full history only the newest card is open; the rest show
 * their first lines and open with "more". What's new shows just the releases
 * passed [releases] in full, with a way on to the whole history.
 */
@Composable
internal fun JmChangelogScreen(releases: List<JmChangelog.Release>?, onDone: () -> Unit) {
    val context = LocalContext.current
    val all = remember { JmChangelog.load(context.applicationContext) }
    val whatsNew = releases != null
    val shown = releases ?: all
    JmPage(stringResource(if (whatsNew) R.string.jm_whats_new_title else R.string.jm_changelog_title), onDone) {
        item(key = "intro") {
            JmFooter(
                if (whatsNew) stringResource(R.string.jm_whats_new_intro, BuildConfig.VERSION_NAME)
                else stringResource(R.string.jm_changelog_intro, BuildConfig.VERSION_NAME),
            )
        }
        if (shown.isEmpty()) {
            item(key = "none") { JmFooter(stringResource(R.string.jm_changelog_none)) }
        }
        shown.forEachIndexed { i, release ->
            item(key = "r:" + release.version) {
                Box(Modifier.jmAppear(i).padding(top = if (i == 0) 16.dp else 12.dp)) {
                    ReleaseCard(release, startOpen = whatsNew || i == 0)
                }
            }
        }
        if (whatsNew) {
            item(key = "all") {
                Text(
                    stringResource(R.string.jm_changelog_see_all),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 24.dp, top = 20.dp)
                        .clickable { onDone(); JmTools.show(JmTools.Tool.Changelog(null)) }
                        .padding(vertical = 8.dp),
                )
            }
        }
    }
}

private const val PREVIEW_BLOCKS = 2

@Composable
private fun ReleaseCard(release: JmChangelog.Release, startOpen: Boolean) {
    var open by rememberSaveable(release.version) { mutableStateOf(startOpen) }
    val long = release.blocks.size > PREVIEW_BLOCKS
    JmCard {
        Column(Modifier.fillMaxWidth().animateContentSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (release.version.firstOrNull()?.isDigit() == true) stringResource(R.string.jm_changelog_version, release.version)
                    else release.version,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                release.date?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val blocks = if (open || !long) release.blocks else release.blocks.take(PREVIEW_BLOCKS)
            blocks.forEach { Block(it, clipped = !open && long) }
            if (long) {
                Text(
                    stringResource(if (open) R.string.jm_changelog_less else R.string.jm_changelog_more),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp).clickable { open = !open }.padding(vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Block(block: JmChangelog.Block, clipped: Boolean) {
    val body = MaterialTheme.typography.bodyMedium
    val lines = if (clipped) 3 else Int.MAX_VALUE
    when (block) {
        is JmChangelog.Block.Heading -> Text(
            block.text, style = body, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 12.dp),
        )
        is JmChangelog.Block.Para -> Text(
            block.text, style = body, maxLines = lines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        is JmChangelog.Block.Bullet -> Row(Modifier.padding(top = 8.dp)) {
            Text("•", style = body, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(14.dp))
            Text(
                block.text, style = body, maxLines = lines,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
