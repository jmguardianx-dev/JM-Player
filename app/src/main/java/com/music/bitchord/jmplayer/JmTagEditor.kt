package com.music.bitchord.jmplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The fields the tag editor edits, by Vorbis comment name. */
internal object JmTagFields {
    /** [multi]: several values (genres), shown and typed with "; " between them, each written as its own tag. */
    data class Field(val key: String, val label: Int, val onlyOne: Boolean = false, val number: Boolean = false, val multi: Boolean = false)

    val all = listOf(
        Field("TITLE", R.string.jm_tag_title, onlyOne = true),
        Field("ARTIST", R.string.jm_tag_artist),
        Field("ALBUMARTIST", R.string.jm_tag_album_artist),
        Field("ALBUM", R.string.jm_tag_album),
        Field("GENRE", R.string.jm_tag_genre, multi = true),
        Field("DATE", R.string.jm_tag_year, number = true),
        Field("TRACKNUMBER", R.string.jm_tag_track, onlyOne = true, number = true),
        Field("DISCNUMBER", R.string.jm_tag_disc, number = true),
        Field("COMPOSER", R.string.jm_tag_composer),
        Field("LABEL", R.string.jm_tag_label),
        Field("ISRC", R.string.jm_tag_isrc, onlyOne = true),
    )

    /** What the field shows for a file: several genres joined with "; ". */
    fun read(f: Field, info: JmFlacTags.Info?): String? =
        if (f.multi) info?.all(f.key)?.joinToString("; ")?.ifEmpty { null } else info?.get(f.key)

    /** What is written for the text typed: several genres split at ";". */
    fun write(f: Field, text: String): String? =
        if (f.multi) JmFlacTags.multi(text.split(';')) else text.trim().ifBlank { null }

    /** The value every song shares, or null when they differ ("keep each song's own"). */
    fun common(values: List<String?>): String? = values.map { it.orEmpty() }.distinct().singleOrNull()
}

/** "W × H" of a picture; the size is read from the image itself when the tag's own fields are 0 (common). */
private fun sizeOf(pic: JmFlacTags.Picture): String {
    if (pic.width > 0 && pic.height > 0) return "${pic.width} × ${pic.height}"
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeByteArray(pic.data, 0, pic.data.size, b) }
    return if (b.outWidth > 0 && b.outHeight > 0) "${b.outWidth} × ${b.outHeight}" else ""
}

private fun decodeSmall(bytes: ByteArray, px: Int = 1000): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

/** Tag editor for one song or many; each change is written into the FLAC files. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JmTagEditor(songs: List<Song>, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var paths by remember { mutableStateOf<List<String>?>(null) }
    var skipped by remember { mutableStateOf(0) }
    val values = remember { mutableStateMapOf<String, String>() }
    val mixed = remember { mutableStateMapOf<String, Boolean>() }
    val touched = remember { mutableStateMapOf<String, Boolean>() }
    var currentCover by remember { mutableStateOf<Bitmap?>(null) }
    var coverText by remember { mutableStateOf<String?>(null) }
    var newCover by remember { mutableStateOf<JmFlacTags.Picture?>(null) }
    var newCoverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var removeCover by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val many = songs.size > 1
    // The lyrics in the file, for one song: editable as text at the end of the fields.
    var lyrics by remember { mutableStateOf("") }
    var lyricsTouched by remember { mutableStateOf(false) }
    var hadWords by remember { mutableStateOf(false) }
    // Fill from Apple Music: each file's tags as read, and (several songs) what was found per song for its empty fields.
    var fileInfos by remember { mutableStateOf<Map<String, JmFlacTags.Info?>>(emptyMap()) }
    var fills by remember { mutableStateOf<Map<String, Map<String, String>>>(emptyMap()) }
    var filling by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    LaunchedEffect(songs) {
        withContext(Dispatchers.IO) {
            val flacs = songs.mapNotNull { s -> s.localPath?.takeIf { JmFlacTags.canWrite(File(it)) } }
            skipped = songs.size - flacs.size
            val infos = flacs.map { JmFlacTags.info(File(it)) }
            for (f in JmTagFields.all) {
                val common = JmTagFields.common(infos.map { JmTagFields.read(f, it) })
                values[f.key] = common.orEmpty()
                mixed[f.key] = common == null
            }
            if (!many) infos.firstOrNull()?.let { info ->
                val words = info.get(com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD)
                hadWords = words != null
                lyrics = (info.get("LYRICS") ?: info.get("UNSYNCEDLYRICS") ?: words).orEmpty()
            }
            val firstCover = flacs.firstOrNull()?.let { JmFlacTags.read(File(it))?.cover }
            currentCover = firstCover?.let { decodeSmall(it.data) }
            coverText = firstCover?.let(::sizeOf)
            fileInfos = flacs.zip(infos).toMap()
            paths = flacs
        }
    }

    /**
     * Looks each song up in Apple Music and fills its empty fields (genre, year,
     * track and disc number, composer, label, ISRC). One song: the fields are
     * filled in the form to check before Save. Several: each song's own values
     * are kept and written on Save into the fields that file has empty.
     */
    fun fill() {
        val list = paths ?: return
        if (!JmOnline.allowed()) { Toast.makeText(context, R.string.jm_tag_fill_offline, Toast.LENGTH_LONG).show(); return }
        scope.launch {
            val found = LinkedHashMap<String, Map<String, String>>()
            list.forEachIndexed { i, path ->
                filling = i to list.size
                val info = fileInfos[path]
                val song = songs.firstOrNull { it.localPath == path }
                val title = info?.get("TITLE") ?: song?.title.orEmpty()
                val artist = info?.get("ARTIST") ?: song?.artist.orEmpty()
                val album = info?.get("ALBUM") ?: song?.albumName
                val d = withContext(Dispatchers.IO) { runCatching { JmGenreFetch.details(title, artist, album, info?.get("ISRC")) }.getOrNull() }
                val empty = d?.fields?.filterKeys { key -> JmTagFields.all.firstOrNull { it.key == key }?.let { JmTagFields.read(it, info) } == null }
                if (!empty.isNullOrEmpty()) found[path] = empty
            }
            filling = null
            if (!many) {
                val got = found.values.firstOrNull().orEmpty().filterKeys { values[it].isNullOrBlank() }
                got.forEach { (k, v) -> values[k] = v.replace(JmFlacTags.MULTI, "; "); touched[k] = true }
                Toast.makeText(context,
                    if (got.isEmpty()) context.getString(R.string.jm_tag_fill_none)
                    else context.resources.getQuantityString(R.plurals.jm_tag_fill_one, got.size, got.size),
                    Toast.LENGTH_LONG).show()
            } else {
                fills = found
                Toast.makeText(context,
                    if (found.isEmpty()) context.getString(R.string.jm_tag_fill_none)
                    else context.resources.getQuantityString(R.plurals.jm_tag_fill_many, found.size, found.size, list.size),
                    Toast.LENGTH_LONG).show()
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val pic = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.let(JmCoverFetch::picture)
            }
            if (pic == null) Toast.makeText(context, R.string.jm_tag_cover_bad, Toast.LENGTH_SHORT).show()
            else { newCover = pic; newCoverBitmap = decodeSmall(pic.data); removeCover = false }
        }
    }

    fun edit(): JmFlacTags.Edit = JmFlacTags.Edit(
        set = JmTagFields.all.filter { touched[it.key] == true }.associate { it.key to JmTagFields.write(it, values[it.key].orEmpty()) } +
            // Edited lyrics replace the file's (LYRICS and UNSYNCEDLYRICS); word timing no longer matches them, so it goes. Empty removes them.
            (if (!many && lyricsTouched) JmFlacTags.lyricsFields(lyrics.trim().ifBlank { null }, null) else emptyMap()),
        cover = newCover,
        removeCover = removeCover,
    )

    fun save() {
        val list = paths ?: return
        val e = edit()
        if (e.set.isEmpty() && e.cover == null && !e.removeCover && fills.isEmpty()) { onDone(); return }
        if (!JmTools.canWrite()) return
        scope.launch {
            val tally = IntArray(JmTagWriter.Outcome.entries.size)
            // A new cover for one song also goes to the album's other songs whose cover is missing or smaller.
            val cover = e.cover
            val albumMates = if (list.size == 1 && cover != null) withContext(Dispatchers.IO) {
                JmAlbumCover.siblings(list.first(), JmAlbumCover.pixels(cover), JmLibraryScan.items.value.orEmpty())
            } else emptyList()
            val total = list.size + albumMates.size
            list.forEachIndexed { i, path ->
                progress = i to total
                // Several songs: each also gets what Fill from Apple Music found for its own empty fields (what you typed wins).
                val own = fills[path].orEmpty().filterKeys { it !in e.set }
                val edit = if (own.isEmpty()) e else JmFlacTags.Edit(set = e.set + own, cover = e.cover, removeCover = e.removeCover)
                tally[JmTagWriter.write(context.applicationContext, path, edit).ordinal]++
            }
            var mates = 0
            albumMates.forEachIndexed { i, path ->
                progress = list.size + i to total
                val out = JmTagWriter.write(context.applicationContext, path, JmFlacTags.Edit(cover = cover))
                if (out == JmTagWriter.Outcome.SAVED || out == JmTagWriter.Outcome.LATER) mates++
            }
            progress = null
            if (list.size == 1) {
                JmTools.toast(context, JmTagWriter.Outcome.entries[tally.indexOfFirst { it > 0 }])
                if (mates > 0) android.widget.Toast.makeText(context,
                    context.resources.getQuantityString(R.plurals.jm_tag_cover_album_too, mates, mates), android.widget.Toast.LENGTH_LONG).show()
            } else report(context, tally)
            onDone()
        }
    }

    val title = if (many) stringResource(R.string.jm_tags_edit_many, songs.size) else stringResource(R.string.jm_tags_edit)
    JmToolScreen(title, onDone, actions = {
        TextButton(enabled = paths?.isNotEmpty() == true && progress == null, onClick = { if (many) confirm = true else save() }) {
            Text(stringResource(R.string.jm_tools_save))
        }
    }) {
        progress?.let { (done, total) -> LinearProgressIndicator(progress = { done / total.toFloat() }, modifier = Modifier.fillMaxWidth()) }
        if (paths == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@JmToolScreen }
        if (paths?.isEmpty() == true) {
            Text(stringResource(R.string.jm_tools_not_flac), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
            return@JmToolScreen
        }
        // Cover, fixed at the top and big; only the fields below it scroll.
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (skipped > 0) {
                Text(stringResource(R.string.jm_tag_skipped, skipped), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!many) {
                Text(songs.first().localPath?.substringAfterLast('/').orEmpty(), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
            }
            val shown = if (removeCover) null else newCoverBitmap ?: currentCover
            Surface(Modifier.padding(top = 4.dp).size(300.dp).clip(RoundedCornerShape(12.dp)), color = MaterialTheme.colorScheme.surfaceVariant) {
                Box(contentAlignment = Alignment.Center) {
                    if (shown != null) Image(shown.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    else Text(stringResource(R.string.jm_tag_no_cover), style = MaterialTheme.typography.bodySmall)
                }
            }
            val size = when {
                removeCover -> stringResource(R.string.jm_tag_cover_removed)
                newCover != null -> listOf(sizeOf(newCover!!), stringResource(R.string.jm_tag_cover_new)).filter { it.isNotEmpty() }.joinToString(" · ")
                else -> coverText.orEmpty()
            }
            if (size.isNotEmpty()) Text(size, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
            // One song with a new cover: say how many of its album's songs get it too (missing or smaller cover).
            val mateCount by produceState(0, newCover, paths) {
                val c = newCover
                val p = paths?.singleOrNull()
                value = if (many || c == null || p == null) 0 else withContext(Dispatchers.IO) {
                    JmAlbumCover.siblings(p, JmAlbumCover.pixels(c), JmLibraryScan.items.value.orEmpty()).size
                }
            }
            if (mateCount > 0) Text(pluralStringResource(R.plurals.jm_tag_cover_album_also, mateCount, mateCount),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
            FlowRow(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                OutlinedButton(onClick = { picker.launch("image/*") }) { Text(stringResource(R.string.jm_tag_cover_pick)) }
                // Opens the cover picker: every match to look through, nothing applied until one is chosen.
                OutlinedButton(onClick = { finding = true }) { Text(stringResource(R.string.jm_tag_cover_find)) }
                // Every empty field (genre, year, track and disc number, composer, label, ISRC) from Apple Music.
                OutlinedButton(enabled = filling == null, onClick = { fill() }) {
                    Text(filling?.let { stringResource(R.string.jm_tag_filling, it.first + 1, it.second) } ?: stringResource(R.string.jm_tag_fill))
                }
                if (currentCover != null || newCover != null) {
                    TextButton(onClick = { removeCover = true; newCover = null; newCoverBitmap = null }) {
                        Text(stringResource(R.string.jm_tag_cover_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (finding) {
            val s = songs.first()
            val artist = values["ALBUMARTIST"].orEmpty().ifBlank { values["ARTIST"].orEmpty() }.ifBlank { s.artist }
            val album = values["ALBUM"].orEmpty().ifBlank { s.albumName.orEmpty() }.takeUnless { JmLibraryScan.unknown(it) }
            JmCoverPicker(
                query = listOf(artist, album ?: values["TITLE"].orEmpty().ifBlank { s.title }).filter { it.isNotBlank() }.joinToString(" "),
                artist = artist,
                onPick = { pic -> newCover = pic; newCoverBitmap = decodeSmall(pic.data); removeCover = false },
                onDone = { finding = false },
            )
        }
        HorizontalDivider()
        // Fields scroll on their own below the cover.
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            for (f in JmTagFields.all) {
                if (many && f.onlyOne) continue
                OutlinedTextField(
                    value = values[f.key].orEmpty(),
                    onValueChange = { values[f.key] = it; touched[f.key] = true },
                    label = { Text(stringResource(f.label)) },
                    supportingText = if (f.multi) ({ Text(stringResource(R.string.jm_tag_genre_many)) }) else null,
                    placeholder = if (mixed[f.key] == true && touched[f.key] != true) ({ Text(stringResource(R.string.jm_tag_mixed)) }) else null,
                    singleLine = true,
                    keyboardOptions = if (f.number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
            }
            if (!many) {
                OutlinedTextField(
                    value = lyrics,
                    onValueChange = { lyrics = it; lyricsTouched = true },
                    label = { Text(stringResource(R.string.jm_tag_lyrics)) },
                    placeholder = { Text(stringResource(R.string.jm_tag_lyrics_hint)) },
                    minLines = 6,
                    maxLines = 18,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
                if (hadWords) Text(stringResource(R.string.jm_tag_lyrics_words), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.jm_tag_writes_file), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        }
    }

    if (confirm) {
        val e = edit()
        val lines = buildList {
            JmTagFields.all.filter { it.key in e.set }.forEach { f ->
                add(stringResource(f.label) + ": " + (e.set[f.key]?.replace(JmFlacTags.MULTI, "; ") ?: stringResource(R.string.jm_tag_cleared)))
            }
            if (e.cover != null) add(stringResource(R.string.jm_tag_cover_new))
            if (e.removeCover) add(stringResource(R.string.jm_tag_cover_removed))
        }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.jm_tag_confirm_title, paths?.size ?: 0)) },
            text = { Text(if (lines.isEmpty()) stringResource(R.string.jm_tag_nothing) else lines.joinToString("\n")) },
            confirmButton = { TextButton(onClick = { confirm = false; save() }) { Text(stringResource(R.string.jm_tools_save)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.jm_cancel)) } },
        )
    }
}
