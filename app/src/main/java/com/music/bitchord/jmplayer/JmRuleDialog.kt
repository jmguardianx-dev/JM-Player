package com.music.bitchord.jmplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.icons.SfIcons

/** The list of rule playlists, each to edit or delete, and New rule playlist. */
@Composable
internal fun JmRuleListDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    val rules by JmRulePlaylists.rules.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<JmRulePlaylists.Rule?>(null) }

    editing?.let { rule ->
        JmRuleEditDialog(rule, onDone = { editing = null })
        return
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.jm_rules)) },
        text = {
            Column {
                Text(stringResource(R.string.jm_rules_explain), style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 320.dp).padding(top = 8.dp)) {
                    items(rules, key = { it.id }) { rule ->
                        Row(
                            Modifier.fillMaxWidth().clickable { editing = rule }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(rule.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                                Text(summary(rule), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { JmRulePlaylists.delete(context, rule.id) }) {
                                Icon(SfIcons.Trash, contentDescription = stringResource(R.string.jm_rule_delete), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { editing = JmRulePlaylists.Rule(id = JmRulePlaylists.newId(), title = "") }) {
                Text(stringResource(R.string.jm_rule_new))
            }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.jm_done)) } },
    )
}

private enum class Bpm { ANY, BELOW, BETWEEN, ABOVE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JmRuleEditDialog(rule: JmRulePlaylists.Rule, onDone: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(rule.title) }
    var genres by remember { mutableStateOf(rule.genre.split(',').map { it.trim() }.filter { it.isNotEmpty() }) }
    var artists by remember { mutableStateOf(rule.artists) }
    var bpm by remember {
        mutableStateOf(when {
            rule.bpmFrom != null && rule.bpmTo != null -> Bpm.BETWEEN
            rule.bpmFrom != null -> Bpm.ABOVE
            rule.bpmTo != null -> Bpm.BELOW
            else -> Bpm.ANY
        })
    }
    var low by remember { mutableStateOf((if (rule.bpmTo != null && rule.bpmFrom == null) rule.bpmTo else rule.bpmFrom)?.toString().orEmpty()) }
    var high by remember { mutableStateOf(rule.bpmTo?.toString().orEmpty()) }
    var options by remember { mutableStateOf<Pair<List<String>, List<String>>?>(null) }
    LaunchedEffect(Unit) { options = withContext(Dispatchers.IO) { runCatching { JmRulePlaylists.options(context) }.getOrDefault(emptyList<String>() to emptyList()) } }

    // Below and Above use the first box; Between uses both.
    val bpmFrom = when (bpm) { Bpm.ABOVE, Bpm.BETWEEN -> low.toIntOrNull(); else -> null }
    val bpmTo = when (bpm) { Bpm.BELOW -> low.toIntOrNull(); Bpm.BETWEEN -> high.toIntOrNull(); else -> null }
    val bpmOk = when (bpm) {
        Bpm.ANY -> true
        Bpm.BETWEEN -> bpmFrom != null && bpmTo != null && bpmFrom <= bpmTo
        else -> low.toIntOrNull() != null
    }
    // Old rules keep their folder, typed artist and years until they're edited here.
    val legacy = rule.folder.isNotBlank() || rule.artist.isNotBlank() || rule.yearFrom != null || rule.yearTo != null
    val anyRule = genres.isNotEmpty() || artists.isNotEmpty() || bpm != Bpm.ANY

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(if (rule.title.isEmpty()) R.string.jm_rule_new else R.string.jm_rule_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Field(title, { title = it }, R.string.jm_playlist_name)
                Text(stringResource(R.string.jm_rule_optional), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                Pick(R.string.jm_rule_genre, genres, options?.first, onChange = { genres = it })
                Pick(R.string.jm_rule_artist, artists, options?.second, onChange = { artists = it })
                Text(stringResource(R.string.jm_rule_bpm), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Bpm.ANY to R.string.jm_rule_bpm_any, Bpm.BELOW to R.string.jm_rule_bpm_below,
                        Bpm.BETWEEN to R.string.jm_rule_bpm_between, Bpm.ABOVE to R.string.jm_rule_bpm_above).forEach { (mode, label) ->
                        FilterChip(selected = bpm == mode, onClick = { bpm = mode }, label = { Text(stringResource(label)) })
                    }
                }
                if (bpm != Bpm.ANY) Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(low, { low = it.filter(Char::isDigit).take(3) }, R.string.jm_rule_bpm, number = true, modifier = Modifier.weight(1f))
                    if (bpm == Bpm.BETWEEN) {
                        Text(stringResource(R.string.jm_rule_bpm_and), modifier = Modifier.padding(horizontal = 8.dp))
                        Field(high, { high = it.filter(Char::isDigit).take(3) }, R.string.jm_rule_bpm, number = true, modifier = Modifier.weight(1f))
                    }
                }
                if (bpm != Bpm.ANY) Text(stringResource(R.string.jm_rule_bpm_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (legacy) Text(stringResource(R.string.jm_rule_legacy, summary(rule.copy(genre = "", artists = emptyList(), bpmFrom = null, bpmTo = null))),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && anyRule && bpmOk, onClick = {
                JmRulePlaylists.save(context, rule.copy(
                    title = title.trim(), genre = genres.joinToString(", "), artists = artists,
                    folder = "", artist = "", yearFrom = null, yearTo = null,
                    bpmFrom = bpmFrom, bpmTo = bpmTo,
                ))
                onDone()
            }) { Text(stringResource(R.string.jm_rule_save)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** A field that drops down the library's [options] as you type; each pick shows as a chip under it. Null options: still loading. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Pick(label: Int, picked: List<String>, options: List<String>?, onChange: (List<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    val shown = remember(query, options, picked) {
        options.orEmpty().filter { o -> picked.none { it.equals(o, ignoreCase = true) } && o.contains(query.trim(), ignoreCase = true) }.take(60)
    }
    ExposedDropdownMenuBox(expanded = open && shown.isNotEmpty(), onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; open = true },
            singleLine = true,
            label = { Text(stringResource(label)) },
            placeholder = { Text(stringResource(if (options == null) R.string.jm_rule_loading else R.string.jm_rule_any)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = open && shown.isNotEmpty(), onDismissRequest = { open = false }) {
            shown.forEach { option ->
                DropdownMenuItem(text = { Text(option, maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = {
                    onChange(picked + option)
                    query = ""
                    open = false
                })
            }
        }
    }
    if (picked.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        picked.forEach { value ->
            InputChip(selected = true, onClick = { onChange(picked - value) }, label = { Text(value) },
                trailingIcon = { Icon(SfIcons.Close, contentDescription = null, modifier = Modifier.size(16.dp)) })
        }
    }
    Spacer(Modifier.size(8.dp))
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    hint: Int? = null,
    number: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(stringResource(label)) },
        placeholder = hint?.let { { Text(stringResource(it)) } },
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier.padding(bottom = 4.dp),
    )
}

private fun summary(rule: JmRulePlaylists.Rule): String = listOfNotNull(
    rule.folder.takeIf { it.isNotBlank() },
    rule.genre.takeIf { it.isNotBlank() },
    rule.artist.takeIf { it.isNotBlank() },
    rule.artists.takeIf { it.isNotEmpty() }?.joinToString(", "),
    when {
        rule.yearFrom != null && rule.yearTo != null -> "${rule.yearFrom}–${rule.yearTo}"
        rule.yearFrom != null -> "${rule.yearFrom}+"
        rule.yearTo != null -> "≤${rule.yearTo}"
        else -> null
    },
    when {
        rule.bpmFrom != null && rule.bpmTo != null -> "${rule.bpmFrom}–${rule.bpmTo} BPM"
        rule.bpmFrom != null -> "> ${rule.bpmFrom} BPM"
        rule.bpmTo != null -> "< ${rule.bpmTo} BPM"
        else -> null
    },
).joinToString(" · ")
