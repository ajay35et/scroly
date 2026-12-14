package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_scrolls")
data class DailyScroll(
    @PrimaryKey val date: String, // Format: yyyy-MM-dd
    val instagram: Int = 0,
    val youtube: Int = 0,
    val facebook: Int = 0,
    val total: Int = 0
) {
    fun estimatedWatchSeconds(): Long = total.coerceAtLeast(0) * 12L

    fun estimatedWatchMinutes(): Int = (estimatedWatchSeconds() / 60L).toInt()
}

@Entity(tableName = "scroll_timeline")
data class ScrollTimeline(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val platform: String, // "instagram", "youtube", "facebook"
    val count: Int = 1
)

@Entity(tableName = "achievements")
data class Achievement(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val iconName: String,
    val unlocked: Boolean = false,
    val unlockedAt: Long? = null
)
