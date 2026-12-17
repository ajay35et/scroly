package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "scroll_guardian_prefs")

class PreferencesManager(private val context: Context) {

    companion object {
        val DAILY_GOAL = intPreferencesKey("daily_goal")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val VIBRATIONS_ENABLED = booleanPreferencesKey("vibrations_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        
        // Overlay Settings
        val OVERLAY_TRANSPARENCY = floatPreferencesKey("overlay_transparency")
        val OVERLAY_SCALE = floatPreferencesKey("overlay_scale")
        val OVERLAY_SIZE = intPreferencesKey("overlay_size") // 1 = Small, 2 = Medium, 3 = Large
        val OVERLAY_LOCKED = booleanPreferencesKey("overlay_locked")
        val OVERLAY_DARK_THEME = booleanPreferencesKey("overlay_dark_theme")
        val OVERLAY_MINIMIZED = booleanPreferencesKey("overlay_minimized")
        val OVERLAY_X = intPreferencesKey("overlay_x")
        val OVERLAY_Y = intPreferencesKey("overlay_y")
        val OVERLAY_AUTO_HIDE = booleanPreferencesKey("overlay_auto_hide")
        
        // Onboarding and Streak Status
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val CURRENT_STREAK = intPreferencesKey("current_streak")
        val LAST_ACTIVE_DATE = stringPreferencesKey("last_active_date")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_AVATAR_URI = stringPreferencesKey("user_avatar_uri")
        
        // Protection Settings
        val DAILY_PROTECTION_ENABLED = booleanPreferencesKey("daily_protection_enabled")
        val LAST_RESET_WEEK = intPreferencesKey("last_reset_week")

        // Weekly Leaderboard & Supabase Auth
        val LEADERBOARD_USER_ID = stringPreferencesKey("leaderboard_user_id")
        val LEADERBOARD_ACCESS_TOKEN = stringPreferencesKey("leaderboard_access_token")
        val LEADERBOARD_REFRESH_TOKEN = stringPreferencesKey("leaderboard_refresh_token")
        val LEADERBOARD_TOKEN_EXPIRES_AT = longPreferencesKey("leaderboard_token_expires_at")
        val LEADERBOARD_JOINED = booleanPreferencesKey("leaderboard_joined")
        val LEADERBOARD_ENABLED = booleanPreferencesKey("leaderboard_enabled")
        val LAST_LEADERBOARD_UPLOAD_AT = longPreferencesKey("last_leaderboard_upload_at")
        val LAST_HEARTBEAT_DAY = stringPreferencesKey("last_heartbeat_day")
        val LAST_UPLOADED_TOTAL = intPreferencesKey("last_uploaded_total")
        val LAST_UPLOADED_DATE = stringPreferencesKey("last_uploaded_date")
        val LEADERBOARD_REJOIN_BLOCKED_UNTIL_EPOCH_SEC = longPreferencesKey("leaderboard_rejoin_blocked_until_epoch_sec")
        val DISMISSED_RESULTS_WEEK_START = stringPreferencesKey("dismissed_results_week_start")
        val LAST_SEEN_CHAMPION_WEEK = stringPreferencesKey("last_seen_champion_week")
        val LAST_TRACKING_ACTIVE_DAY = stringPreferencesKey("last_tracking_active_day")
        val LAST_LEADERBOARD_ACTIVITY_MS = longPreferencesKey("last_leaderboard_activity_ms")
        val SHOW_INACTIVE_SIGNOUT_CARD = booleanPreferencesKey("show_inactive_signout_card")

        // Offline Leaderboard Cache
        val CACHE_CHAMPION_TOP5 = stringPreferencesKey("cache_champion_top5")
        val CACHE_DOOMSCROLLER_TOP5 = stringPreferencesKey("cache_doomscroller_top5")
        val CACHE_CHAMPION_FULL50 = stringPreferencesKey("cache_champion_full50")
        val CACHE_DOOMSCROLLER_FULL50 = stringPreferencesKey("cache_doomscroller_full50")
        val CACHE_HOME_HIGHLIGHTS = stringPreferencesKey("cache_home_highlights")
        val CACHE_LAST_WEEK_WINNERS = stringPreferencesKey("cache_last_week_winners")

        // App Updates
        val BETA_UPDATES_ENABLED = booleanPreferencesKey("betaUpdatesEnabled")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")

        // Long Scroll Alert & Focus Mode
        val LONG_SCROLL_ALERT_ENABLED = booleanPreferencesKey("long_scroll_alert_enabled")
        val FOCUS_MODE_ENABLED = booleanPreferencesKey("focus_mode_enabled")

        internal fun applyAutoSignOutPrefs(preferences: MutablePreferences) {
            preferences.remove(USER_NAME)
            preferences[LEADERBOARD_JOINED] = false
            preferences[LEADERBOARD_ENABLED] = true
            preferences[SHOW_INACTIVE_SIGNOUT_CARD] = true
            preferences.remove(LAST_LEADERBOARD_ACTIVITY_MS)
            preferences.remove(LAST_LEADERBOARD_UPLOAD_AT)
            preferences.remove(LAST_HEARTBEAT_DAY)
            preferences.remove(LAST_UPLOADED_TOTAL)
            preferences.remove(LAST_UPLOADED_DATE)
            preferences.remove(DISMISSED_RESULTS_WEEK_START)
            preferences.remove(CACHE_CHAMPION_TOP5)
            preferences.remove(CACHE_DOOMSCROLLER_TOP5)
            preferences.remove(CACHE_CHAMPION_FULL50)
            preferences.remove(CACHE_DOOMSCROLLER_FULL50)
            preferences.remove(CACHE_HOME_HIGHLIGHTS)
            preferences.remove(CACHE_LAST_WEEK_WINNERS)
        }

        internal fun applyClearAllLeaderboardPrefs(preferences: MutablePreferences) {
            preferences.remove(LEADERBOARD_USER_ID)
            preferences.remove(LEADERBOARD_ACCESS_TOKEN)
            preferences.remove(LEADERBOARD_REFRESH_TOKEN)
            preferences.remove(LEADERBOARD_TOKEN_EXPIRES_AT)
            preferences[LEADERBOARD_JOINED] = false
            preferences[LEADERBOARD_ENABLED] = true
            preferences[SHOW_INACTIVE_SIGNOUT_CARD] = false
            preferences.remove(LAST_LEADERBOARD_ACTIVITY_MS)
            preferences.remove(LAST_LEADERBOARD_UPLOAD_AT)
            preferences.remove(LAST_HEARTBEAT_DAY)
            preferences.remove(LAST_UPLOADED_TOTAL)
            preferences.remove(LAST_UPLOADED_DATE)
            preferences.remove(DISMISSED_RESULTS_WEEK_START)
            preferences.remove(CACHE_CHAMPION_TOP5)
            preferences.remove(CACHE_DOOMSCROLLER_TOP5)
            preferences.remove(CACHE_CHAMPION_FULL50)
            preferences.remove(CACHE_DOOMSCROLLER_FULL50)
            preferences.remove(CACHE_HOME_HIGHLIGHTS)
            preferences.remove(CACHE_LAST_WEEK_WINNERS)
        }
    }

    val userNameFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[USER_NAME] ?: "Scroly User"
    }

    val userAvatarUriFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[USER_AVATAR_URI] ?: ""
    }

    val dailyGoalFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[DAILY_GOAL] ?: 200
    }

    val dailyProtectionEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[DAILY_PROTECTION_ENABLED] ?: true
    }

    val notificationsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[NOTIFICATIONS_ENABLED] ?: true
    }

    val vibrationsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[VIBRATIONS_ENABLED] ?: true
    }

    val soundEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SOUND_ENABLED] ?: true
    }

    val overlayTransparencyFlow: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_TRANSPARENCY] ?: 0.85f
    }

    val overlayScaleFlow: Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[OVERLAY_SCALE] ?: 1.0f).coerceIn(0.7f, 1.6f)
    }

    val overlaySizeFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_SIZE] ?: 2 // Medium by default
    }

    val overlayLockedFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_LOCKED] ?: false
    }

    val overlayDarkThemeFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_DARK_THEME] ?: true
    }

    val overlayMinimizedFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_MINIMIZED] ?: false
    }

    val overlayXFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_X] ?: 100
    }

    val overlayYFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_Y] ?: 300
    }

    val overlayAutoHideFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_AUTO_HIDE] ?: false
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[ONBOARDING_COMPLETED] ?: false
    }

    val currentStreakFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[CURRENT_STREAK] ?: 0
    }

    val lastActiveDateFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[LAST_ACTIVE_DATE] ?: ""
    }

    suspend fun setDailyGoal(goal: Int) {
        context.dataStore.edit { preferences ->
            preferences[DAILY_GOAL] = goal
        }
        com.example.receiver.ScrollWidgetProvider.updateAllWidgets(context)
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setVibrationsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIBRATIONS_ENABLED] = enabled
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SOUND_ENABLED] = enabled
        }
    }

    suspend fun setOverlayTransparency(alpha: Float) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_TRANSPARENCY] = alpha
        }
    }

    suspend fun setOverlayScale(scale: Float) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_SCALE] = scale.coerceIn(0.7f, 1.6f)
        }
    }

    suspend fun setOverlaySize(size: Int) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_SIZE] = size
        }
    }

    suspend fun setOverlayLocked(locked: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_LOCKED] = locked
        }
    }

    suspend fun setOverlayDarkTheme(dark: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_DARK_THEME] = dark
        }
    }

    suspend fun setOverlayMinimized(minimized: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_MINIMIZED] = minimized
        }
    }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_X] = x
            preferences[OVERLAY_Y] = y
        }
    }

    suspend fun setOverlayAutoHide(autoHide: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_AUTO_HIDE] = autoHide
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun updateStreak(streak: Int, dateStr: String) {
        context.dataStore.edit { preferences ->
            preferences[CURRENT_STREAK] = streak
            preferences[LAST_ACTIVE_DATE] = dateStr
        }
    }

    suspend fun setDailyProtectionEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[DAILY_PROTECTION_ENABLED] = enabled
        }
    }

    suspend fun setUserName(name: String) {
        context.dataStore.edit { preferences ->
            preferences[USER_NAME] = name
        }
    }

    suspend fun setUserAvatarUri(uri: String) {
        context.dataStore.edit { preferences ->
            preferences[USER_AVATAR_URI] = uri
        }
    }

    val lastResetWeekFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[LAST_RESET_WEEK] ?: -1
    }

    suspend fun setLastResetWeek(week: Int) {
        context.dataStore.edit { preferences ->
            preferences[LAST_RESET_WEEK] = week
        }
    }

    val leaderboardJoinedFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[LEADERBOARD_JOINED] ?: false
    }

    val leaderboardEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[LEADERBOARD_ENABLED] ?: true
    }

    val lastLeaderboardUploadAtFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_LEADERBOARD_UPLOAD_AT] ?: 0L
    }

    val lastHeartbeatDayFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[LAST_HEARTBEAT_DAY] ?: ""
    }

    val lastUploadedTotalFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[LAST_UPLOADED_TOTAL] ?: 0
    }

    val lastUploadedDateFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[LAST_UPLOADED_DATE] ?: ""
    }

    val leaderboardRejoinBlockedUntilEpochSecFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LEADERBOARD_REJOIN_BLOCKED_UNTIL_EPOCH_SEC] ?: 0L
    }

    val dismissedResultsWeekStartFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[DISMISSED_RESULTS_WEEK_START] ?: ""
    }

    val lastSeenChampionWeekFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[LAST_SEEN_CHAMPION_WEEK] ?: ""
    }

    val lastTrackingActiveDayFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[LAST_TRACKING_ACTIVE_DAY] ?: ""
    }

    val lastLeaderboardActivityMsFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_LEADERBOARD_ACTIVITY_MS] ?: 0L
    }

    val showInactiveSignoutCardFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SHOW_INACTIVE_SIGNOUT_CARD] ?: false
    }

    suspend fun getLeaderboardAuthSnapshot(): LeaderboardAuthSnapshot {
        val prefs = context.dataStore.data.first()
        return LeaderboardAuthSnapshot(
            userId = prefs[LEADERBOARD_USER_ID].orEmpty(),
            accessToken = prefs[LEADERBOARD_ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[LEADERBOARD_REFRESH_TOKEN].orEmpty(),
            expiresAtEpochSec = prefs[LEADERBOARD_TOKEN_EXPIRES_AT] ?: 0L
        )
    }

    suspend fun saveLeaderboardAuthSnapshot(
        userId: String,
        accessToken: String,
        refreshToken: String,
        expiresAtEpochSec: Long
    ) {
        context.dataStore.edit { preferences ->
            preferences[LEADERBOARD_USER_ID] = userId
            preferences[LEADERBOARD_ACCESS_TOKEN] = accessToken
            preferences[LEADERBOARD_REFRESH_TOKEN] = refreshToken
            preferences[LEADERBOARD_TOKEN_EXPIRES_AT] = expiresAtEpochSec
        }
    }

    suspend fun setLeaderboardJoined(joined: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[LEADERBOARD_JOINED] = joined
        }
    }

    suspend fun setLeaderboardEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[LEADERBOARD_ENABLED] = enabled
        }
    }

    suspend fun setLastLeaderboardUploadAt(timestampMs: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_LEADERBOARD_UPLOAD_AT] = timestampMs
        }
    }

    suspend fun setLastHeartbeatDay(dayIso: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_HEARTBEAT_DAY] = dayIso
        }
    }

    suspend fun setLastUploadedScore(dateIso: String, total: Int) {
        context.dataStore.edit { preferences ->
            preferences[LAST_UPLOADED_DATE] = dateIso
            preferences[LAST_UPLOADED_TOTAL] = total
        }
    }

    suspend fun setLeaderboardRejoinBlockedUntilEpochSec(epochSec: Long) {
        context.dataStore.edit { preferences ->
            preferences[LEADERBOARD_REJOIN_BLOCKED_UNTIL_EPOCH_SEC] = epochSec
        }
    }

    suspend fun setDismissedResultsWeekStart(weekStart: String) {
        context.dataStore.edit { preferences ->
            preferences[DISMISSED_RESULTS_WEEK_START] = weekStart
        }
    }

    suspend fun getLastSeenChampionWeek(): String {
        return context.dataStore.data.first()[LAST_SEEN_CHAMPION_WEEK] ?: ""
    }

    suspend fun setLastSeenChampionWeek(weekStart: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_SEEN_CHAMPION_WEEK] = weekStart
        }
    }

    suspend fun getLastTrackingActiveDay(): String {
        return context.dataStore.data.first()[LAST_TRACKING_ACTIVE_DAY] ?: ""
    }

    suspend fun setLastTrackingActiveDay(dayIso: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_TRACKING_ACTIVE_DAY] = dayIso
        }
    }

    suspend fun getLastLeaderboardActivityMs(): Long {
        return context.dataStore.data.first()[LAST_LEADERBOARD_ACTIVITY_MS] ?: 0L
    }

    suspend fun setLastLeaderboardActivityMs(timestampMs: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_LEADERBOARD_ACTIVITY_MS] = timestampMs
        }
    }

    suspend fun setShowInactiveSignoutCard(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_INACTIVE_SIGNOUT_CARD] = show
        }
    }

    suspend fun getCachedJson(key: Preferences.Key<String>): String? {
        return context.dataStore.data.first()[key]
    }

    suspend fun saveCachedJson(key: Preferences.Key<String>, json: String) {
        context.dataStore.edit { preferences ->
            preferences[key] = json
        }
    }

    suspend fun clearLeaderboardSessionForAutoSignOut() {
        context.dataStore.edit { preferences ->
            applyAutoSignOutPrefs(preferences)
        }
    }

    suspend fun clearAllLeaderboardData() {
        context.dataStore.edit { preferences ->
            applyClearAllLeaderboardPrefs(preferences)
        }
    }

    val betaUpdatesEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[BETA_UPDATES_ENABLED] ?: false
    }

    val lastUpdateCheckMsFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_UPDATE_CHECK_MS] ?: 0L
    }

    suspend fun isBetaUpdatesEnabled(): Boolean {
        return context.dataStore.data.first()[BETA_UPDATES_ENABLED] ?: false
    }

    suspend fun setBetaUpdatesEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[BETA_UPDATES_ENABLED] = enabled
        }
    }

    suspend fun getLastUpdateCheckMs(): Long {
        return context.dataStore.data.first()[LAST_UPDATE_CHECK_MS] ?: 0L
    }

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_UPDATE_CHECK_MS] = timestampMs
        }
    }

    val longScrollAlertEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[LONG_SCROLL_ALERT_ENABLED] ?: true
    }

    suspend fun setLongScrollAlertEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[LONG_SCROLL_ALERT_ENABLED] = enabled
        }
    }

    val focusModeEnabledFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[FOCUS_MODE_ENABLED] ?: false
    }

    suspend fun setFocusModeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[FOCUS_MODE_ENABLED] = enabled
        }
    }
}

data class LeaderboardAuthSnapshot(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long
)
