package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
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
}
