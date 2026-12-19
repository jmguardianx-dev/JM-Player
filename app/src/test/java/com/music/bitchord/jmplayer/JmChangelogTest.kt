package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JmChangelogTest {
    private val text = """
        # JM Player changelog

        Intro text that isn't a release.

        ## Next release

        - New thing.

        ## 1.4.7 (14 December 2026)

        - Albums named with **symbols** keep them.
        - A [link](https://x) here and `code`.

        ## 1.4.6 (14 December 2026)

        A paragraph
        over two lines.

        ### A heading

        - One.

        ## 1.0.15 (12 December 2026)

        Small fix.
    """.trimIndent()

    @Test fun parsesSections() {
        val all = JmChangelog.parse(text)
        assertEquals(listOf("Next release", "1.4.7", "1.4.6", "1.0.15"), all.map { it.version })
        assertNull(all[0].date)
        assertEquals("14 December 2026", all[1].date)
        assertEquals(JmChangelog.Block.Bullet("Albums named with symbols keep them."), all[1].blocks[0])
        assertEquals(JmChangelog.Block.Bullet("A link here and code."), all[1].blocks[1])
        assertEquals(
            listOf(
                JmChangelog.Block.Para("A paragraph over two lines."),
                JmChangelog.Block.Heading("A heading"),
                JmChangelog.Block.Bullet("One."),
            ),
            all[2].blocks,
        )
    }

    @Test fun cleansReleaseNotes() {
        val notes = "JM Player 1.4.7, based on BitChord 1.10.1.\n\nInstall **JMPlayer-v1.4.7_arm64-v8a.apk** on most phones.\n\n- Fix.\n\nCommit: abc123"
        assertEquals("- Fix.", JmChangelog.clean(notes))
    }

    @Test fun comparesVersions() {
        assertEquals(1, JmChangelog.compare("1.4.10", "1.4.9"))
        assertEquals(0, JmChangelog.compare("2.0", "2.0.0"))
        assertEquals(-1, JmChangelog.compare("1.4.7", "2.0.0"))
        assertEquals(1, JmChangelog.compare("Next release", "2.0.0"))
    }

    @Test fun whatsNewBetweenVersions() {
        val all = JmChangelog.parse(text)
        assertEquals(listOf("1.4.7", "1.4.6"), JmChangelog.between(all, "1.0.15", "1.4.7").map { it.version })
        assertEquals(listOf("1.4.7"), JmChangelog.between(all, "1.4.6", "1.4.7").map { it.version })
        assertEquals(listOf("1.4.7"), JmChangelog.between(all, "1.4.7", "1.4.7").map { it.version })
        // A build not in the file (local) gets the newest section.
        assertEquals(listOf("Next release"), JmChangelog.between(all, "1.4.7", "2.0.0").map { it.version })
    }
}
