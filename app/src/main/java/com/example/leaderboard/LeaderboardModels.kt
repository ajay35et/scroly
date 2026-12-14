package com.example.leaderboard

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class LeaderboardBoard(val rpcValue: String) {
    CHAMPION("champion"),
    DOOMSCROLLER("doomscroller")
}

@JsonClass(generateAdapter = true)
data class LeaderboardRow(
    val rank: Int,
    @Json(name = "display_name") val displayName: String,
    val total: Int,
    @Json(name = "is_me") val isMe: Boolean
)

@JsonClass(generateAdapter = true)
data class LeaderboardSnapshot(
    val board: String,
    val rows: List<LeaderboardRow>,
    val fetchedAtMs: Long
)

@JsonClass(generateAdapter = true)
data class HomeHighlights(
    val topDoomscroller: LeaderboardRow? = null,
    val topChampion: LeaderboardRow? = null,
    val fetchedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class WeekWinnerRow(
    val board: String,
    @Json(name = "display_name") val displayName: String,
    val total: Int,
    @Json(name = "is_me") val isMe: Boolean,
    @Json(name = "week_start") val weekStart: String
)

@JsonClass(generateAdapter = true)
data class LastWeekWinners(
    val weekStart: String,
    val champion: WeekWinnerRow? = null,
    val doomscroller: WeekWinnerRow? = null,
    val fetchedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class MyLeaderboardProfileResponse(
    val exists: Boolean = false,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "leaderboard_enabled") val leaderboardEnabled: Boolean = false
)

data class AuthSession(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long
)

enum class ApiErrorCode {
    NOT_CONFIGURED,
    NETWORK,
    UNAUTHORIZED,
    NAME_COOLDOWN,
    REJOIN_BLOCKED,
    INVALID_NAME,
    SERVER,
    UNKNOWN
}

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val code: ApiErrorCode,
        val message: String,
        val daysLeft: Int? = null,
        val blockedUntilEpochSec: Long? = null
    ) : ApiResult<Nothing>()
}

data class LeaderboardLoadState(
    val rows: List<LeaderboardRow> = emptyList(),
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedMs: Long = 0L
)
