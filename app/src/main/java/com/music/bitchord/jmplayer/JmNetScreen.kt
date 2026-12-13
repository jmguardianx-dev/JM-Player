package com.music.bitchord.jmplayer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons
import java.text.DateFormat
import java.util.Date

private const val NET_SERVERS = 0
private const val NET_RECENT = 1
private const val NET_REFUSED = 2

private data class NetHost(val host: String, val feature: String, val sent: Int, val refused: Int, val last: Long)

/**
 * Settings > Network activity: every server JM Player contacted or was
 * stopped from contacting (see [JmNet]), by server, newest first, or only
 * what was refused. Kept on the phone; Clear empties it.
 */
@Composable
internal fun JmNetScreen(onDone: () -> Unit) {
    val netVersion by JmNet.version.collectAsStateWithLifecycle()
    val log = remember(netVersion) { JmNet.snapshot() }
    val online by JmOnline.enabled.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(NET_SERVERS) }
    val hosts = remember(log) {
        log.groupBy { it.host }.map { (host, es) ->
            NetHost(host, es.first().feature, es.count { !it.blocked }, es.count { it.blocked }, es.maxOf { it.time })
        }.sortedByDescending { it.last }
    }
    val since = log.lastOrNull()?.time
    val time = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    JmPage(
        stringResource(R.string.jm_net_title), onDone,
        actions = {
            IconButton(enabled = log.isNotEmpty(), onClick = { JmNet.clear() }) {
                Icon(SfIcons.Trash, stringResource(R.string.jm_net_clear), tint = MaterialTheme.colorScheme.primary)
            }
        },
    ) {
        item(key = "hero") {
            Box(Modifier.jmAppear(0).padding(top = 8.dp)) {
                JmCard {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text(
                            stringResource(if (online) R.string.jm_net_online_on else R.string.jm_net_online_off),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            color = if (online) JmTint.Blue else JmTint.Green,
                        )
                        Text(
                            stringResource(
                                R.string.jm_net_counts,
                                log.count { !it.blocked }, log.count { it.blocked }, hosts.size,
                            ),
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(
                            if (since == null) stringResource(R.string.jm_net_empty)
                            else stringResource(R.string.jm_net_since, time.format(Date(since))),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        item(key = "seg") {
            JmSegmented(
                listOf(
                    stringResource(R.string.jm_net_tab_servers),
                    stringResource(R.string.jm_net_tab_recent),
                    stringResource(R.string.jm_net_tab_refused),
                ),
                tab, { tab = it }, Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
        }
        if (tab == NET_SERVERS) {
            itemsIndexed(hosts, key = { _, h -> "h:" + h.host }) { i, h ->
                Column(Modifier.animateItem().jmAppear(i)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.host, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                h.feature + " · " + time.format(Date(h.last)),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (h.sent > 0) JmPill(pluralStringResource(R.plurals.jm_net_sent, h.sent, h.sent), JmTint.Blue)
                                if (h.refused > 0) JmPill(pluralStringResource(R.plurals.jm_net_refused, h.refused, h.refused), JmTint.Red)
                            }
                        }
                    }
                    JmDivider(20.dp)
                }
            }
        } else {
            val shown = if (tab == NET_REFUSED) log.filter { it.blocked } else log
            itemsIndexed(shown.take(500), key = { i, e -> "e:$i:" + e.time + e.host }) { i, e ->
                Column(Modifier.jmAppear(i)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(e.host + e.path, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            when {
                                e.blocked -> JmPill(stringResource(R.string.jm_net_pill_refused), JmTint.Red, strong = true)
                                e.code == 0 -> JmPill(stringResource(R.string.jm_net_pill_failed), JmTint.Orange)
                                else -> JmPill(e.code.toString(), if (e.code in 200..399) JmTint.Green else JmTint.Orange)
                            }
                            JmPill(e.feature, JmTint.Gray)
                            Text(time.format(Date(e.time)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        e.why?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = JmTint.Red) }
                    }
                    JmDivider(20.dp)
                }
            }
        }
        item(key = "foot") { JmFooter(stringResource(R.string.jm_net_footer)) }
    }
}
