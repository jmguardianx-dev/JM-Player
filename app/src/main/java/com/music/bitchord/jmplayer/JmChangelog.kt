package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.BuildConfig

/**
 * JM Player's changelog, read from the CHANGELOG.md bundled into the app's
 * assets at build time (see app/build.gradle.kts, jmChangelogAsset). Feeds the
 * Version history page in Settings > About and What's new, shown once on the
 * first open after an update, however it was installed. Also cleans GitHub
 * release notes for the update sheet (no build lines, no commit).
 */
object JmChangelog {
    sealed interface Block {
        data class Heading(val text: String) : Block
        data class Bullet(val text: String) : Block
        data class Para(val text: String) : Block
    }

    data class Release(val version: String, val date: String?, val blocks: List<Block>)

    private const val ASSET = "jm/CHANGELOG.md"
    private const val PREFS = "jm_whats_new"
    private const val SEEN = "seen"

    @Volatile private var cached: List<Release>? = null

    fun load(context: Context): List<Release> = cached ?: runCatching {
        context.assets.open(ASSET).bufferedReader().use { parse(it.readText()) }
    }.getOrDefault(emptyList()).also { cached = it }

    /** Splits the file into its `## <version> (<date>)` sections; text above the first one is left out. */
    internal fun parse(text: String): List<Release> {
        val out = mutableListOf<Release>()
        var version: String? = null
        var date: String? = null
        val blocks = mutableListOf<Block>()
        val para = StringBuilder()
        fun flushPara() {
            if (para.isNotBlank()) blocks += Block.Para(inline(para.toString().trim()))
            para.clear()
        }
        fun flush() {
            flushPara()
            version?.let { out += Release(it, date, blocks.toList()) }
            blocks.clear()
        }
        for (raw in text.lines()) {
            val line = raw.trimEnd()
            when {
                line.startsWith("## ") -> {
                    flush()
                    val head = line.removePrefix("## ").trim()
                    val open = head.indexOf(" (")
                    if (open > 0 && head.endsWith(")")) {
                        version = head.substring(0, open).trim()
                        date = head.substring(open + 2, head.length - 1).trim()
                    } else {
                        version = head
                        date = null
                    }
                }
                version == null -> Unit
                line.startsWith("#") -> { flushPara(); blocks += Block.Heading(inline(line.trimStart('#').trim())) }
                line.startsWith("- ") || line.startsWith("* ") -> { flushPara(); blocks += Block.Bullet(inline(line.substring(2).trim())) }
                line.isBlank() -> flushPara()
                raw.startsWith("  ") && blocks.lastOrNull() is Block.Bullet && para.isEmpty() -> {
                    val last = blocks.removeAt(blocks.lastIndex) as Block.Bullet
                    blocks += Block.Bullet(last.text + " " + inline(line.trim()))
                }
                else -> { if (para.isNotEmpty()) para.append(' '); para.append(line.trim()) }
            }
        }
        flush()
        return out
    }

    /** Plain text: Markdown bold, italics, code marks and links reduced to their words. */
    internal fun inline(s: String): String = s
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace("**", "")
        .replace("`", "")

    /** A GitHub release body without the lines the workflow adds (build line, which APK to install, commit). */
    fun clean(notes: String?): String? {
        if (notes.isNullOrBlank()) return notes
        val kept = notes.lines().filterNot { line ->
            val t = line.trim()
            (t.startsWith("JM Player ") && t.contains("based on BitChord")) ||
                t.startsWith("Install **") ||
                t.startsWith("Commit:", ignoreCase = true)
        }
        return kept.joinToString("\n").trim().ifBlank { null }
    }

    /** -1, 0 or 1; numeric parts compared in turn, a name that isn't a version sorts above every version. */
    internal fun compare(a: String, b: String): Int {
        val x = parts(a)
        val y = parts(b)
        if (x == null || y == null) return when {
            x == null && y == null -> 0
            x == null -> 1
            else -> -1
        }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    private fun parts(v: String): List<Int>? =
        v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: return null }

    /**
     * The releases to show as What's new after moving from [seen] to [current]:
     * every one above [seen] up to [current]. A build whose version isn't in
     * the file (a local build) gets the newest section.
     */
    internal fun between(all: List<Release>, seen: String?, current: String): List<Release> {
        val known = all.filter { parts(it.version) != null }
        val upTo = known.filter { compare(it.version, current) <= 0 }
        if (known.none { compare(it.version, current) == 0 }) return all.take(1)
        val picked = upTo.filter { seen == null || compare(it.version, seen) > 0 }
        return picked.ifEmpty { upTo.take(1) }
    }

    /**
     * Called once per app start. Returns what to show as What's new when this
     * is the first open of a new version, or null (also on a fresh install,
     * which only records the version).
     */
    fun whatsNew(context: Context): List<Release>? {
        val current = BuildConfig.VERSION_NAME
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getString(SEEN, null)
        if (seen == current) return null
        prefs.edit().putString(SEEN, current).apply()
        if (seen == null && freshInstall(context)) return null
        return between(load(context), seen, current).ifEmpty { null }
    }

    private fun freshInstall(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(true)
}
