package com.music.bitchord.jmplayer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What happens when the queue runs out, Musicolet-style: stop there (off), or
 * go on to the next saved queue (on). The button sits beside shuffle and repeat
 * on Now Playing; the app keeps the choice and does the switch (JmQueueCycle).
 * Repeat all never lets a queue run out, so with it on this has nothing to do.
 */
object JmQueueEnd {
    private val _nextQueue = MutableStateFlow(false)
    val nextQueue: StateFlow<Boolean> = _nextQueue.asStateFlow()

    /** Set by the app: keeps the choice. */
    var save: ((Boolean) -> Unit)? = null

    fun set(on: Boolean) { _nextQueue.value = on }

    fun toggle() {
        val on = !_nextQueue.value
        _nextQueue.value = on
        save?.invoke(on)
    }

    fun label(on: Boolean): String =
        if (on) "At the end of this queue: play the next queue" else "At the end of this queue: stop"

    /** Three queue lines and an arrow to the right: on to the next queue. */
    val icon: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder(
            name = "jm_queue_next", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(3f, 6f); lineTo(13f, 6f)
                moveTo(3f, 12f); lineTo(11f, 12f)
                moveTo(3f, 18f); lineTo(13f, 18f)
            }
            path(stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 12f); lineTo(21f, 12f)
                moveTo(18f, 9f); lineTo(21f, 12f); lineTo(18f, 15f)
            }
        }.build()
    }
}
