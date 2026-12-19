package com.music.bitchord.jmplayer

import android.os.Bundle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import kotlinx.coroutines.launch

/**
 * A short logo beat when JM Player starts fresh (a new process, not restored
 * from the background or recents), about 0.6 s in all. The app builds
 * underneath meanwhile and takes touches through it, so nothing waits for it.
 *
 * One moving part, the logo (after Emil Kowalski's choreography rules: one
 * lead, nothing else moves):
 * 1. Anticipation: it dips to 94 % (110 ms, strong ease-in-out), like a
 *    breath before the beat.
 * 2. The beat: a spring back up with a little bounce (about 0.3 s), the one
 *    playful moment.
 * 3. Hand-off: the black fades away while the logo grows to 110 % (200 ms,
 *    strong ease-out); the exit is quicker than the entrance.
 * With animations off in Android's settings it only fades.
 *
 * The logo is drawn as Android 12's own launch screen draws the icon (160 dp
 * circle, the icon's foreground at 240 dp), so it carries straight on from it.
 */
object JmSplash {
    /** Set once per process: only the first window of a fresh start shows it. */
    private var decided = false
    private var show by mutableStateOf(false)

    /** From the activity's onCreate: a fresh start has no saved state and is the process's first. */
    fun onCreate(savedInstanceState: Bundle?) {
        if (decided) return
        decided = true
        show = savedInstanceState == null
    }

    /** Strong curves; Compose's built-in ones are too soft for this. */
    private val EASE_OUT = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    private val EASE_IN_OUT = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

    @Composable
    fun Overlay() {
        if (!show) return
        val beat = remember { Animatable(1f) }
        val fade = remember { Animatable(1f) }
        val context = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(Unit) {
            val motion = android.provider.Settings.Global.getFloat(
                context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            ) > 0f
            if (motion) {
                beat.animateTo(0.94f, tween(110, easing = EASE_IN_OUT))
                beat.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 380f))
                launch { beat.animateTo(1.1f, tween(200, easing = EASE_OUT)) }
            }
            fade.animateTo(0f, tween(200, easing = EASE_OUT))
            show = false
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(160.dp)
                    .graphicsLayer { scaleX = beat.value; scaleY = beat.value }
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                // A vector, so the note stays sharp at this size (the launcher PNG was 432 px stretched to ~670).
                Image(painterResource(R.drawable.jm_logo_note), contentDescription = null, modifier = Modifier.size(width = 81.dp, height = 108.dp))
            }
        }
    }
}
