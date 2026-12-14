package com.music.bitchord.jmplayer

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Smooths the switch between the Queues tab (drawn dark over the artwork
 * backdrop) and the Library tab. Before 1.4.2 the page swapped in one frame
 * and every theme colour flipped with it, so the whole app seemed to jump.
 *
 * Both now move together over [MS]: the theme's colours fade from one scheme
 * to the other, and the new page fades in (with a slight settle in scale)
 * while the old one fades out a little faster, so the two never sit at half
 * strength on top of each other for long.
 */
object JmThemeFade {
    const val MS = 340
    private const val OUT_MS = 200

    private val colourSpec: AnimationSpec<Color> = tween(MS, easing = FastOutSlowInEasing)

    /**
     * The page transition for a swap between two tabs. [instant] keeps
     * BitChord's outright swap (Library and its "Show all" grid, which share
     * one background).
     */
    fun tabSwap(instant: Boolean): ContentTransform = if (instant) {
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        (fadeIn(tween(MS, easing = LinearOutSlowInEasing)) +
            scaleIn(tween(MS, easing = FastOutSlowInEasing), initialScale = 0.985f)) togetherWith
            fadeOut(tween(OUT_MS, easing = FastOutSlowInEasing))
    }

    /** [target] with every colour fading to its new value instead of jumping. */
    @Composable
    fun scheme(target: ColorScheme): ColorScheme {
        @Composable fun Color.fade(): Color = animateColorAsState(this, colourSpec, label = "theme").value
        return target.copy(
            primary = target.primary.fade(),
            onPrimary = target.onPrimary.fade(),
            primaryContainer = target.primaryContainer.fade(),
            onPrimaryContainer = target.onPrimaryContainer.fade(),
            inversePrimary = target.inversePrimary.fade(),
            secondary = target.secondary.fade(),
            onSecondary = target.onSecondary.fade(),
            secondaryContainer = target.secondaryContainer.fade(),
            onSecondaryContainer = target.onSecondaryContainer.fade(),
            tertiary = target.tertiary.fade(),
            onTertiary = target.onTertiary.fade(),
            tertiaryContainer = target.tertiaryContainer.fade(),
            onTertiaryContainer = target.onTertiaryContainer.fade(),
            background = target.background.fade(),
            onBackground = target.onBackground.fade(),
            surface = target.surface.fade(),
            onSurface = target.onSurface.fade(),
            surfaceVariant = target.surfaceVariant.fade(),
            onSurfaceVariant = target.onSurfaceVariant.fade(),
            surfaceTint = target.surfaceTint.fade(),
            inverseSurface = target.inverseSurface.fade(),
            inverseOnSurface = target.inverseOnSurface.fade(),
            error = target.error.fade(),
            onError = target.onError.fade(),
            errorContainer = target.errorContainer.fade(),
            onErrorContainer = target.onErrorContainer.fade(),
            outline = target.outline.fade(),
            outlineVariant = target.outlineVariant.fade(),
            scrim = target.scrim.fade(),
            surfaceBright = target.surfaceBright.fade(),
            surfaceDim = target.surfaceDim.fade(),
            surfaceContainer = target.surfaceContainer.fade(),
            surfaceContainerHigh = target.surfaceContainerHigh.fade(),
            surfaceContainerHighest = target.surfaceContainerHighest.fade(),
            surfaceContainerLow = target.surfaceContainerLow.fade(),
            surfaceContainerLowest = target.surfaceContainerLowest.fade(),
        )
    }
}
