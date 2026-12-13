package com.music.bitchord.jmplayer

import java.net.URI

/**
 * Just enough HLS to save a motion-art clip as one file. Apple serves its
 * clips as HLS: a master playlist of renditions, each a media playlist of
 * segments (fragmented MP4 with an init map, sometimes one file read by byte
 * ranges). Downloading the init map and the segments of one rendition in
 * order and joining them gives a plain fragmented MP4 that plays from disk.
 * Pure Kotlin, so it is unit-tested (JmHlsTest).
 */
object JmHls {
    data class Variant(val uri: String, val bandwidth: Long, val width: Int, val height: Int, val codecs: String)

    /** The files of one rendition, in order, and whether they are encrypted (then they can't be saved). */
    data class Media(val parts: List<String>, val encrypted: Boolean)

    fun isPlaylist(text: String): Boolean = text.trimStart().startsWith("#EXTM3U")

    fun isMaster(text: String): Boolean = text.contains("#EXT-X-STREAM-INF")

    fun variants(text: String, base: String): List<Variant> {
        val out = ArrayList<Variant>()
        val lines = text.lines().map { it.trim() }
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val attrs = attributes(line.substringAfter(':'))
                val uri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                if (uri != null) {
                    val res = attrs["RESOLUTION"].orEmpty().split('x')
                    out += Variant(
                        uri = resolve(base, uri),
                        bandwidth = attrs["BANDWIDTH"]?.toLongOrNull() ?: 0,
                        width = res.getOrNull(0)?.toIntOrNull() ?: 0,
                        height = res.getOrNull(1)?.toIntOrNull() ?: 0,
                        codecs = attrs["CODECS"].orEmpty(),
                    )
                }
            }
            i++
        }
        return out
    }

    /**
     * The rendition to keep: H.264 where there is one (it decodes everywhere),
     * the best of those up to 1080 lines high, else the smallest above that.
     */
    fun pick(variants: List<Variant>): Variant? {
        if (variants.isEmpty()) return null
        val avc = variants.filter { it.codecs.contains("avc1", ignoreCase = true) }
        val pool = avc.ifEmpty { variants }
        val fits = pool.filter { it.height in 1..1080 || it.height == 0 }
        return fits.maxWithOrNull(compareBy<Variant>({ it.height }, { it.bandwidth }))
            ?: pool.minByOrNull { it.height }
    }

    fun media(text: String, base: String): Media {
        val parts = LinkedHashSet<String>()
        var encrypted = false
        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXT-X-KEY:") -> {
                    val method = attributes(line.substringAfter(':'))["METHOD"]
                    if (method != null && !method.equals("NONE", ignoreCase = true)) encrypted = true
                }
                line.startsWith("#EXT-X-MAP:") -> attributes(line.substringAfter(':'))["URI"]?.let { parts += resolve(base, it) }
                line.startsWith("#") -> Unit
                else -> parts += resolve(base, line)
            }
        }
        return Media(parts.toList(), encrypted)
    }

    fun resolve(base: String, ref: String): String = runCatching { URI(base).resolve(ref).toString() }.getOrDefault(ref)

    private val ATTR = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")

    internal fun attributes(list: String): Map<String, String> =
        ATTR.findAll(list).associate { it.groupValues[1] to it.groupValues[2].trim('"') }
}
