package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyScrollDao {
    @Query("SELECT * FROM daily_scrolls WHERE date = :date")
    suspend fun getDailyScroll(date: String): DailyScroll?

    @Query("SELECT * FROM daily_scrolls WHERE date = :date")
    fun getDailyScrollFlow(date: String): Flow<DailyScroll?>

    @Query("SELECT * FROM daily_scrolls ORDER BY date DESC")
    fun getAllDailyScrollsFlow(): Flow<List<DailyScroll>>

    @Query("SELECT * FROM daily_scrolls ORDER BY date DESC")
    suspend fun getAllDailyScrolls(): List<DailyScroll>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateDailyScroll(dailyScroll: DailyScroll)

    @Query("UPDATE daily_scrolls SET instagram = instagram + :count, total = total + :count WHERE date = :date")
    suspend fun incrementInstagram(date: String, count: Int = 1)

    @Query("UPDATE daily_scrolls SET youtube = youtube + :count, total = total + :count WHERE date = :date")
    suspend fun incrementYoutube(date: String, count: Int = 1)

    @Query("UPDATE daily_scrolls SET facebook = facebook + :count, total = total + :count WHERE date = :date")
    suspend fun incrementFacebook(date: String, count: Int = 1)

    @Query("DELETE FROM daily_scrolls WHERE date < :cutoffDate")
    suspend fun deleteOlderThan(cutoffDate: String)

    @Query("DELETE FROM daily_scrolls")
    suspend fun clearAll()
}

@Dao
interface ScrollTimelineDao {
    @Query("SELECT * FROM scroll_timeline ORDER BY timestamp DESC")
    fun getAllTimelineFlow(): Flow<List<ScrollTimeline>>

    @Query("SELECT * FROM scroll_timeline WHERE timestamp >= :startOfToday ORDER BY timestamp ASC")
    fun getTodayTimelineFlow(startOfToday: Long): Flow<List<ScrollTimeline>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimelineEvent(event: ScrollTimeline)

    @Query("DELETE FROM scroll_timeline WHERE timestamp < :cutoffTimestampMs")
    suspend fun deleteOlderThan(cutoffTimestampMs: Long)

    @Query("DELETE FROM scroll_timeline")
    suspend fun clearAll()
}

@Dao
interface AchievementDao {
    @Query("SELECT * FROM achievements")
    fun getAllAchievementsFlow(): Flow<List<Achievement>>

    @Query("SELECT * FROM achievements")
    suspend fun getAllAchievements(): List<Achievement>

    @Query("SELECT * FROM achievements WHERE id = :id")
    suspend fun getAchievement(id: String): Achievement?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAchievements(achievements: List<Achievement>)

    @Query("UPDATE achievements SET unlocked = 1, unlockedAt = :timestamp WHERE id = :id AND unlocked = 0")
    suspend fun unlockAchievement(id: String, timestamp: Long = System.currentTimeMillis()): Int
}
