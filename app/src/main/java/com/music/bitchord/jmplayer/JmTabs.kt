package com.music.bitchord.jmplayer

import android.content.Context
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.jmplayer.LocalJmPlayerBottomInset
import com.music.bitchord.ui.components.BottomTab
import com.music.bitchord.ui.icons.BitChordIcons
import kotlin.math.abs

/**
 * JM Player's main tabs: Queues and Library. Library is the Local Music page
 * held open as the tab's root (folders, songs, artists, albums and playlists,
 * with Replay at its head); BitChord's own Library page is no longer a tab.
 * Search has no tab; it opens from a button on Library.
 *
 * The player is BitChord's own sheet, raised from the mini player. The app
 * opens with it up when there is a queue to resume, so a swipe down shows
 * Queues under it. Swiping left or right on a tab page changes tab.
 */
object JmTabs {
    /**
     * True while the Queues tab is the page on screen. It is drawn over the
     * player's dark artwork wash in light text, so the app takes its dark
     * colours there (title, fades, status bar, menus), as the player does.
     * Read where the theme is chosen in MainActivity.
     */
    var queuesOnTop by mutableStateOf(false)
        private set

    /** Called from BitChordApp with whether the Queues tab is the page on screen. */
    @Composable
    fun queuesShown(onTop: Boolean) {
        SideEffect { queuesOnTop = onTop }
    }

    /** No longer a tab: the player is the sheet over the mini player. Never selected. */
    const val PLAYING = -5
    const val QUEUES = 0
    /** The Library tab: the Local Music page as its root, see [JmHome]. */
    const val LIBRARY = 1
    /** BitChord's own Library page, no longer reachable as a tab. */
    const val OLD_LIBRARY = 3
    /** Search is shown as a page of its own, with no tab lit. */
    const val SEARCH = -4
    private const val LAST = LIBRARY

    /** The tab handler BitChordApp builds; swipes go through it too. */
    private var select: ((Int) -> Unit)? = null

    /** The last real tab shown: Search keeps it lit. */
    private var lastTab = LIBRARY

    /** Height of the floating bars at the foot of the screen, in pixels. */
    var barsHeightPx by mutableIntStateOf(0)

    fun bottomTabs(context: Context): List<BottomTab> = listOf(
        BottomTab(context.getString(R.string.jm_tab_queues), BitChordIcons.Queue),
        BottomTab(context.getString(R.string.library), BitChordIcons.TabLibrary),
    )

    /**
     * With a queue to resume, the app opens on Queues (the mini player at the
     * foot opens the player); else on Library.
     */
    fun initialTab(context: Context): Int {
        if (!JmOffline.ENABLED) return LIBRARY
        val prefs = context.getSharedPreferences("bitchord_last_played", Context.MODE_PRIVATE)
        if (!prefs.contains("queue")) return LIBRARY
        // From 1.4.0 the player sheet is not raised at start: it jumped up while the app was
        // still opening. The Queues tab shows, and the mini player opens the player.
        return QUEUES
    }

    /** Whether a tab's own page is showing, not a page pushed over it. */
    private var onTabPage = true

    /** Keeps BitChordApp's tab handler for swipes, and hands it back. */
    fun register(tabPage: Boolean, handler: (Int) -> Unit): (Int) -> Unit {
        onTabPage = tabPage
        // The theme flips with the Queues tab. Set it with the tab, not a frame later from
        // queuesShown's SideEffect: that drew one frame of the new page in the old colours,
        // then recoloured the whole app, which is the jitter on a tab switch.
        val wrapped: (Int) -> Unit = { index -> JmPages.dismissAll(); queuesOnTop = index == QUEUES; handler(index) }
        select = wrapped
        return wrapped
    }

    /** The mini player's song: none on the Playing tab, where the player itself shows. */
    fun mini(song: Song?, playingTab: Boolean): Song? = song.takeUnless { playingTab }

    /** Takes a bar out of layout, drawing and touch while [gone]. */
    fun gone(gone: Boolean): Modifier = if (!gone) Modifier else Modifier.layout { measurable, constraints ->
        measurable.measure(constraints)
        layout(0, 0) {}
    }

    /**
     * The top fade and blur: gone on the Playing tab, and on the Queues tab,
     * whose header sits in the bar's row and whose list starts below it.
     */
    fun fadeGone(playingTab: Boolean): Modifier = gone(playingTab || queuesOnTop)

    /**
     * The top bar: gone on the Playing tab, and swipeable like the page under
     * it. Not on the Queues tab: its header (the queue picker) sits in the
     * bar's row, and the bar's swipe handler took the taps meant for it.
     */
    fun topBar(gone: Boolean): Modifier = when {
        gone -> gone(true)
        queuesOnTop -> Modifier
        else -> swipe
    }

    /** Switches to [tab] the way a tab tap does. */
    fun show(tab: Int) { select?.invoke(tab) }

    /** The tab the bar lights: Search, which has none, keeps the one it came from. */
    fun lit(selected: Int): Int {
        if (selected in 0..LAST) lastTab = selected
        return lastTab
    }

    /** The bar title for a tab page. */
    fun title(tabs: List<BottomTab>, selected: Int, context: Context): String =
        tabs.getOrNull(selected)?.label ?: context.getString(R.string.search)

    /**
     * Swipe left or right across a tab page for the next or previous tab.
     * Rows that scroll sideways keep their own drags, and pages pushed over a
     * tab are left alone.
     */
    val swipe: Modifier = Modifier.pointerInput(Unit) {
        val threshold = 72.dp.toPx()
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragCancel = { total = 0f },
            onHorizontalDrag = { _, dx -> total += dx },
            onDragEnd = {
                if (abs(total) >= threshold && onTabPage) {
                    val next = (lastTab + if (total < 0) 1 else -1)
                    if (next in 0..LAST) select?.invoke(next)
                }
                total = 0f
            },
        )
    }
}

/**
 * The Playing tab: BitChord's player for the song playing or last played,
 * kept clear of the tab bar. With nothing ever played, a short note pointing
 * to Library.
 */
@Composable
internal fun JmPlayingTab(song: Song?, player: @Composable (Song) -> Unit) {
    if (song == null) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.jm_nothing_playing),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = { JmTabs.show(JmTabs.LIBRARY) }) {
                Text(stringResource(R.string.library))
            }
        }
        return
    }
    val density = LocalDensity.current
    val navBar = WindowInsets.navigationBars.getBottom(density)
    val inset = with(density) { (JmTabs.barsHeightPx - navBar).coerceAtLeast(0).toDp() }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalJmPlayerBottomInset provides inset) { player(song) }
    }
}
