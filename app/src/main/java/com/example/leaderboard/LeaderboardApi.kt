package com.example.leaderboard

import com.example.data.PreferencesManager
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
internal data class SetDisplayNameRpcBody(
    @Json(name = "p_name") val name: String
)

@JsonClass(generateAdapter = true)
internal data class SetLeaderboardEnabledRpcBody(
    @Json(name = "p_enabled") val enabled: Boolean
)

@JsonClass(generateAdapter = true)
internal data class SubmitTodayCountRpcBody(
    @Json(name = "p_total") val total: Int,
    @Json(name = "p_instagram") val instagram: Int,
    @Json(name = "p_youtube") val youtube: Int,
    @Json(name = "p_facebook") val facebook: Int,
    @Json(name = "p_tracking_active") val trackingActive: Boolean
)

@JsonClass(generateAdapter = true)
internal data class GetLeaderboardRpcBody(
    @Json(name = "p_board") val board: String,
    @Json(name = "p_limit") val limit: Int
)

@JsonClass(generateAdapter = true)
internal data class SupabaseErrorJson(
    val code: String? = null,
    val message: String? = null,
    val details: String? = null,
    val hint: String? = null
)

@JsonClass(generateAdapter = true)
internal data class SubmitTodayCountRpcResponse(
    val ok: Boolean = true,
    val stored: Boolean = true,
    val reason: String? = null
)

@JsonClass(generateAdapter = true)
internal data class GetWeekWinnersRpcBody(
    @Json(name = "p_weeks_ago") val weeksAgo: Int = 1
)

@JsonClass(generateAdapter = true)
internal data class DeleteMyDataRpcResponse(
    val ok: Boolean = true,
    @Json(name = "blocked_until") val blockedUntil: String? = null
)

sealed class SubmitCountStatus {
    data object Stored : SubmitCountStatus()
    data class NotStored(val reason: String) : SubmitCountStatus()
}

class LeaderboardApi(
    preferencesManager: PreferencesManager,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build(),
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    private val auth = SupabaseAuth(httpClient, preferencesManager, moshi)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val setNameBodyAdapter = moshi.adapter(SetDisplayNameRpcBody::class.java)
    private val setEnabledBodyAdapter = moshi.adapter(SetLeaderboardEnabledRpcBody::class.java)
    private val submitCountBodyAdapter = moshi.adapter(SubmitTodayCountRpcBody::class.java)
    private val submitCountResponseAdapter = moshi.adapter(SubmitTodayCountRpcResponse::class.java)
    private val getLeaderboardBodyAdapter = moshi.adapter(GetLeaderboardRpcBody::class.java)
    private val getWeekWinnersBodyAdapter = moshi.adapter(GetWeekWinnersRpcBody::class.java)
    private val deleteMyDataResponseAdapter = moshi.adapter(DeleteMyDataRpcResponse::class.java)
    private val myProfileResponseAdapter = moshi.adapter(MyLeaderboardProfileResponse::class.java)
    private val errorAdapter = moshi.adapter(SupabaseErrorJson::class.java)
    private val leaderboardListAdapter = moshi.adapter<List<LeaderboardRow>>(
        Types.newParameterizedType(List::class.java, LeaderboardRow::class.java)
    )
    private val weekWinnersListAdapter = moshi.adapter<List<WeekWinnerRow>>(
        Types.newParameterizedType(List::class.java, WeekWinnerRow::class.java)
    )

    suspend fun ensureSession(): ApiResult<AuthSession> = auth.ensureValidSession(false)

    suspend fun setDisplayName(name: String): ApiResult<String> {
        val body = setNameBodyAdapter.toJson(SetDisplayNameRpcBody(name))
        return when (val res = executeRpc("set_display_name", body)) {
            is ApiResult.Success -> ApiResult.Success(name.trim())
            is ApiResult.Error -> res
        }
    }

    suspend fun setLeaderboardEnabled(enabled: Boolean): ApiResult<Boolean> {
        val body = setEnabledBodyAdapter.toJson(SetLeaderboardEnabledRpcBody(enabled))
        return when (val res = executeRpc("set_leaderboard_enabled", body)) {
            is ApiResult.Success -> ApiResult.Success(enabled)
            is ApiResult.Error -> res
        }
    }

    suspend fun submitTodayCount(
        total: Int,
        instagram: Int,
        youtube: Int,
        facebook: Int,
        trackingActive: Boolean
    ): ApiResult<SubmitCountStatus> {
        val body = submitCountBodyAdapter.toJson(
            SubmitTodayCountRpcBody(
                total = total.coerceIn(0, 3000),
                instagram = instagram.coerceIn(0, 3000),
                youtube = youtube.coerceIn(0, 3000),
                facebook = facebook.coerceIn(0, 3000),
                trackingActive = trackingActive
            )
        )
        return when (val res = executeRpc("submit_today_count", body)) {
            is ApiResult.Success -> {
                val parsed = try {
                    if (res.data.isBlank()) null else submitCountResponseAdapter.fromJson(res.data)
                } catch (_: Exception) {
                    null
                }
                val status = when {
                    parsed != null && !parsed.stored -> {
                        SubmitCountStatus.NotStored(parsed.reason.orEmpty().ifBlank { "rate_limited" })
                    }
                    parsed == null && res.data.contains("\"stored\":false", ignoreCase = true) -> {
                        SubmitCountStatus.NotStored("rate_limited")
                    }
                    else -> SubmitCountStatus.Stored
                }
                ApiResult.Success(status)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun getLeaderboard(board: LeaderboardBoard, limit: Int): ApiResult<List<LeaderboardRow>> {
        val clampedLimit = limit.coerceIn(1, 50)
        val body = getLeaderboardBodyAdapter.toJson(GetLeaderboardRpcBody(board.rpcValue, clampedLimit))
        return when (val res = executeRpc("get_leaderboard", body)) {
            is ApiResult.Success -> {
                try {
                    val rows = leaderboardListAdapter.fromJson(res.data).orEmpty()
                    ApiResult.Success(rows)
                } catch (_: Exception) {
                    ApiResult.Error(ApiErrorCode.SERVER, "Unable to parse leaderboard data.")
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun getWeekWinners(weeksAgo: Int = 1): ApiResult<List<WeekWinnerRow>> {
        val clamped = weeksAgo.coerceIn(1, 4)
        val body = getWeekWinnersBodyAdapter.toJson(GetWeekWinnersRpcBody(clamped))
        return when (val res = executeRpc("get_week_winners", body)) {
            is ApiResult.Success -> {
                try {
                    val rows = weekWinnersListAdapter.fromJson(res.data).orEmpty()
                    ApiResult.Success(rows)
                } catch (_: Exception) {
                    ApiResult.Error(ApiErrorCode.SERVER, "Unable to parse weekly winners.")
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun getMyLeaderboardProfile(): ApiResult<MyLeaderboardProfileResponse> {
        return when (val res = executeRpc("get_my_leaderboard_profile", "{}")) {
            is ApiResult.Success -> {
                try {
                    val parsed = if (res.data.isBlank()) null else myProfileResponseAdapter.fromJson(res.data)
                    if (parsed != null) {
                        ApiResult.Success(parsed)
                    } else {
                        ApiResult.Error(ApiErrorCode.SERVER, "Unable to parse leaderboard profile.")
                    }
                } catch (_: Exception) {
                    ApiResult.Error(ApiErrorCode.SERVER, "Unable to parse leaderboard profile.")
                }
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun deleteMyData(): ApiResult<Long?> {
        return when (val res = executeRpc("delete_my_leaderboard_data", "{}")) {
            is ApiResult.Success -> {
                val parsed = try {
                    if (res.data.isBlank()) null else deleteMyDataResponseAdapter.fromJson(res.data)
                } catch (_: Exception) {
                    null
                }
                val blockedUntilSec = parsed?.blockedUntil?.let { parseIsoTimestampToEpochSec(it) }
                ApiResult.Success(blockedUntilSec)
            }
            is ApiResult.Error -> res
        }
    }

    private suspend fun executeRpc(functionName: String, bodyJson: String): ApiResult<String> {
        if (!SupabaseConfig.isConfigured) {
            return ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Leaderboard is not configured yet.")
        }

        val sessionResult = auth.ensureValidSession(false)
        val session = when (sessionResult) {
            is ApiResult.Success -> sessionResult.data
            is ApiResult.Error -> return sessionResult
        }

        val firstAttempt = postRpc(functionName, bodyJson, session.accessToken)
        if (firstAttempt is ApiResult.Error && firstAttempt.code == ApiErrorCode.UNAUTHORIZED) {
            val refreshed = auth.ensureValidSession(true)
            if (refreshed is ApiResult.Success) {
                return postRpc(functionName, bodyJson, refreshed.data.accessToken)
            }
        }
        return firstAttempt
    }

    private suspend fun postRpc(
        functionName: String,
        bodyJson: String,
        accessToken: String
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            val url = "${SupabaseConfig.supabaseUrl}/rest/v1/rpc/$functionName"
            val request = Request.Builder()
                .url(url)
                .header("apikey", SupabaseConfig.supabaseAnonKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .post(bodyJson.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext ApiResult.Success(raw)
                }

                if (response.code == 401) {
                    return@withContext ApiResult.Error(ApiErrorCode.UNAUTHORIZED, "Session expired.")
                }

                val parsedError = try {
                    errorAdapter.fromJson(raw)
                } catch (_: Exception) {
                    null
                }
                val msg = parsedError?.message.orEmpty().ifBlank { raw }

                if (msg.contains("REJOIN_BLOCKED", ignoreCase = true)) {
                    val epochMatch = Regex("""REJOIN_BLOCKED\D*(\d+)""", RegexOption.IGNORE_CASE).find(msg)
                    val blockedUntilSec = epochMatch?.groupValues?.getOrNull(1)?.toLongOrNull()
                    return@withContext ApiResult.Error(
                        code = ApiErrorCode.REJOIN_BLOCKED,
                        message = "Wait for next week's battle 🕒",
                        blockedUntilEpochSec = blockedUntilSec
                    )
                }

                if (msg.contains("NAME_COOLDOWN", ignoreCase = true)) {
                    val daysMatch = Regex("""NAME_COOLDOWN\D*(\d+)""", RegexOption.IGNORE_CASE).find(msg)
                    val days = daysMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 7
                    val dayWord = if (days == 1) "day" else "days"
                    return@withContext ApiResult.Error(
                        code = ApiErrorCode.NAME_COOLDOWN,
                        message = "You can change your name again in $days $dayWord",
                        daysLeft = days
                    )
                }

                if (msg.contains("INVALID_NAME", ignoreCase = true)) {
                    val clean = msg.substringAfter("INVALID_NAME:", "Invalid nickname.").trim()
                    return@withContext ApiResult.Error(ApiErrorCode.INVALID_NAME, clean)
                }

                ApiResult.Error(
                    ApiErrorCode.SERVER,
                    msg.ifBlank { "Server error (HTTP ${response.code})." }
                )
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorCode.NETWORK, "No internet connection.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorCode.UNKNOWN, "Unexpected network error.")
        }
    }

    private fun parseIsoTimestampToEpochSec(raw: String): Long? {
        val trimmed = raw.trim()
        val match = Regex("""^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})$""")
            .find(trimmed) ?: return null
        val base = match.groupValues[1]
        val rawOffset = match.groupValues[2]
        val normalizedOffset = when {
            rawOffset == "Z" -> "+0000"
            rawOffset.contains(":") -> rawOffset.replace(":", "")
            else -> rawOffset
        }
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse("$base$normalizedOffset")?.time?.div(1000L)
        } catch (_: Exception) {
            null
        }
    }
}
