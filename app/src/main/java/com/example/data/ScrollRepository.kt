package com.example.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class ScrollRepository(
    private val dailyScrollDao: DailyScrollDao,
    private val scrollTimelineDao: ScrollTimelineDao,
    private val achievementDao: AchievementDao,
    val preferencesManager: PreferencesManager,
    private val context: Context
) {
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    @Volatile
    private var lastPurgedPrevMondayDate: String? = null

    val todayDateStringFlow = MutableStateFlow(getTodayDateString())

    companion object {
        /**
         * Computes the start of the previous calendar week in IST (Asia/Kolkata):
         * current week's Monday 00:00:00.000 IST minus 7 days.
         * Returns Pair(yyyy-MM-dd cutoffDate, epochMillis cutoffTimestamp).
         */
        fun computeTwoWeekCutoffIst(nowMs: Long = System.currentTimeMillis()): Pair<String, Long> {
            val tz = TimeZone.getTimeZone("Asia/Kolkata")
            val cal = Calendar.getInstance(tz).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
                    add(Calendar.DAY_OF_MONTH, -1)
                }
                add(Calendar.DAY_OF_MONTH, -7)
            }
            val cutoffTimestampMs = cal.timeInMillis
            val cutoffDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = tz
            }.format(cal.time)
            return cutoffDateStr to cutoffTimestampMs
        }
    }

    fun updateTodayDate() {
        val newDate = getTodayDateString()
        if (todayDateStringFlow.value != newDate) {
            todayDateStringFlow.value = newDate
        }
    }

    // Expose data reactively
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun getTodayScrollFlow(): Flow<DailyScroll> {
        return todayDateStringFlow.flatMapLatest { dateStr ->
            dailyScrollDao.getDailyScrollFlow(dateStr).map {
                it ?: DailyScroll(date = dateStr)
            }
        }
    }

    val allDailyScrolls: Flow<List<DailyScroll>> = dailyScrollDao.getAllDailyScrollsFlow()
    val allTimeline: Flow<List<ScrollTimeline>> = scrollTimelineDao.getAllTimelineFlow()
    val allAchievements: Flow<List<Achievement>> = achievementDao.getAllAchievementsFlow()

    fun getTodayTimelineFlow(): Flow<List<ScrollTimeline>> {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return scrollTimelineDao.getTodayTimelineFlow(calendar.timeInMillis)
    }

    fun getTodayDateString(): String {
        return dateFormat.format(Date())
    }

    suspend fun incrementScroll(platform: String) = withContext(Dispatchers.IO) {
        val todayStr = getTodayDateString()
        var current = dailyScrollDao.getDailyScroll(todayStr)
        if (current == null) {
            current = DailyScroll(date = todayStr)
            dailyScrollDao.insertOrUpdateDailyScroll(current)
        }

        when (platform.lowercase()) {
            "instagram" -> dailyScrollDao.incrementInstagram(todayStr, 1)
            "youtube" -> dailyScrollDao.incrementYoutube(todayStr, 1)
            "facebook" -> dailyScrollDao.incrementFacebook(todayStr, 1)
        }

        // Insert timeline event
        scrollTimelineDao.insertTimelineEvent(ScrollTimeline(platform = platform))

        // Check achievements after increment
        val updated = dailyScrollDao.getDailyScroll(todayStr) ?: return@withContext
        checkAndUnlockAchievements(updated)

        // Purge timeline data older than 2 weeks when a new IST week begins
        purgeExpiredTimelineData(force = false)

        // Trigger home screen widget updates
        com.example.receiver.ScrollWidgetProvider.updateAllWidgets(context)
    }

    /**
     * Deletes Usage Timeline & Daily Scroll records strictly older than
     * (current Monday 00:00 IST - 7 days), preserving only the current and previous weeks.
     */
    suspend fun purgeExpiredTimelineData(force: Boolean = false) = withContext(Dispatchers.IO) {
        val (cutoffDate, cutoffTimestampMs) = computeTwoWeekCutoffIst()
        if (!force && lastPurgedPrevMondayDate == cutoffDate) {
            return@withContext
        }
        dailyScrollDao.deleteOlderThan(cutoffDate)
        scrollTimelineDao.deleteOlderThan(cutoffTimestampMs)
        lastPurgedPrevMondayDate = cutoffDate
    }

    suspend fun checkWeeklyReset() = withContext(Dispatchers.IO) {
        val calendar = Calendar.getInstance()
        val currentWeek = calendar.get(Calendar.WEEK_OF_YEAR)
        val currentYear = calendar.get(Calendar.YEAR)
        val combinedWeekKey = currentYear * 100 + currentWeek
        
        val lastReset = preferencesManager.lastResetWeekFlow.first()
        if (lastReset != combinedWeekKey) {
            val achievements = achievementDao.getAllAchievements()
            val resetList = achievements.map { 
                it.copy(unlocked = false, unlockedAt = null)
            }
            if (resetList.isNotEmpty()) {
                achievementDao.insertAchievements(resetList)
            }
            preferencesManager.setLastResetWeek(combinedWeekKey)
        }
        purgeExpiredTimelineData(force = false)
    }

    suspend fun initializeAchievements() = withContext(Dispatchers.IO) {
        val list = listOf(
            Achievement("first_100", "Weekly First 100", "Reach your first 100 social media scrolls this week", "ic_star"),
            Achievement("under_100_today", "Weekly Discipline Master", "Keep scroll count under 100 for any day this week", "ic_shield"),
            Achievement("seven_day_streak", "Weekly Streak Champion", "Keep scrolls below your goal for 7 consecutive days", "ic_crown"),
            Achievement("weekend_discipline", "Weekly Weekend Warrior", "Stay under daily goal during Saturday and Sunday this week", "ic_nature"),
            Achievement("early_morning_free", "Weekly Focus First", "No scrolls before 9:00 AM for any day this week", "ic_sunrise"),
            Achievement("productivity_champ", "Weekly Mindful Mindset", "Achieve a Productivity Score above 85% this week", "ic_bolt")
        )
        
        val existing = achievementDao.getAllAchievements()
        if (existing.size != list.size) {
            achievementDao.insertAchievements(list)
        } else {
            val updatedList = list.map { default ->
                val match = existing.find { it.id == default.id }
                if (match != null) {
                    default.copy(unlocked = match.unlocked, unlockedAt = match.unlockedAt)
                } else {
                    default
                }
            }
            achievementDao.insertAchievements(updatedList)
        }
        checkWeeklyReset()
    }

    private suspend fun checkAndUnlockAchievements(todayScroll: DailyScroll) {
        val timestamp = System.currentTimeMillis()

        // Badge 1: First 100 Scrolls
        if (todayScroll.total >= 100) {
            achievementDao.unlockAchievement("first_100", timestamp)
        }

        // Check other badges that can be unlocked dynamically
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        if (hour < 9 && todayScroll.total > 0) {
            // Wait, "No scrolls before 9:00 AM" would be unlocked if it's past 9:00 AM and we kept it 0,
            // so we don't unlock early morning free here. It gets checked at daily reset!
        }
    }

    // Midnight reset and streak update
    suspend fun performMidnightReset() = withContext(Dispatchers.IO) {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayStr = dateFormat.format(calendar.time)

        val yesterdayScroll = dailyScrollDao.getDailyScroll(yesterdayStr) ?: DailyScroll(date = yesterdayStr)
        val goal = preferencesManager.dailyGoalFlow.first()

        val timestamp = System.currentTimeMillis()

        // 1. Under 100 Scrolls Today (Yesterday)
        if (yesterdayScroll.total in 1..99) {
            achievementDao.unlockAchievement("under_100_today", timestamp)
        }

        // 2. Weekend Discipline (Sat & Sun stay below goal)
        val yesterdayDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        if (yesterdayDayOfWeek == Calendar.SATURDAY || yesterdayDayOfWeek == Calendar.SUNDAY) {
            if (yesterdayScroll.total <= goal && yesterdayScroll.total > 0) {
                // If today is Sunday and yesterday (Saturday) was safe, let's look at Friday/Sunday
                // We'll unlock "weekend_discipline" if yesterday (Sunday) was under goal and Saturday was also under goal.
                if (yesterdayDayOfWeek == Calendar.SUNDAY) {
                    val satCalendar = Calendar.getInstance()
                    satCalendar.add(Calendar.DAY_OF_YEAR, -2)
                    val satStr = dateFormat.format(satCalendar.time)
                    val satScroll = dailyScrollDao.getDailyScroll(satStr)
                    if (satScroll != null && satScroll.total <= goal) {
                        achievementDao.unlockAchievement("weekend_discipline", timestamp)
                    }
                }
            }
        }

        // 3. Seven-day goal completed
        var consecutiveSafeDays = 0
        val tempCal = Calendar.getInstance()
        for (i in 1..7) {
            tempCal.add(Calendar.DAY_OF_YEAR, -1)
            val checkStr = dateFormat.format(tempCal.time)
            val sc = dailyScrollDao.getDailyScroll(checkStr)
            if (sc != null && sc.total <= goal && sc.total > 0) {
                consecutiveSafeDays++
            } else {
                break
            }
        }
        if (consecutiveSafeDays >= 7) {
            achievementDao.unlockAchievement("seven_day_streak", timestamp)
        }

        // 4. Early Morning without Social Media (no scrolls before 9:00 AM yesterday)
        val yesterdayTimeline = scrollTimelineDao.getAllTimelineFlow().first().filter {
            val tc = Calendar.getInstance().apply { timeInMillis = it.timestamp }
            val formattedDate = dateFormat.format(tc.time)
            formattedDate == yesterdayStr
        }
        val earlyScrolls = yesterdayTimeline.filter {
            val tc = Calendar.getInstance().apply { timeInMillis = it.timestamp }
            tc.get(Calendar.HOUR_OF_DAY) < 9
        }
        if (yesterdayTimeline.isNotEmpty() && earlyScrolls.isEmpty()) {
            achievementDao.unlockAchievement("early_morning_free", timestamp)
        }

        // 5. Update Streaks
        val currentStreak = preferencesManager.currentStreakFlow.first()
        if (yesterdayScroll.total in 1..goal) {
            preferencesManager.updateStreak(currentStreak + 1, yesterdayStr)
        } else if (yesterdayScroll.total > goal) {
            preferencesManager.updateStreak(0, yesterdayStr)
        }

        // Ensure today's scroll record is pre-created
        val todayStr = getTodayDateString()
        if (dailyScrollDao.getDailyScroll(todayStr) == null) {
            dailyScrollDao.insertOrUpdateDailyScroll(DailyScroll(date = todayStr))
        }
        updateTodayDate()
        purgeExpiredTimelineData(force = true)
    }

    // Export and Import CSV/JSON
    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val scrolls = dailyScrollDao.getAllDailyScrolls()
        val timeline = scrollTimelineDao.getAllTimelineFlow().first()
        val achievements = achievementDao.getAllAchievements()

        val data = mapOf(
            "scrolls" to scrolls,
            "timeline" to timeline,
            "achievements" to achievements
        )

        val adapter = moshi.adapter(Map::class.java)
        adapter.toJson(data)
    }

    suspend fun importFromJson(jsonString: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val adapter = moshi.adapter(Map::class.java)
            val parsed = adapter.fromJson(jsonString) ?: return@withContext false

            val scrollsList = parsed["scrolls"] as? List<Map<String, Any>>
            val timelineList = parsed["timeline"] as? List<Map<String, Any>>
            val achievementsList = parsed["achievements"] as? List<Map<String, Any>>

            scrollsList?.forEach { map ->
                val date = map["date"] as? String ?: return@forEach
                val inst = (map["instagram"] as? Double)?.toInt() ?: 0
                val yt = (map["youtube"] as? Double)?.toInt() ?: 0
                val fb = (map["facebook"] as? Double)?.toInt() ?: 0
                val tot = (map["total"] as? Double)?.toInt() ?: 0
                dailyScrollDao.insertOrUpdateDailyScroll(DailyScroll(date, inst, yt, fb, tot))
            }

            timelineList?.forEach { map ->
                val platform = map["platform"] as? String ?: return@forEach
                val timestamp = (map["timestamp"] as? Double)?.toLong() ?: System.currentTimeMillis()
                val count = (map["count"] as? Double)?.toInt() ?: 1
                scrollTimelineDao.insertTimelineEvent(ScrollTimeline(platform = platform, timestamp = timestamp, count = count))
            }

            achievementsList?.forEach { map ->
                val id = map["id"] as? String ?: return@forEach
                val title = map["title"] as? String ?: ""
                val desc = map["description"] as? String ?: ""
                val icon = map["iconName"] as? String ?: "ic_star"
                val unlocked = map["unlocked"] as? Boolean ?: false
                val unlockedAt = (map["unlockedAt"] as? Double)?.toLong()
                achievementDao.insertAchievements(listOf(Achievement(id, title, desc, icon, unlocked, unlockedAt)))
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun exportToCsv(): String = withContext(Dispatchers.IO) {
        val scrolls = dailyScrollDao.getAllDailyScrolls()
        val sb = java.lang.StringBuilder()
        sb.append("Date,Instagram,YouTube,Facebook,Total\n")
        scrolls.forEach {
            sb.append("${it.date},${it.instagram},${it.youtube},${it.facebook},${it.total}\n")
        }
        sb.toString()
    }
}
