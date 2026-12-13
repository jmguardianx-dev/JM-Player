package com.music.bitchord.jmplayer

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every <path> in a vector drawable needs android:pathData. Without the
 * prefix the file still builds, but Android finds no shape and the screen
 * that draws it crashes ("No path data available"), which is how the 1.2.2
 * logo broke the Replay stories.
 */
class JmDrawablesTest {
    @Test
    fun everyVectorPathHasAndroidPathData() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile || File(it, "settings.gradle").isFile }
        val dirs = listOf(File(root, "app/src/main/res"), File(root, "sharedUi/src/commonMain/composeResources"))
        val bad = dirs.flatMap { dir ->
            dir.walkTopDown().filter { it.isFile && it.extension == "xml" && it.parentFile.name.startsWith("drawable") }.toList()
        }.filter { f ->
            val text = f.readText()
            text.contains("<vector") &&
                Regex("""<path\b[^>]*>""", RegexOption.DOT_MATCHES_ALL).findAll(text).any { !it.value.contains("android:pathData") }
        }
        assertTrue("Vector paths without android:pathData: ${bad.map { it.relativeTo(root) }}", bad.isEmpty())
    }
}
