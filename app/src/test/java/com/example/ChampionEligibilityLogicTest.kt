package com.example

import com.example.leaderboard.LeaderboardRepository
import com.example.leaderboard.LeaderboardSyncManager
import com.example.leaderboard.MyLeaderboardProfileResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ChampionEligibilityLogicTest {

    private fun istTimeMs(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
        ms: Int
    ): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, ms)
        }.timeInMillis
    }

    private fun istDayNumber(nowMs: Long): Long = (nowMs + 19_800_000L) / 86_400_000L

    @Test
    fun `ist date string and ist day number roll over strictly at 00_00 IST`() {
        val beforeMidnight = istTimeMs(2026, 12, 14, 23, 59, 59, 999)
        val atMidnight = istTimeMs(2026, 12, 15, 0, 0, 0, 0)
        val noonSameDay = istTimeMs(2026, 12, 15, 12, 30, 0, 0)

        assertEquals("2026-12-14", LeaderboardSyncManager.currentIstDateString(beforeMidnight))
        assertEquals("2026-12-15", LeaderboardSyncManager.currentIstDateString(atMidnight))
        assertEquals("2026-12-15", LeaderboardSyncManager.currentIstDateString(noonSameDay))

        assertNotEquals(istDayNumber(beforeMidnight), istDayNumber(atMidnight))
        assertEquals(istDayNumber(atMidnight), istDayNumber(noonSameDay))
    }

    @Test
    fun `isInactiveOverThirtyDays enforces strict 30-day threshold and ignores unset legacy 0`() {
        val nowMs = 2_000_000_000_000L
        val thirtyDaysMs = LeaderboardRepository.THIRTY_DAYS_MS

        assertFalse(LeaderboardRepository.isInactiveOverThirtyDays(0L, nowMs))
        assertFalse(LeaderboardRepository.isInactiveOverThirtyDays(nowMs - thirtyDaysMs, nowMs))
        assertFalse(LeaderboardRepository.isInactiveOverThirtyDays(nowMs - 1_000L, nowMs))
        assertTrue(LeaderboardRepository.isInactiveOverThirtyDays(nowMs - thirtyDaysMs - 1L, nowMs))
    }

    @Test
    fun `isServerProfileSignedOut respects auto-signout while preserving intentional local toggle`() {
        assertTrue(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = false, displayName = null, leaderboardEnabled = false),
                localLeaderboardEnabled = true
            )
        )
        assertTrue(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = true, displayName = null, leaderboardEnabled = false),
                localLeaderboardEnabled = true
            )
        )
        assertTrue(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = true, displayName = "   ", leaderboardEnabled = true),
                localLeaderboardEnabled = true
            )
        )
        assertTrue(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = true, displayName = "Focus", leaderboardEnabled = false),
                localLeaderboardEnabled = true
            )
        )
        assertFalse(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = true, displayName = "Focus", leaderboardEnabled = false),
                localLeaderboardEnabled = false
            )
        )
        assertFalse(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = true, displayName = "Focus", leaderboardEnabled = true),
                localLeaderboardEnabled = true
            )
        )
    }
}
