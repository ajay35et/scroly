package com.example.leaderboard

import com.example.data.LeaderboardAuthSnapshot
import com.example.data.PreferencesManager
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

@JsonClass(generateAdapter = true)
internal data class SupabaseAuthUserJson(
    val id: String? = null
)

@JsonClass(generateAdapter = true)
internal data class SupabaseAuthResponseJson(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in") val expiresIn: Long? = null,
    @Json(name = "expires_at") val expiresAt: Long? = null,
    val user: SupabaseAuthUserJson? = null
)

@JsonClass(generateAdapter = true)
internal data class RefreshTokenRequestJson(
    @Json(name = "refresh_token") val refreshToken: String
)

class SupabaseAuth(
    private val httpClient: OkHttpClient,
    private val preferencesManager: PreferencesManager,
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    private val mutex = Mutex()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val authResponseAdapter = moshi.adapter(SupabaseAuthResponseJson::class.java)
    private val refreshRequestAdapter = moshi.adapter(RefreshTokenRequestJson::class.java)

    suspend fun ensureValidSession(forceRefresh: Boolean = false): ApiResult<AuthSession> {
        if (!SupabaseConfig.isConfigured) {
            return ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Leaderboard backend is not configured yet.")
        }

        return mutex.withLock {
            val snapshot = preferencesManager.getLeaderboardAuthSnapshot()
            val nowSec = System.currentTimeMillis() / 1000L

            if (!forceRefresh &&
                snapshot.accessToken.isNotBlank() &&
                snapshot.userId.isNotBlank() &&
                snapshot.expiresAtEpochSec > nowSec + 60L
            ) {
                return@withLock ApiResult.Success(snapshot.toSession())
            }

            if (snapshot.refreshToken.isNotBlank()) {
                when (val refreshed = performTokenRefresh(snapshot.refreshToken, snapshot.userId)) {
                    is ApiResult.Success -> return@withLock refreshed
                    is ApiResult.Error -> {
                        if (refreshed.code != ApiErrorCode.UNAUTHORIZED) {
                            return@withLock refreshed
                        }
                        // Refresh token invalid/revoked: fall through to fresh anonymous signup
                    }
                }
            }

            performAnonymousSignup()
        }
    }

    private suspend fun performAnonymousSignup(): ApiResult<AuthSession> = withContext(Dispatchers.IO) {
        try {
            val url = "${SupabaseConfig.supabaseUrl}/auth/v1/signup"
            val request = Request.Builder()
                .url(url)
                .header("apikey", SupabaseConfig.supabaseAnonKey)
                .header("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val code = if (response.code == 401 || response.code == 403) ApiErrorCode.UNAUTHORIZED else ApiErrorCode.SERVER
                    return@withContext ApiResult.Error(code, "Sign-in failed (HTTP ${response.code}).")
                }

                val parsed = authResponseAdapter.fromJson(raw)
                val accessToken = parsed?.accessToken.orEmpty()
                val refreshToken = parsed?.refreshToken.orEmpty()
                val userId = parsed?.user?.id.orEmpty()
                if (accessToken.isBlank() || userId.isBlank()) {
                    return@withContext ApiResult.Error(ApiErrorCode.SERVER, "Invalid auth response from server.")
                }

                val nowSec = System.currentTimeMillis() / 1000L
                val expiresAt = parsed?.expiresAt ?: (nowSec + (parsed?.expiresIn ?: 3600L))
                preferencesManager.saveLeaderboardAuthSnapshot(userId, accessToken, refreshToken, expiresAt)
                ApiResult.Success(AuthSession(userId, accessToken, refreshToken, expiresAt))
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorCode.NETWORK, "No internet connection.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorCode.UNKNOWN, "Unexpected sign-in error.")
        }
    }

    private suspend fun performTokenRefresh(
        refreshToken: String,
        existingUserId: String
    ): ApiResult<AuthSession> = withContext(Dispatchers.IO) {
        try {
            val url = "${SupabaseConfig.supabaseUrl}/auth/v1/token?grant_type=refresh_token"
            val bodyStr = refreshRequestAdapter.toJson(RefreshTokenRequestJson(refreshToken))
            val request = Request.Builder()
                .url(url)
                .header("apikey", SupabaseConfig.supabaseAnonKey)
                .header("Content-Type", "application/json")
                .post(bodyStr.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val code = if (response.code == 400 || response.code == 401 || response.code == 403) {
                        ApiErrorCode.UNAUTHORIZED
                    } else {
                        ApiErrorCode.SERVER
                    }
                    return@withContext ApiResult.Error(code, "Session refresh failed (HTTP ${response.code}).")
                }

                val parsed = authResponseAdapter.fromJson(raw)
                val accessToken = parsed?.accessToken.orEmpty()
                val nextRefreshToken = parsed?.refreshToken?.takeIf { it.isNotBlank() } ?: refreshToken
                val userId = parsed?.user?.id?.takeIf { it.isNotBlank() } ?: existingUserId
                if (accessToken.isBlank() || userId.isBlank()) {
                    return@withContext ApiResult.Error(ApiErrorCode.UNAUTHORIZED, "Invalid refreshed session.")
                }

                val nowSec = System.currentTimeMillis() / 1000L
                val expiresAt = parsed?.expiresAt ?: (nowSec + (parsed?.expiresIn ?: 3600L))
                preferencesManager.saveLeaderboardAuthSnapshot(userId, accessToken, nextRefreshToken, expiresAt)
                ApiResult.Success(AuthSession(userId, accessToken, nextRefreshToken, expiresAt))
            }
        } catch (_: IOException) {
            ApiResult.Error(ApiErrorCode.NETWORK, "No internet connection.")
        } catch (_: Exception) {
            ApiResult.Error(ApiErrorCode.UNKNOWN, "Session refresh error.")
        }
    }

    private fun LeaderboardAuthSnapshot.toSession(): AuthSession {
        return AuthSession(
            userId = userId,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAtEpochSec
        )
    }
}
