package com.example

import com.example.data.DailyScroll
import com.example.data.ScrollRepository
import com.example.ui.screens.formatTimelineDurationFromReels
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class UsageTimelineLogicTest {

    private fun istTimeMs(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
        ms: Int = 0
    ): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, ms)
        }
        return cal.timeInMillis
    }

    @Test
    fun `two week cutoff keeps current and previous IST calendar weeks and purges week 1 when week 3 starts`() {
        // Week 1 starts Mon 2026-12-07, Week 2 starts Mon 2026-12-14, Week 3 starts Mon 2026-12-21
        val expectedWeek1StartMs = istTimeMs(2026, 12, 7, 0, 0, 0, 0)
        val expectedWeek2StartMs = istTimeMs(2026, 12, 14, 0, 0, 0, 0)

        // During Week 2 Monday 00:00 IST -> cutoff is Week 1 Monday (2026-12-07)
        val (monCutoffDate, monCutoffMs) = ScrollRepository.computeTwoWeekCutoffIst(
            istTimeMs(2026, 12, 14, 0, 0, 0, 0)
        )
        assertEquals("2026-12-07", monCutoffDate)
        assertEquals(expectedWeek1StartMs, monCutoffMs)

        // During Week 2 Thursday afternoon IST -> cutoff remains Week 1 Monday (2026-12-07)
        val (thuCutoffDate, thuCutoffMs) = ScrollRepository.computeTwoWeekCutoffIst(
            istTimeMs(2026, 12, 17, 15, 30, 0, 0)
        )
        assertEquals("2026-12-07", thuCutoffDate)
        assertEquals(expectedWeek1StartMs, thuCutoffMs)

        // During Week 2 Sunday 23:59:59.999 IST -> cutoff still Week 1 Monday (2026-12-07)
        val (sunCutoffDate, sunCutoffMs) = ScrollRepository.computeTwoWeekCutoffIst(
            istTimeMs(2026, 12, 20, 23, 59, 59, 999)
        )
        assertEquals("2026-12-07", sunCutoffDate)
        assertEquals(expectedWeek1StartMs, sunCutoffMs)

        // As soon as Week 3 starts (Mon 2026-12-21 00:00:00 IST) -> cutoff advances to 2026-12-14, purging Week 1
        val (week3CutoffDate, week3CutoffMs) = ScrollRepository.computeTwoWeekCutoffIst(
            istTimeMs(2026, 12, 21, 0, 0, 0, 0)
        )
        assertEquals("2026-12-14", week3CutoffDate)
        assertEquals(expectedWeek2StartMs, week3CutoffMs)
    }

    @Test
    fun `timeline duration formats mins and hours cleanly from reel counts`() {
        assertEquals("0 mins", formatTimelineDurationFromReels(0))
        assertEquals("0 mins", formatTimelineDurationFromReels(-5))
        assertEquals("< 1 min", formatTimelineDurationFromReels(1))
        assertEquals("< 1 min", formatTimelineDurationFromReels(4))
        assertEquals("1 min", formatTimelineDurationFromReels(5))
        assertEquals("42 mins", formatTimelineDurationFromReels(210))
        assertEquals("1h", formatTimelineDurationFromReels(300))
        assertEquals("1h 35m", formatTimelineDurationFromReels(475))
    }

    @Test
    fun `daily scroll entity estimates watch seconds and minutes consistently`() {
        val scroll = DailyScroll(date = "2026-12-14", instagram = 100, youtube = 60, facebook = 50, total = 210)
        assertEquals(2520L, scroll.estimatedWatchSeconds())
        assertEquals(42, scroll.estimatedWatchMinutes())
    }
}
