package com.music.bitchord.jmplayer

import android.content.Context
import android.os.Bundle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.ACTION_CLEAR_BOUNDED_CONTEXT
import com.music.bitchord.playback.QueueShuffle
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.toMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Musicolet-style saved queues (Phase 3). Each folder, album or playlist that
 * is played gets its own queue, up to [MAX_QUEUES]. Starting another one keeps
 * the old one, with its songs, order and position, so switching back resumes
 * where it left off.
 *
 * The queue playing now lives in the player, and BitChord already restores it
 * after a restart. This store keeps the others: the playing one is written
 * here only when another one takes its place.
 */
object JmSavedQueues {
    const val MAX_QUEUES = 20
    const val MIN_QUEUES = 2
    const val MAX_QUEUES_LIMIT = 50

    /** A queue's songs and where it stands, as the Queues tab reviews it. */
    data class Snapshot(val songs: List<Song>, val index: Int, val positionMs: Long)

    private lateinit var settings: android.content.SharedPreferences
    private val _maxQueues = MutableStateFlow(MAX_QUEUES)
    /** How many queues are kept (Queues tab setting). */
    val maxQueues: StateFlow<Int> = _maxQueues.asStateFlow()

    fun setMaxQueues(value: Int) {
        _maxQueues.value = value.coerceIn(MIN_QUEUES, MAX_QUEUES_LIMIT)
        if (::settings.isInitialized) settings.edit().putInt("max", _maxQueues.value).apply()
        _active.value?.let { keep -> update { evict(it, keep, _maxQueues.value) } }
    }

    @Serializable
    data class Info(
        val key: String,
        val title: String,
        val songCount: Int = 0,
        val currentTitle: String? = null,
        val updatedAt: Long = 0L,
    )

    @Serializable
    private data class Index(val active: String? = null, val queues: List<Info> = emptyList())

    @Serializable
    private data class Stored(val songs: List<StoredSong>, val index: Int, val positionMs: Long)

    private val json = Json { ignoreUnknownKeys = true }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private lateinit var dir: File

    private val _queues = MutableStateFlow<List<Info>>(emptyList())
    /** Saved queues, most recently used first. */
    val queues: StateFlow<List<Info>> = _queues.asStateFlow()

    private val _active = MutableStateFlow<String?>(null)
    /** Key of the queue in the player now. */
    val active: StateFlow<String?> = _active.asStateFlow()

    fun init(context: Context) {
        settings = context.getSharedPreferences("jm_queue_settings", Context.MODE_PRIVATE)
        _maxQueues.value = settings.getInt("max", MAX_QUEUES).coerceIn(MIN_QUEUES, MAX_QUEUES_LIMIT)
        dir = File(context.filesDir, "jm_queues").apply { mkdirs() }
        val index = runCatching { json.decodeFromString<Index>(File(dir, INDEX).readText()) }.getOrNull() ?: return
        _queues.value = index.queues
        _active.value = index.active
    }

    /** One queue per source: the same folder played again replaces its queue. */
    fun keyFor(source: QueueSource): String =
        "${source.type.name}:${source.id?.takeIf { it.isNotBlank() } ?: source.title}"

    /**
     * Called just before a new list starts playing: the queue playing now is
     * kept with its position, and the new one becomes the active queue.
     */
    fun beforeNewQueue(current: List<Song>, currentIndex: Int, positionMs: Long, source: QueueSource) {
        if (!JmOffline.ENABLED || !::dir.isInitialized) return
        val newKey = keyFor(source)
        val oldKey = _active.value
        val snapshot = current.toList()
        val title = source.title.ifBlank { source.type.name }
        _active.value = newKey
        update { list ->
            val kept = if (oldKey != null && oldKey != newKey && snapshot.isNotEmpty()) {
                list.map { if (it.key == oldKey) it.describe(snapshot, currentIndex) else it }
            } else list
            val entry = (kept.firstOrNull { it.key == newKey } ?: Info(newKey, title)).copy(title = title)
            evict(listOf(entry.copy(updatedAt = now())) + kept.filterNot { it.key == newKey }, newKey, _maxQueues.value)
        }
        if (oldKey != null && oldKey != newKey && snapshot.isNotEmpty()) {
            write(oldKey, snapshot, currentIndex, positionMs)
        }
        // The new queue's file is out of date from here on; it's rewritten when it's left.
        io.launch { lock.withLock { File(dir, fileName(newKey)).delete(); saveIndex() } }
    }

    /**
     * Switches the player to a saved queue: the playing one is kept with its
     * position first. Plays only if the player was playing.
     */
    suspend fun switchTo(
        key: String,
        controller: MediaController,
        current: List<Song>,
        startIndex: Int? = null,
        play: Boolean? = null,
        /** Where the queue being left is kept at; its place in the player when null. */
        leaveAt: Pair<Int, Long>? = null,
    ) {
        if (!::dir.isInitialized || key == _active.value) return
        val oldKey = _active.value
        val index = leaveAt?.first ?: controller.currentMediaItemIndex
        val position = leaveAt?.second ?: controller.currentPosition
        val wasPlaying = play ?: controller.isPlaying
        val stored = withContext(Dispatchers.IO) { read(key) } ?: return
        val target = if (startIndex != null && startIndex != stored.index) {
            stored.copy(index = startIndex.coerceIn(stored.songs.indices), positionMs = 0L)
        } else stored
        val songs = withContext(Dispatchers.Default) { target.songs.map { it.toSong() } }
        // The player gets the new queue first, and the store says it's playing
        // only after: the other order showed the old queue under the new
        // queue's title for a moment, then jumped (the jitter between queues).
        restore(controller, songs, target.index, target.positionMs, wasPlaying)
        _active.value = key
        update { list ->
            list.map {
                when (it.key) {
                    oldKey -> if (current.isNotEmpty()) it.describe(current, index) else it
                    key -> it.copy(updatedAt = now())
                    else -> it
                }
            }.sortedByDescending { it.updatedAt }
        }
        if (oldKey != null && current.isNotEmpty()) write(oldKey, current.toList(), index, position)
    }

    /** A saved queue's songs, for review. Null for the playing queue, which lives in the player. */
    suspend fun snapshot(key: String): Snapshot? = withContext(Dispatchers.IO) {
        lock.withLock { read(key) }?.let { stored -> Snapshot(stored.songs.map { it.toSong() }, stored.index, stored.positionMs) }
    }

    /** Saves an edited queue that isn't playing (reordered, songs removed or added). */
    fun saveEdited(key: String, songs: List<Song>, index: Int, positionMs: Long) {
        if (key == _active.value || songs.isEmpty()) return
        val safeIndex = index.coerceIn(songs.indices)
        update { list -> list.map { if (it.key == key) it.copy(songCount = songs.size, currentTitle = songs[safeIndex].title) else it } }
        write(key, songs.toList(), safeIndex, positionMs)
    }

    /**
     * Saved queues that aren't playing, after a file moved ([replacement]) or
     * was deleted (null): its rows point at the new file, or go.
     */
    suspend fun replaceSong(match: (Song) -> Boolean, replacement: Song?) {
        if (!::dir.isInitialized) return
        for (info in _queues.value) {
            if (info.key == _active.value) continue
            val stored = withContext(Dispatchers.IO) { lock.withLock { read(info.key) } } ?: continue
            val songs = stored.songs.map { it.toSong() }
            if (songs.none(match)) continue
            if (replacement != null) {
                val moved = songs.map { if (match(it)) replacement.copy(queueEntryId = it.queueEntryId, queueTier = it.queueTier) else it }
                saveEdited(info.key, moved, stored.index, stored.positionMs)
                continue
            }
            val kept = songs.filterNot(match)
            if (kept.isEmpty()) { remove(info.key); continue }
            val before = songs.take(stored.index).count(match)
            val currentGone = match(songs[stored.index.coerceIn(songs.indices)])
            saveEdited(info.key, kept, (stored.index - before).coerceIn(kept.indices), if (currentGone) 0L else stored.positionMs)
        }
    }

    /** Adds [song] to the end of a saved queue that isn't playing, unless it is already in it. */
    suspend fun append(key: String, song: Song) {
        val snap = snapshot(key) ?: return
        if (snap.songs.any { it.videoId == song.videoId }) return // already in that queue
        val entry = song.copy(queueEntryId = java.util.UUID.randomUUID().toString(), queueTier = QueueTier.CONTEXT)
        saveEdited(key, snap.songs + entry, snap.index, snap.positionMs)
    }

    /** Removes every queue but the one playing. */
    fun clearOthers() {
        val keep = _active.value
        update { list -> list.filter { it.key == keep } }
    }

    /** Removes a saved queue. The one playing now can't be removed. */
    fun remove(key: String) {
        if (key == _active.value) return
        update { list -> list.filterNot { it.key == key } }
        io.launch { lock.withLock { File(dir, fileName(key)).delete() } }
    }

    private suspend fun restore(controller: MediaController, songs: List<Song>, index: Int, positionMs: Long, play: Boolean) {
        if (songs.isEmpty()) return
        runCatching { controller.sendCustomCommand(SessionCommand(ACTION_CLEAR_BOUNDED_CONTEXT, Bundle.EMPTY), Bundle.EMPTY).await() }
        val items = withContext(Dispatchers.Default) {
            val withIds = songs.map { if (it.queueEntryId == null) it.copy(queueEntryId = java.util.UUID.randomUUID().toString()) else it }
            val context = withIds.filter { it.queueTier == QueueTier.CONTEXT }
            val canonical = context.mapIndexed { i, s -> s.queueEntryId!! to i }.toMap()
            QueueShuffle.setCanonicalContext(context.mapIndexed { i, s -> QueueShuffle.withQueueMetadata(s.toMediaItem(), newCanonicalIndex = i) })
            withIds.map { song ->
                val item = song.toMediaItem()
                canonical[song.queueEntryId]?.let { QueueShuffle.withQueueMetadata(item, newCanonicalIndex = it) } ?: item
            }
        }
        controller.setMediaItems(items, index.coerceIn(items.indices), positionMs.coerceAtLeast(0L))
        controller.prepare()
        if (play) controller.play()
    }

    private fun Info.describe(songs: List<Song>, index: Int) = copy(
        songCount = songs.size,
        currentTitle = songs.getOrNull(index)?.title,
        updatedAt = now(),
    )

    private fun update(change: (List<Info>) -> List<Info>) {
        _queues.value = change(_queues.value)
        io.launch { lock.withLock { saveIndex() } }
    }

    private fun write(key: String, songs: List<Song>, index: Int, positionMs: Long) {
        io.launch {
            lock.withLock {
                val stored = Stored(songs.map(StoredSong::from), index, positionMs)
                runCatching { atomicWrite(File(dir, fileName(key)), json.encodeToString(Stored.serializer(), stored)) }
            }
        }
    }

    private fun read(key: String): Stored? =
        runCatching { json.decodeFromString<Stored>(File(dir, fileName(key)).readText()) }.getOrNull()
            ?.takeIf { it.songs.isNotEmpty() }

    /** Must hold [lock]. Also drops files of queues no longer listed. */
    private fun saveIndex() {
        val index = Index(_active.value, _queues.value)
        runCatching { atomicWrite(File(dir, INDEX), json.encodeToString(Index.serializer(), index)) }
        val wanted = index.queues.mapTo(HashSet()) { fileName(it.key) } + INDEX
        dir.listFiles()?.forEach { if (it.name !in wanted) it.delete() }
    }

    private fun atomicWrite(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private fun now() = System.currentTimeMillis()

    /** Keeps at most [MAX_QUEUES], dropping the least recently used but never [keep]. */
    internal fun evict(list: List<Info>, keep: String, max: Int = MAX_QUEUES): List<Info> {
        val sorted = list.sortedByDescending { it.updatedAt }
        if (sorted.size <= max) return sorted
        val kept = sorted.filter { it.key == keep } + sorted.filterNot { it.key == keep }.take(max - 1)
        return kept.sortedByDescending { it.updatedAt }
    }

    internal fun fileName(key: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return digest.joinToString("") { "%02x".format(it) } + ".json"
    }

    private const val INDEX = "index.json"

    @Serializable
    private data class StoredSong(
        val id: String,
        val title: String,
        val artist: String,
        val artwork: String? = null,
        val duration: String? = null,
        val album: String? = null,
        val albumId: String? = null,
        val artistId: String? = null,
        val tier: String? = null,
        val entryId: String? = null,
        val local: String? = null,
        val path: String? = null,
        val track: Int? = null,
        val source: String? = null,
        val sourceType: String? = null,
        val sourceId: String? = null,
    ) {
        fun toSong() = Song(
            videoId = id,
            title = title,
            artist = artist,
            thumbnailUrl = artwork,
            durationText = duration,
            albumName = album,
            albumId = albumId,
            artistId = artistId,
            queueTier = tier?.let { runCatching { QueueTier.valueOf(it) }.getOrNull() } ?: QueueTier.CONTEXT,
            queueEntryId = entryId,
            localUri = local,
            localPath = path,
            trackNumber = track,
            playbackSource = source,
            playbackSourceType = sourceType?.let { runCatching { PlaybackSourceType.valueOf(it) }.getOrNull() },
            playbackSourceId = sourceId,
        )

        companion object {
            fun from(song: Song) = StoredSong(
                id = song.videoId,
                title = song.title,
                artist = song.artist,
                artwork = song.thumbnailUrl,
                duration = song.durationText,
                album = song.albumName,
                albumId = song.albumId,
                artistId = song.artistId,
                tier = song.queueTier.name,
                entryId = song.queueEntryId,
                local = song.localUri,
                path = song.localPath,
                track = song.trackNumber,
                source = song.playbackSource,
                sourceType = song.playbackSourceType?.name,
                sourceId = song.playbackSourceId,
            )
        }
    }
}
