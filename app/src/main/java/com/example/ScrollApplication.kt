package com.example

import android.app.Application
import com.example.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ScrollApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob())

    val database by lazy { ScrollDatabase.getDatabase(this) }
    val preferencesManager by lazy { PreferencesManager(this) }
    val repository by lazy {
        ScrollRepository(
            database.dailyScrollDao(),
            database.scrollTimelineDao(),
            database.achievementDao(),
            preferencesManager,
            this
        )
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Pre-populate achievements
        applicationScope.launch {
            repository.initializeAchievements()
        }

        // Register time-change receiver to update today's date dynamically without background loops
        val timeChangeReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                repository.updateTodayDate()
                applicationScope.launch {
                    repository.checkWeeklyReset()
                }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_DATE_CHANGED)
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
        }
        registerReceiver(timeChangeReceiver, filter)
    }

    companion object {
        lateinit var instance: ScrollApplication
            private set
    }
}
