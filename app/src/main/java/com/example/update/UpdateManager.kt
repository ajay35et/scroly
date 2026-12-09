package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class UpdateInfo(
    val versionName: String,
    val tagName: String,
    val changelog: String,
    val apkUrl: String,
    val apkSizeBytes: Long
) {
    val formattedSizeMb: String
        get() {
            val mb = apkSizeBytes.toDouble() / (1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f", mb)
        }
}

sealed class DownloadState {
    data object Idle : DownloadState()
    data class Downloading(val progress: Float) : DownloadState()
    data class Ready(val file: File) : DownloadState()
    data class Failed(val message: String) : DownloadState()
}

object UpdateManager {

    private const val TAG = "UpdateManager"
    private const val PREFS_NAME = "scroly_update_prefs"
    private const val KEY_POSTPONED_VERSION = "postponed_version"
    private const val UPDATES_DIR = "updates"
    private const val USER_AGENT = "Scroly-Android"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var checkInProgress: Boolean = false

    private var downloadJob: Job? = null

    private val _update = MutableStateFlow<UpdateInfo?>(null)
    val update: StateFlow<UpdateInfo?> = _update.asStateFlow()

    private val _showPopup = MutableStateFlow(false)
    val showPopup: StateFlow<Boolean> = _showPopup.asStateFlow()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun checkForUpdate() {
        val ctx = appContext ?: return
        if (checkInProgress) return
        if (GITHUB_REPO.isBlank() || !GITHUB_REPO.contains("/")) return

        checkInProgress = true
        scope.launch {
            try {
                val url = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", USER_AGENT)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.d(TAG, "Latest release check returned HTTP ${response.code}")
                        return@use
                    }

                    val rawBody = response.body?.string().orEmpty()
                    if (rawBody.isBlank()) return@use

                    val json = JSONObject(rawBody)
                    val tagName = json.optString("tag_name", "").trim()
                    val cleanRemoteVersion = cleanVersion(tagName)
                    if (cleanRemoteVersion.isEmpty()) return@use

                    val installedVersion = cleanVersion(BuildConfig.VERSION_NAME)
                    if (!isRemoteVersionNewer(cleanRemoteVersion, installedVersion)) {
                        clearPostponedVersion(ctx)
                        cleanupCachedApks(ctx, keepFileName = null)
                        _update.value = null
                        _showPopup.value = false
                        if (_download.value !is DownloadState.Downloading) {
                            _download.value = DownloadState.Idle
                        }
                        return@use
                    }

                    val assets = json.optJSONArray("assets") ?: return@use
                    var apkUrl: String? = null
                    var apkSize = 0L
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        val downloadUrl = asset.optString("browser_download_url", "")
                        if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                            apkUrl = downloadUrl
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }

                    if (apkUrl.isNullOrBlank()) {
                        Log.d(TAG, "Release $tagName has no APK asset")
                        return@use
                    }

                    val changelog = json.optString("body", "").trim()
                    val info = UpdateInfo(
                        versionName = cleanRemoteVersion,
                        tagName = tagName,
                        changelog = changelog,
                        apkUrl = apkUrl,
                        apkSizeBytes = apkSize
                    )

                    val targetFile = targetApkFile(ctx, cleanRemoteVersion)
                    cleanupCachedApks(ctx, keepFileName = targetFile.name)

                    if (_download.value !is DownloadState.Downloading) {
                        if (isCompleteFile(targetFile, apkSize)) {
                            _download.value = DownloadState.Ready(targetFile)
                        } else {
                            _download.value = DownloadState.Idle
                        }
                    }

                    _update.value = info
                    val postponed = getPostponedVersion(ctx)
                    if (postponed != cleanRemoteVersion) {
                        _showPopup.value = true
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to check for updates: ${e.message}")
            } finally {
                checkInProgress = false
            }
        }
    }

    fun startDownload() {
        val ctx = appContext ?: return
        val info = _update.value ?: return
        if (_download.value is DownloadState.Downloading) return

        val targetFile = targetApkFile(ctx, info.versionName)
        if (isCompleteFile(targetFile, info.apkSizeBytes)) {
            _download.value = DownloadState.Ready(targetFile)
            install(targetFile)
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch {
            val updatesDir = File(ctx.cacheDir, UPDATES_DIR).apply { mkdirs() }
            val partFile = File(updatesDir, "${targetFile.name}.part")
            try {
                _download.value = DownloadState.Downloading(0f)
                if (partFile.exists()) {
                    partFile.delete()
                }

                val request = Request.Builder()
                    .url(info.apkUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        _download.value = DownloadState.Failed("Download failed (HTTP ${response.code}).")
                        return@use
                    }

                    val body = response.body
                    if (body == null) {
                        _download.value = DownloadState.Failed("Empty download response.")
                        return@use
                    }

                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
                    var downloadedBytes = 0L
                    var lastEmitTime = 0L
                    var lastProgress = -1f

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                if (totalBytes > 0L) {
                                    val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    val now = System.currentTimeMillis()
                                    if (progress - lastProgress >= 0.01f || now - lastEmitTime >= 120L || progress >= 1f) {
                                        lastProgress = progress
                                        lastEmitTime = now
                                        _download.value = DownloadState.Downloading(progress)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (info.apkSizeBytes > 0L && partFile.length() != info.apkSizeBytes) {
                        partFile.delete()
                        _download.value = DownloadState.Failed("Download incomplete. Please try again.")
                        return@use
                    }

                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }

                    _download.value = DownloadState.Ready(targetFile)
                    withContext(Dispatchers.Main) {
                        install(targetFile)
                    }
                }
            } catch (e: CancellationException) {
                partFile.delete()
                throw e
            } catch (e: Exception) {
                partFile.delete()
                Log.e(TAG, "APK download error", e)
                _download.value = DownloadState.Failed(
                    e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Download failed. Please try again."
                )
            }
        }
    }

    fun install(file: File) {
        val ctx = appContext ?: return
        if (!file.exists() || file.length() <= 0L) {
            _download.value = DownloadState.Failed("Update file missing. Tap Try again to re-download.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
            _download.value = DownloadState.Ready(file)
            try {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(settingsIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to open unknown sources settings", e)
                _download.value = DownloadState.Failed("Allow installing unknown apps in Settings, then tap Install.")
            }
            return
        }

        try {
            val authority = "${ctx.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(ctx, authority, file)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(installIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to launch package installer", e)
            _download.value = DownloadState.Failed("Could not open installer. Please try again.")
        }
    }

    fun later() {
        _showPopup.value = false
        val ctx = appContext ?: return
        val version = _update.value?.versionName ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_POSTPONED_VERSION, version)
            .apply()
    }

    fun reopenPopup() {
        if (_update.value != null) {
            _showPopup.value = true
        }
    }

    internal fun isRemoteVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersion)
        val currentParts = parseVersionParts(currentVersion)
        val maxLen = max(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        val cleaned = cleanVersion(version)
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split(".").map { segment ->
            val numericPrefix = segment.takeWhile { it.isDigit() }
            numericPrefix.toIntOrNull() ?: 0
        }
    }

    private fun cleanVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").trim()
    }

    private fun targetApkFile(ctx: Context, versionName: String): File {
        val safeVersion = versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dir = File(ctx.cacheDir, UPDATES_DIR)
        return File(dir, "scroly-$safeVersion.apk")
    }

    private fun isCompleteFile(file: File, expectedSizeBytes: Long): Boolean {
        if (!file.exists()) return false
        val len = file.length()
        if (len <= 0L) return false
        return if (expectedSizeBytes > 0L) len == expectedSizeBytes else true
    }

    private fun getPostponedVersion(ctx: Context): String? {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_POSTPONED_VERSION, null)
    }

    private fun clearPostponedVersion(ctx: Context) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_POSTPONED_VERSION)
            .apply()
    }

    private fun cleanupCachedApks(ctx: Context, keepFileName: String?) {
        val dir = File(ctx.cacheDir, UPDATES_DIR)
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (keepFileName == null || (file.name != keepFileName && file.name != "$keepFileName.part")) {
                file.delete()
            }
        }
    }
}
