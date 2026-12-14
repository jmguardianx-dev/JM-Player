package com.music.bitchord.jmplayer

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import com.music.bitchord.ui.navigation.AppDestination

/**
 * How the page moves on a switch between the Queues and Library tabs: the
 * two slide side by side, like pages of a pager, in the direction of the tab
 * (Library comes in from the right, Queues from the left), the same way a
 * swipe moves them.
 *
 * 1.4.1 swapped the page in one frame; 1.4.2 cross-faded both pages and
 * faded every theme colour, which left both pages half drawn over each other
 * with their colours shifting. Here nothing fades: the theme still changes
 * with the tab at once (see [JmTabs.register]), and each page stays whole
 * while it moves, so the dark Queues page carries its own backdrop in and out.
 */
object JmTabSlide {
    private const val MS = 320
    private val spec = tween<IntOffset>(MS, easing = FastOutSlowInEasing)

    /** [instant]: Library and its "Show all" grid, which share one page, still swap outright. */
    fun transition(instant: Boolean, from: AppDestination, to: AppDestination): ContentTransform {
        val a = (from as? AppDestination.Tab)?.index
        val b = (to as? AppDestination.Tab)?.index
        if (instant || a == null || b == null || a == b) return EnterTransition.None togetherWith ExitTransition.None
        val forward = b > a
        return slideInHorizontally(spec) { w -> if (forward) w else -w } togetherWith
            slideOutHorizontally(spec) { w -> if (forward) -w else w }
    }
}
