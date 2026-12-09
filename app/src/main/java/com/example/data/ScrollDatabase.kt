package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DailyScroll::class, ScrollTimeline::class, Achievement::class],
    version = 1,
    exportSchema = false
)
abstract class ScrollDatabase : RoomDatabase() {
    abstract fun dailyScrollDao(): DailyScrollDao
    abstract fun scrollTimelineDao(): ScrollTimelineDao
    abstract fun achievementDao(): AchievementDao

    companion object {
        @Volatile
        private var INSTANCE: ScrollDatabase? = null

        fun getDatabase(context: Context): ScrollDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ScrollDatabase::class.java,
                    "scroll_guardian_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
