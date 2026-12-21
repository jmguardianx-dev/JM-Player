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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Host for JM Player's full-screen pages ([JmPage] and [JmToolScreen]).
 *
 * When opened from Library or Settings, pages mount inline in [Slot] *below*
 * the floating mini-player and bottom tabs (Queues / Library) so both stay
 * visible and interactive. When opened while Now Playing is raised (or nested
 * inside an already-open dialog such as Edit tags -> Find online), they open
 * in a full-screen [Dialog] so they always appear on top of Now Playing.
 */
object JmPages {
    private class Entry(
        val token: Any,
        val content: MutableState<@Composable () -> Unit>,
        var onClose: () -> Unit,
    )

    private val entries = mutableStateListOf<Entry>()

    /** Set by MainActivity whenever the Now Playing sheet is raised. */
    @Volatile
    var playerRaised: Boolean = false

    private var openDialogs: Int = 0

    /** True while at least one inline JM page is open. */
    val anyOpen: Boolean get() = entries.isNotEmpty()

    /** Bottom clearance for floating bars (inline mode only), nav bar, or open keyboard. */
    @Composable
    fun bottomInset(inDialog: Boolean = false): Dp {
        val density = LocalDensity.current
        val navBar = WindowInsets.navigationBars.getBottom(density)
        val ime = WindowInsets.ime.getBottom(density)
        val bars = if (inDialog) navBar else maxOf(JmTabs.barsHeightPx, navBar)
        return with(density) { maxOf(bars, ime).toDp() }
    }

    /**
     * Hosts [content] either in a full-screen [Dialog] (when Now Playing is up
     * or nested inside another dialog) or inline in [Slot] under the floating
     * mini-player and bottom tabs. Passes `inDialog` so callers can size bottom
     * clearance and handle system Back properly.
     */
    @Composable
    fun Host(
        onClose: () -> Unit,
        onDismiss: () -> Unit = onClose,
        content: @Composable (inDialog: Boolean) -> Unit,
    ) {
        val asDialog = remember { playerRaised || openDialogs > 0 }
        if (asDialog) {
            DisposableEffect(Unit) {
                openDialogs++
                onDispose { openDialogs = (openDialogs - 1).coerceAtLeast(0) }
            }
            Dialog(
                onDismissRequest = onDismiss,
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
            ) {
                content(true)
            }
            return
        }
        val token = remember { Any() }
        val latestClose = rememberUpdatedState(onClose)
        val contentState = remember { mutableStateOf<@Composable () -> Unit>({ content(false) }) }
        SideEffect {
            contentState.value = { content(false) }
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
