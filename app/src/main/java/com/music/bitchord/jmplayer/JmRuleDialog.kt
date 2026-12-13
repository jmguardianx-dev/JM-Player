package com.music.bitchord.jmplayer

import androidx.compose.foundation.clickable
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

@Composable
private fun JmRuleEditDialog(rule: JmRulePlaylists.Rule, onDone: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(rule.title) }
    var folder by remember { mutableStateOf(rule.folder) }
    var genre by remember { mutableStateOf(rule.genre) }
    var artist by remember { mutableStateOf(rule.artist) }
    var from by remember { mutableStateOf(rule.yearFrom?.toString().orEmpty()) }
    var to by remember { mutableStateOf(rule.yearTo?.toString().orEmpty()) }
    val anyRule = listOf(folder, genre, artist, from, to).any { it.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(if (rule.title.isEmpty()) R.string.jm_rule_new else R.string.jm_rule_edit)) },
        text = {
            Column {
                Field(title, { title = it }, R.string.jm_playlist_name)
                Field(folder, { folder = it }, R.string.jm_rule_folder, R.string.jm_rule_folder_hint)
                Field(genre, { genre = it }, R.string.jm_rule_genre, R.string.jm_rule_genre_hint)
                Field(artist, { artist = it }, R.string.jm_rule_artist)
                Row {
                    Field(from, { from = it.filter(Char::isDigit).take(4) }, R.string.jm_rule_year_from, number = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.size(8.dp))
                    Field(to, { to = it.filter(Char::isDigit).take(4) }, R.string.jm_rule_year_to, number = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && anyRule, onClick = {
                JmRulePlaylists.save(context, rule.copy(
                    title = title.trim(), folder = folder.trim(), genre = genre.trim(), artist = artist.trim(),
                    yearFrom = from.toIntOrNull(), yearTo = to.toIntOrNull(),
                ))
                onDone()
            }) { Text(stringResource(R.string.jm_rule_save)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(android.R.string.cancel)) } },
    )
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
    when {
        rule.yearFrom != null && rule.yearTo != null -> "${rule.yearFrom}–${rule.yearTo}"
        rule.yearFrom != null -> "${rule.yearFrom}+"
        rule.yearTo != null -> "≤${rule.yearTo}"
        else -> null
    },
).joinToString(" · ")
