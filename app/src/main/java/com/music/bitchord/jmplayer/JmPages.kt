package com.music.bitchord.jmplayer

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * Inline overlay host for JM Player's full-screen pages ([JmPage] and
 * [JmToolScreen]). Mounted inside MainActivity's root Box *below* the floating
 * mini-player and bottom tabs (Queues / Library), so both remain visible and
 * interactive on Library health, Duplicates, Motion art, Tag editor, and every
 * other JM Player page.
 */
object JmPages {
    private class Entry(
        val token: Any,
        val content: MutableState<@Composable () -> Unit>,
        var onClose: () -> Unit,
    )

    private val entries = mutableStateListOf<Entry>()

    /** True while at least one inline JM page is open. */
    val anyOpen: Boolean get() = entries.isNotEmpty()

    /** Bottom clearance for floating mini-player + bottom tabs, nav bar, or open keyboard (whichever is taller). */
    @Composable
    fun bottomInset(): Dp {
        val density = LocalDensity.current
        val navBar = WindowInsets.navigationBars.getBottom(density)
        val ime = WindowInsets.ime.getBottom(density)
        val bars = maxOf(JmTabs.barsHeightPx, navBar)
        return with(density) { maxOf(bars, ime).toDp() }
    }

    /** Registers [content] inline at the top of the page stack for the caller's lifecycle. */
    @Composable
    fun Host(onClose: () -> Unit, content: @Composable () -> Unit) {
        val token = remember { Any() }
        val latestClose = rememberUpdatedState(onClose)
        val contentState = remember { mutableStateOf(content) }
        SideEffect {
            contentState.value = content
            entries.firstOrNull { it.token === token }?.onClose = { latestClose.value() }
        }
        DisposableEffect(token) {
            val entry = Entry(token, contentState) { latestClose.value() }
            entries.add(entry)
            onDispose { entries.remove(entry) }
        }
    }

    /** Closes every open inline page (called when the listener taps Queues or Library on the bottom bar). */
    fun dismissAll() {
        val open = entries.toList()
        open.asReversed().forEach { runCatching { it.onClose() } }
    }

    /** Draws all open inline JM pages in stack order (mounted under the floating mini-player and tab bar). */
    @Composable
    fun Slot() {
        for (entry in entries) {
            key(entry.token) {
                entry.content.value()
            }
        }
    }
}
