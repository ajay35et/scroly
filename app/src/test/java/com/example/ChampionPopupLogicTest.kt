package com.example

import com.example.ui.components.doomscrollerCtasFor
import com.example.ui.components.doomscrollerSubtitlesFor
import com.example.ui.components.formatEstimatedTimeWasted
import com.example.ui.components.isWithinChampionPopupWindowIst
import com.example.ui.components.weeklyPodiumPeriodLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ChampionPopupLogicTest {

    private fun istTimeMs(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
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
    fun `champion popup window is valid only during following Monday IST`() {
        val weekStart = "2026-12-07" // Mon Dec 7 -> ends Sun Dec 13 -> valid Mon Dec 14 00:00..23:59:59.999 IST

        // Sunday night just before midnight IST -> invalid
        assertFalse(
            isWithinChampionPopupWindowIst(
                weekStart,
                istTimeMs(2026, 12, 13, 23, 59, 59, 999)
            )
        )

        // Monday 00:00:00 IST -> valid
        assertTrue(
            isWithinChampionPopupWindowIst(
                weekStart,
                istTimeMs(2026, 12, 14, 0, 0, 0, 0)
            )
        )

        // Monday 23:59:59.999 IST -> valid
        assertTrue(
            isWithinChampionPopupWindowIst(
                weekStart,
                istTimeMs(2026, 12, 14, 23, 59, 59, 999)
            )
        )

        // Tuesday 00:00:00 IST -> expired / invalid
        assertFalse(
            isWithinChampionPopupWindowIst(
                weekStart,
                istTimeMs(2026, 12, 15, 0, 0, 0, 0)
            )
        )

        // Invalid strings
        assertFalse(isWithinChampionPopupWindowIst("", istTimeMs(2026, 12, 14, 12, 0, 0)))
        assertFalse(isWithinChampionPopupWindowIst("not-a-date", istTimeMs(2026, 12, 14, 12, 0, 0)))
    }

    @Test
    fun `estimated time wasted formats minutes and hours properly`() {
        assertEquals("0 Mins", formatEstimatedTimeWasted(0))
        assertEquals("< 1 Min", formatEstimatedTimeWasted(1))
        assertEquals("1 Min", formatEstimatedTimeWasted(2))
        assertEquals("28 Mins", formatEstimatedTimeWasted(56))
        assertEquals("1h", formatEstimatedTimeWasted(120))
        assertEquals("1h 15m", formatEstimatedTimeWasted(150))
    }

    @Test
    fun `weekly podium label shows Weekly Podium on declaration Monday and Last Week Podium Tue-Sun`() {
        val weekStart = "2026-12-07"

        // Monday 00:00 IST -> Weekly Podium
        assertEquals(
            "Weekly Podium",
            weeklyPodiumPeriodLabel(weekStart, istTimeMs(2026, 12, 14, 0, 0, 0, 0))
        )
        // Monday 23:59:59 IST -> Weekly Podium
        assertEquals(
            "Weekly Podium",
            weeklyPodiumPeriodLabel(weekStart, istTimeMs(2026, 12, 14, 23, 59, 59, 999))
        )
        // Tuesday 00:00 IST -> Last Week Podium
        assertEquals(
            "Last Week Podium",
            weeklyPodiumPeriodLabel(weekStart, istTimeMs(2026, 12, 15, 0, 0, 0, 0))
        )
        // Sunday 23:59 IST -> Last Week Podium
        assertEquals(
            "Last Week Podium",
            weeklyPodiumPeriodLabel(weekStart, istTimeMs(2026, 12, 20, 23, 59, 0, 0))
        )
        // Next Monday with new week_start 2026-12-14 -> resets to Weekly Podium
        assertEquals(
            "Weekly Podium",
            weeklyPodiumPeriodLabel("2026-12-14", istTimeMs(2026, 12, 21, 9, 30, 0, 0))
        )
    }

    @Test
    fun `doomscroller roast subtitles and CTAs match isMe variants`() {
        val selfSubs = doomscrollerSubtitlesFor("Ajay", 250, isMe = true)
        assertEquals(4, selfSubs.size)
        assertTrue(selfSubs.all { it.contains("250") })
        assertTrue(selfSubs.any { it.contains("Touch some grass") })

        val otherSubs = doomscrollerSubtitlesFor("Rahul", 420, isMe = false)
        assertEquals(4, otherSubs.size)
        assertTrue(otherSubs.all { it.contains("Rahul") && it.contains("420") })
        assertTrue(otherSubs.any { it.contains("King of Time Waste") })

        assertEquals(
            listOf("AB PHONE RAKH DUNGA 😅", "SUDHAR JAUNGA BHAI 🙏", "I'LL TOUCH GRASS 😅"),
            doomscrollerCtasFor(isMe = true)
        )
        assertEquals(
            listOf("CHHI BHAI CHHI 😂", "PHONE CHHEENO ISKA 💀", "SHAME ON THEM 😂"),
            doomscrollerCtasFor(isMe = false)
        )
    }
}
