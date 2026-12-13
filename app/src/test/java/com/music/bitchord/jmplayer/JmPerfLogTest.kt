package com.music.bitchord.jmplayer

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class JmPerfLogTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    @Before fun reset() = JmPerfLog.clear()

    @Test fun splitsAcrossMidnightByTime() {
        // 23:30 to 00:30, in the background: half on each day, battery and processor too.
        JmPerfLog.add(at(2026, 12, 12, 23, 30), at(2026, 12, 13, 0, 30), false, 60_000, 4f, zone)
        val a = JmPerfLog.day(LocalDate.of(2026, 12, 12))!!
        val b = JmPerfLog.day(LocalDate.of(2026, 12, 13))!!
        assertEquals(30 * 60_000L, a.bg[23])
        assertEquals(30 * 60_000L, b.bg[0])
        assertEquals(2f, a.batBg[23], 0.001f)
        assertEquals(30_000L, b.cpuBg)
        assertEquals(0L, a.fgMs)
    }

    @Test fun sumsAWeek() {
        JmPerfLog.add(at(2026, 12, 7, 10, 0), at(2026, 12, 7, 11, 0), true, 0, 3f, zone)
        JmPerfLog.add(at(2026, 12, 9, 10, 0), at(2026, 12, 9, 10, 30), false, 0, 1f, zone)
        JmPerfLog.add(at(2026, 12, 20, 10, 0), at(2026, 12, 20, 10, 30), false, 0, 1f, zone)
        val s = JmPerfLog.sum(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13))
        assertEquals(60 * 60_000L, s.fgMs)
        assertEquals(30 * 60_000L, s.bgMs)
        assertEquals(4f, s.battery, 0.001f)
        assertEquals(2, s.days)
    }
}
