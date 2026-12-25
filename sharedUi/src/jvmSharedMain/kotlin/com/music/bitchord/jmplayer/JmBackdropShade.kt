package com.music.bitchord.jmplayer

import androidx.compose.ui.graphics.ImageBitmap
import java.util.Collections
import java.util.WeakHashMap

/**
 * Extra shade for the player's (and the Queues tab's) artwork backdrop, so
 * white text stays readable over a very light cover.
 *
 * BitChord's own shade is fixed, which suits dark and mid-tone sleeves but
 * leaves a white one close to white. This adds just enough black to bring the
 * backdrop's average brightness down to [TARGET]; darker covers get none, so
 * they look exactly as before.
 */
object JmBackdropShade {
    /** Average brightness (0 black, 1 white) the backdrop is brought down to. */
    private const val TARGET = 0.40f
    private const val MAX = 0.62f

    private val cache = Collections.synchronizedMap(WeakHashMap<ImageBitmap, Float>())

    /** The extra black to lay over a backdrop made from [image], 0 for dark covers. */
    fun extra(image: ImageBitmap?): Float {
        if (image == null) return 0f
        return cache.getOrPut(image) { forBrightness(brightness(image)) }
    }

    /** The shade once a picture needing [layer] is drawn at [amount] over one shaded [below]: it fades as the picture does. */
    internal fun over(below: Float, layer: Float, amount: Float): Float =
        below + (layer - below) * amount.coerceIn(0f, 1f)

    internal fun forBrightness(brightness: Float): Float =
        if (brightness <= TARGET) 0f else (1f - TARGET / brightness).coerceIn(0f, MAX)

    /** Mean relative luminance of the (small, pre-blurred) backdrop bitmap. */
    private fun brightness(image: ImageBitmap): Float = runCatching {
        val w = image.width
        val h = image.height
        if (w <= 0 || h <= 0) return 0f
        val pixels = IntArray(w * h)
        image.readPixels(pixels, 0, 0, w, h)
        var sum = 0.0
        for (p in pixels) {
            val r = (p shr 16 and 0xFF) / 255.0
            val g = (p shr 8 and 0xFF) / 255.0
            val b = (p and 0xFF) / 255.0
            sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
        (sum / pixels.size).toFloat()
    }.getOrDefault(0f)
}
