package com.example.leaderboard

import androidx.datastore.preferences.core.Preferences
import com.example.data.PreferencesManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LeaderboardRepository(
    private val api: LeaderboardApi,
    private val preferencesManager: PreferencesManager,
    moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    private val snapshotAdapter = moshi.adapter(LeaderboardSnapshot::class.java)
    private val highlightsAdapter = moshi.adapter(HomeHighlights::class.java)

    private val cacheMutex = Mutex()
    private val top5Cache = mutableMapOf<LeaderboardBoard, LeaderboardSnapshot>()
    private val full50Cache = mutableMapOf<LeaderboardBoard, LeaderboardSnapshot>()
    private var homeHighlightsCache: HomeHighlights? = null

    companion object {
        private const val FULL_50_CACHE_MS = 60_000L
        private const val HOME_CACHE_MS = 5 * 60_000L
        private val NICKNAME_REGEX = Regex("^[A-Za-z0-9 _]+$")

        fun validateNickname(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.length !in 2..16) {
                return "Name must be 2 to 16 characters."
            }
            if (!NICKNAME_REGEX.matches(trimmed)) {
                return "Use only letters, numbers, spaces, or underscores."
            }
            return null
        }

        fun isDefaultPlaceholderName(name: String): Boolean {
            val t = name.trim()
            return t.isBlank() ||
                t.equals("Scroly", ignoreCase = true) ||
                t.equals("Scroly User", ignoreCase = true) ||
                t.equals("You", ignoreCase = true)
        }
    }

    suspend fun joinLeaderboard(
        rawNickname: String,
        syncManager: LeaderboardSyncManager? = null
    ): ApiResult<String> {
        val trimmed = rawNickname.trim()
        validateNickname(trimmed)?.let { err ->
            return ApiResult.Error(ApiErrorCode.INVALID_NAME, err)
        }
        if (!SupabaseConfig.isConfigured) {
            return ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Supabase keys are not configured yet.")
        }

        when (val sessionRes = api.ensureSession()) {
            is ApiResult.Error -> return sessionRes
            is ApiResult.Success -> Unit
        }

        return when (val nameRes = api.setDisplayName(trimmed)) {
            is ApiResult.Success -> {
                preferencesManager.setUserName(trimmed)
                preferencesManager.setLeaderboardJoined(true)
                preferencesManager.setLeaderboardEnabled(true)
                syncManager?.markDirtyAndUploadNow()
                ApiResult.Success(trimmed)
            }
            is ApiResult.Error -> nameRes
        }
    }

    suspend fun changeDisplayName(rawNickname: String): ApiResult<String> {
        val trimmed = rawNickname.trim()
        val isJoined = preferencesManager.leaderboardJoinedFlow.first()

        if (!isJoined || !SupabaseConfig.isConfigured) {
            if (trimmed.isNotBlank()) {
                preferencesManager.setUserName(trimmed)
            }
            return ApiResult.Success(trimmed)
        }

        validateNickname(trimmed)?.let { err ->
            return ApiResult.Error(ApiErrorCode.INVALID_NAME, err)
        }

        val currentName = preferencesManager.userNameFlow.first().trim()
        if (currentName == trimmed) {
            return ApiResult.Success(trimmed)
        }

        return when (val res = api.setDisplayName(trimmed)) {
            is ApiResult.Success -> {
                preferencesManager.setUserName(trimmed)
                invalidateInMemoryCaches()
                ApiResult.Success(trimmed)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun setLeaderboardVisibility(enabled: Boolean): ApiResult<Boolean> {
        preferencesManager.setLeaderboardEnabled(enabled)
        val isJoined = preferencesManager.leaderboardJoinedFlow.first()
        if (!isJoined || !SupabaseConfig.isConfigured) {
            return ApiResult.Success(enabled)
        }
        return when (val res = api.setLeaderboardEnabled(enabled)) {
            is ApiResult.Success -> {
                invalidateInMemoryCaches()
                ApiResult.Success(enabled)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun deleteMyLeaderboardData(syncManager: LeaderboardSyncManager? = null): ApiResult<Unit> {
        val isJoined = preferencesManager.leaderboardJoinedFlow.first()
        if (isJoined && SupabaseConfig.isConfigured) {
            when (val res = api.deleteMyData()) {
                is ApiResult.Error -> {
                    if (res.code != ApiErrorCode.NOT_CONFIGURED && res.code != ApiErrorCode.UNAUTHORIZED) {
                        return res
                    }
                }
                is ApiResult.Success -> Unit
            }
        }
        syncManager?.resetState()
        preferencesManager.clearAllLeaderboardData()
        invalidateInMemoryCaches()
        return ApiResult.Success(Unit)
    }

    suspend fun getCachedTop5(board: LeaderboardBoard): LeaderboardSnapshot? {
        cacheMutex.withLock {
            top5Cache[board]?.let { return it }
        }
        val key = top5CacheKey(board)
        val loaded = readSnapshotFromDisk(key) ?: return null
        cacheMutex.withLock {
            top5Cache[board] = loaded
        }
        return loaded
    }

    suspend fun fetchTop5(board: LeaderboardBoard): Pair<LeaderboardSnapshot?, ApiResult<LeaderboardSnapshot>> {
        val cached = getCachedTop5(board)
        if (!SupabaseConfig.isConfigured) {
            return cached to ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Leaderboard backend not configured.")
        }

        return when (val res = api.getLeaderboard(board, 5)) {
            is ApiResult.Success -> {
                val snapshot = LeaderboardSnapshot(
                    board = board.rpcValue,
                    rows = res.data,
                    fetchedAtMs = System.currentTimeMillis()
                )
                cacheMutex.withLock { top5Cache[board] = snapshot }
                writeSnapshotToDisk(top5CacheKey(board), snapshot)
                snapshot to ApiResult.Success(snapshot)
            }
            is ApiResult.Error -> cached to res
        }
    }

    suspend fun fetchFull50(
        board: LeaderboardBoard,
        forceRefresh: Boolean = false
    ): Pair<LeaderboardSnapshot?, ApiResult<LeaderboardSnapshot>> {
        val now = System.currentTimeMillis()
        val cachedMemory = cacheMutex.withLock { full50Cache[board] }
        if (!forceRefresh && cachedMemory != null && now - cachedMemory.fetchedAtMs < FULL_50_CACHE_MS) {
            return cachedMemory to ApiResult.Success(cachedMemory)
        }

        val diskCached = cachedMemory ?: readSnapshotFromDisk(full50CacheKey(board))
        if (!SupabaseConfig.isConfigured) {
            return diskCached to ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Leaderboard backend not configured.")
        }

        return when (val res = api.getLeaderboard(board, 50)) {
            is ApiResult.Success -> {
                val snapshot = LeaderboardSnapshot(
                    board = board.rpcValue,
                    rows = res.data,
                    fetchedAtMs = System.currentTimeMillis()
                )
                cacheMutex.withLock { full50Cache[board] = snapshot }
                writeSnapshotToDisk(full50CacheKey(board), snapshot)
                snapshot to ApiResult.Success(snapshot)
            }
            is ApiResult.Error -> diskCached to res
        }
    }

    suspend fun getCachedHomeHighlights(): HomeHighlights? {
        cacheMutex.withLock {
            homeHighlightsCache?.let { return it }
        }
        val raw = preferencesManager.getCachedJson(PreferencesManager.CACHE_HOME_HIGHLIGHTS) ?: return null
        val parsed = try {
            highlightsAdapter.fromJson(raw)
        } catch (_: Exception) {
            null
        } ?: return null
        cacheMutex.withLock {
            homeHighlightsCache = parsed
        }
        return parsed
    }

    suspend fun fetchHomeHighlights(forceRefresh: Boolean = false): Pair<HomeHighlights?, ApiResult<HomeHighlights>> {
        val cached = getCachedHomeHighlights()
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && now - cached.fetchedAtMs < HOME_CACHE_MS) {
            return cached to ApiResult.Success(cached)
        }

        val isJoined = preferencesManager.leaderboardJoinedFlow.first()
        if (!isJoined || !SupabaseConfig.isConfigured) {
            return cached to ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Join the weekly leaderboard")
        }

        val doomRes = api.getLeaderboard(LeaderboardBoard.DOOMSCROLLER, 5)
        val champRes = api.getLeaderboard(LeaderboardBoard.CHAMPION, 5)

        if (doomRes is ApiResult.Error && champRes is ApiResult.Error) {
            return cached to doomRes
        }

        val topDoom = (doomRes as? ApiResult.Success)?.data?.firstOrNull() ?: cached?.topDoomscroller
        val topChamp = (champRes as? ApiResult.Success)?.data?.firstOrNull() ?: cached?.topChampion

        val updated = HomeHighlights(
            topDoomscroller = topDoom,
            topChampion = topChamp,
            fetchedAtMs = System.currentTimeMillis()
        )
        cacheMutex.withLock { homeHighlightsCache = updated }
        try {
            preferencesManager.saveCachedJson(
                PreferencesManager.CACHE_HOME_HIGHLIGHTS,
                highlightsAdapter.toJson(updated)
            )
        } catch (_: Exception) {
        }
        return updated to ApiResult.Success(updated)
    }

    suspend fun submitCount(
        total: Int,
        instagram: Int,
        youtube: Int,
        facebook: Int,
        trackingActive: Boolean
    ): ApiResult<Unit> {
        return api.submitTodayCount(
            total = total,
            instagram = instagram,
            youtube = youtube,
            facebook = facebook,
            trackingActive = trackingActive
        )
    }

    private suspend fun invalidateInMemoryCaches() {
        cacheMutex.withLock {
            top5Cache.clear()
            full50Cache.clear()
            homeHighlightsCache = null
        }
    }

    private fun top5CacheKey(board: LeaderboardBoard): Preferences.Key<String> = when (board) {
        LeaderboardBoard.CHAMPION -> PreferencesManager.CACHE_CHAMPION_TOP5
        LeaderboardBoard.DOOMSCROLLER -> PreferencesManager.CACHE_DOOMSCROLLER_TOP5
    }

    private fun full50CacheKey(board: LeaderboardBoard): Preferences.Key<String> = when (board) {
        LeaderboardBoard.CHAMPION -> PreferencesManager.CACHE_CHAMPION_FULL50
        LeaderboardBoard.DOOMSCROLLER -> PreferencesManager.CACHE_DOOMSCROLLER_FULL50
    }

    private suspend fun readSnapshotFromDisk(key: Preferences.Key<String>): LeaderboardSnapshot? {
        val raw = preferencesManager.getCachedJson(key) ?: return null
        return try {
            snapshotAdapter.fromJson(raw)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun writeSnapshotToDisk(key: Preferences.Key<String>, snapshot: LeaderboardSnapshot) {
        try {
            preferencesManager.saveCachedJson(key, snapshotAdapter.toJson(snapshot))
        } catch (_: Exception) {
        }
    }
}
