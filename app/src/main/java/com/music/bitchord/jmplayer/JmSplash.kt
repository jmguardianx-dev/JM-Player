package com.music.bitchord.jmplayer

import android.os.Bundle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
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
 * from the background or recents): the music-note logo pulses once, then fades
 * away over the app, about 0.6 s in all. The app builds underneath meanwhile,
 * so nothing waits for it.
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

    @Composable
    fun Overlay() {
        if (!show) return
        val beat = remember { Animatable(1f) }
        val fade = remember { Animatable(1f) }
        LaunchedEffect(Unit) {
            beat.animateTo(1.08f, tween(170, easing = FastOutSlowInEasing))
            beat.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
            launch { beat.animateTo(1.15f, tween(260, easing = FastOutSlowInEasing)) }
            fade.animateTo(0f, tween(260))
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
                Image(painterResource(R.drawable.jm_ic_launcher_foreground), contentDescription = null, modifier = Modifier.requiredSize(240.dp))
            }
        }
    }
}
