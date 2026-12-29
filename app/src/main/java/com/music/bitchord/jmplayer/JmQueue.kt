package com.music.bitchord.jmplayer

import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.ACTION_QUEUE_MOVE_TO_USER
import com.music.bitchord.playback.BoundedQueuePlanner
import com.music.bitchord.playback.EXTRA_QUEUE_MOVE_ENTRY
import com.music.bitchord.playback.EXTRA_QUEUE_MOVE_INDEX
import com.music.bitchord.playback.EXTRA_QUEUE_MOVE_MEDIA
import com.music.bitchord.playback.toSong
import com.music.bitchord.ui.player.QueueBulkAction
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Full-length queues (Phase 3). BitChord keeps 25 songs behind and 25 ahead in
 * the player; JM Player keeps the whole folder, album or playlist, as Musicolet
 * does. The hooks that lift the window read [JmOffline.ENABLED]; this holds the
 * small helpers they share.
 */
/** The JM rows of BitChord's song menu; null hides a row. */
class JmMenuActions(
    val moveToNext: (() -> Unit)?,
    val moveToEnd: (() -> Unit)?,
    val saveQueue: (() -> Unit)?,
    val openQueues: (() -> Unit)?,
    val abRepeat: (() -> Unit)? = null,
    val files: JmFileMenu? = null,
    /** Remove this row from its queue (Queues tab). */
    val removeFromQueue: (() -> Unit)? = null,
    /** Pause once this song has played (it must be in the playing queue, now or ahead). */
    val stopAfter: (() -> Unit)? = null,
    /** Add the song to the playing queue or a saved one. */
    val addToQueue: (() -> Unit)? = null,
    /** Take the song out of one of the phone's playlists that holds it (2.0). */
    val removeFromPlaylist: (() -> Unit)? = null,
)

/** A row of a queue in the Queues tab, whose menu was just asked for. */
class JmTabRow(
    val song: Song,
    val index: Int,
    val playing: Boolean,
    /** The moves, for the playing queue only. */
    val moveToNext: () -> Unit,
    val moveToEnd: () -> Unit,
    val remove: () -> Unit,
)

object JmQueue {
    private val main = MainScope()

    /** Queue row the song menu was opened on. */
    var menuIndex: Int = -1

    /** Queues tab row the song menu was opened on; matched by identity. */
    var tabRow: JmTabRow? = null

    /** Whether the queue switcher sheet is open. */
    val switcherOpen = MutableStateFlow(false)

    /**
     * The JM rows for a song menu. Every song gets Stop after this song (when
     * it is in the playing queue), Add to a queue and, for a device file, the
     * file rows. Queue rows add their moves; the player's menu adds Queues,
     * Save queue as playlist and A-B repeat. Built here so BitChord's main
     * screen function stays small.
     */
    fun menuActions(
        controller: MediaController?,
        song: Song,
        fromQueue: Boolean,
        fromPlayer: Boolean,
        queue: List<Song>,
        bulkAction: suspend (List<Song>, QueueBulkAction) -> Boolean,
        /** The row's own song; [song] can be a copy with its album and artist filled in (YouTube songs). */
        held: Song,
        close: () -> Unit,
    ): JmMenuActions? {
        if (!JmOffline.ENABLED) return null
        val index = menuIndex
        val files = if (JmFiles.isFile(song)) JmFileMenu(song, close) else null
        val tab = tabRow?.takeIf { it.song === held && !fromPlayer }
        val queueIndex = when {
            fromQueue -> index
            tab != null -> if (tab.playing) tab.index else -1
            else -> controller?.let { c ->
                val current = c.currentMediaItemIndex
                (current until c.mediaItemCount).firstOrNull { JmFiles.same(c.getMediaItemAt(it).toSong(), song) }
            } ?: -1
        }
        val stopAfter = controller?.let { c ->
            val current = c.currentMediaItemIndex
            if (queueIndex >= current && queueIndex >= 0) ({ JmSleep.startSongs(queueIndex - current + 1); close() }) else null
        }
        val addToQueue = { close(); JmQueueTarget.pick(song) }
        val removeFromPlaylist = if (JmPlaylistRemove.holding(song).isEmpty()) null else ({ close(); JmPlaylistRemove.pick(song) })
        return when {
            tab != null -> JmMenuActions(
                // A saved queue's row keeps Play next and Add to queue, for the playing queue;
                // both pairs together read as the same thing twice.
                moveToNext = if (tab.playing) ({ tab.moveToNext(); close() }) else null,
                moveToEnd = if (tab.playing) ({ tab.moveToEnd(); close() }) else null,
                saveQueue = null,
                openQueues = null,
                files = files,
                removeFromQueue = { tab.remove(); close() },
                stopAfter = stopAfter,
                addToQueue = addToQueue,
                removeFromPlaylist = removeFromPlaylist,
            )
            fromQueue -> JmMenuActions(
                moveToNext = { controller?.let { moveToNext(it, index, song) }; close() },
                moveToEnd = { controller?.let { moveToEnd(it, index, song) }; close() },
                saveQueue = null,
                openQueues = null,
                files = files,
                stopAfter = stopAfter,
                addToQueue = addToQueue,
                removeFromPlaylist = removeFromPlaylist,
            )
            fromPlayer -> JmMenuActions(
                moveToNext = null,
                moveToEnd = null,
                saveQueue = if (queue.isEmpty()) null else ({
                    close()
                    main.launch { bulkAction(queue, QueueBulkAction.PLAYLIST) }
                }),
                openQueues = { close(); switcherOpen.value = true },
                abRepeat = {
                    controller?.let { JmLoop.abPress(it.currentPosition, it.currentMediaItem?.mediaId) }
                    close()
                },
                files = files,
                stopAfter = stopAfter,
                addToQueue = addToQueue,
                removeFromPlaylist = removeFromPlaylist,
            )
            else -> JmMenuActions(null, null, null, null, files = files, stopAfter = stopAfter, addToQueue = addToQueue, removeFromPlaylist = removeFromPlaylist)
        }
    }

    /** How many songs a cold-start queue (headset play with nothing queued) may hold. */
    fun physicalLimit(): Int =
        if (JmOffline.ENABLED) Int.MAX_VALUE else BoundedQueuePlanner.MAX_PHYSICAL_CONTEXT

    private val writer = Executors.newSingleThreadExecutor { r ->
        Thread(r, "jm-queue-save").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }
    private val generation = AtomicLong()

    /** Queues longer than this are saved off the main thread. */
    internal const val BACKGROUND_SAVE_FROM = 100

    /**
     * Saves a long queue on a background thread. Every queue edit asks for a
     * save; only the latest one is written, so dragging a row in a 900-song
     * queue doesn't encode the queue once per step. Returns false when the
     * caller should save as usual.
     */
    fun saveInBackground(songs: List<Song>, index: Int, save: (List<Song>, Int) -> Unit): Boolean {
        if (!JmOffline.ENABLED || songs.size < BACKGROUND_SAVE_FROM) {
            generation.incrementAndGet()
            return false
        }
        val mine = generation.incrementAndGet()
        val copy = songs.toList()
        writer.execute {
            if (generation.get() == mine) runCatching { save(copy, index) }
        }
        return true
    }

    /** Extra on BitChord's move-to-queue command: true for play next, false for the end of Next in queue. */
    const val EXTRA_MOVE_NEXT = "jm.queueMove.next"

    /** Queue menu: this row plays next. Uses BitChord's own move, so it joins Next in queue. */
    fun moveToNext(controller: MediaController, index: Int, song: Song) {
        sendMove(controller, index, song, next = true)
    }

    /**
     * Queue menu: this row goes to the end. A row of the album or folder goes
     * to the very end of the queue; a row in Next in queue goes to the end of
     * that section, which is where its section ends.
     */
    fun moveToEnd(controller: MediaController, index: Int, song: Song) {
        val count = controller.mediaItemCount
        if (index !in 0 until count || index == controller.currentMediaItemIndex) return
        if (song.queueTier == QueueTier.USER_QUEUE) {
            sendMove(controller, index, song, next = false)
        } else if (index != count - 1) {
            controller.moveMediaItem(index, count - 1)
        }
    }

    private fun sendMove(controller: MediaController, index: Int, song: Song, next: Boolean) {
        if (index !in 0 until controller.mediaItemCount) return
        val args = bundleOf(
            EXTRA_QUEUE_MOVE_INDEX to index,
            EXTRA_QUEUE_MOVE_ENTRY to song.queueEntryId,
            EXTRA_QUEUE_MOVE_MEDIA to song.videoId,
            EXTRA_MOVE_NEXT to next,
        )
        runCatching { controller.sendCustomCommand(SessionCommand(ACTION_QUEUE_MOVE_TO_USER, Bundle.EMPTY), args) }
    }
}
