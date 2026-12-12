package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.ScrollApplication
import com.example.data.PreferencesManager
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
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class UpdateInfo(
    val versionName: String,
    val tagName: String,
    val changelog: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val isPrerelease: Boolean = false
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

sealed class UpdateCheckOutcome {
    data class UpdateFound(val info: UpdateInfo) : UpdateCheckOutcome()
    data object UpToDate : UpdateCheckOutcome()
    data class Failed(val message: String) : UpdateCheckOutcome()
    data object SkippedRateLimit : UpdateCheckOutcome()
}

object UpdateManager {

    private const val TAG = "UpdateManager"
    private const val PREFS_NAME = "scroly_update_prefs"
    private const val KEY_POSTPONED_VERSION = "postponed_version"
    private const val KEY_POSTPONED_DATE = "postponed_date"
    private const val UPDATES_DIR = "updates"
    private const val USER_AGENT = "Scroly-Android"
    private const val CHECK_THROTTLE_MS = 2L * 60L * 1000L
    private val DATE_REGEX = Regex("""\d{4}-\d{2}-\d{2}""")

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

    @Volatile
    private var lastCheckStartedAtMs: Long = 0L

    private var downloadJob: Job? = null

    private val _update = MutableStateFlow<UpdateInfo?>(null)
    val update: StateFlow<UpdateInfo?> = _update.asStateFlow()

    private val _showPopup = MutableStateFlow(false)
    val showPopup: StateFlow<Boolean> = _showPopup.asStateFlow()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun getPreferencesManager(ctx: Context): PreferencesManager {
        return (ctx.applicationContext as? ScrollApplication)?.preferencesManager
            ?: PreferencesManager(ctx.applicationContext)
    }

    private suspend fun notifyOutcome(
        onFinished: ((UpdateCheckOutcome) -> Unit)?,
        outcome: UpdateCheckOutcome
    ) {
        if (onFinished == null) return
        withContext(Dispatchers.Main) {
            onFinished(outcome)
        }
    }

    fun onBetaUpdatesToggled(enabled: Boolean) {
        if (!enabled && _update.value?.isPrerelease == true) {
            if (_download.value is DownloadState.Downloading) return
            _update.value = null
            _showPopup.value = false
            _download.value = DownloadState.Idle
            appContext?.let { clearPostponedVersion(it) }
        }
    }

    fun checkForUpdate(
        force: Boolean = false,
        onFinished: ((UpdateCheckOutcome) -> Unit)? = null
    ) {
        val ctx = appContext ?: return
        if (checkInProgress) return
        if (GITHUB_REPO.isBlank() || !GITHUB_REPO.contains("/")) return

        val now = System.currentTimeMillis()
        if (!force && lastCheckStartedAtMs > 0L && now - lastCheckStartedAtMs < CHECK_THROTTLE_MS) {
            val cachedUpdate = _update.value
            if (cachedUpdate != null && !_showPopup.value && shouldShowPopupForVersion(ctx, cachedUpdate.versionName)) {
                _showPopup.value = true
            }
            if (onFinished != null) {
                scope.launch { notifyOutcome(onFinished, UpdateCheckOutcome.SkippedRateLimit) }
            }
            return
        }

        lastCheckStartedAtMs = now
        checkInProgress = true
        _isChecking.value = true
        scope.launch {
            try {
                val prefs = getPreferencesManager(ctx)
                val betaEnabled = prefs.isBetaUpdatesEnabled()
                val url = "https://api.github.com/repos/$GITHUB_REPO/releases?per_page=$RELEASES_PER_PAGE"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", USER_AGENT)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.d(TAG, "Releases check returned HTTP ${response.code}")
                        notifyOutcome(
                            onFinished,
                            UpdateCheckOutcome.Failed("Update check failed (HTTP ${response.code}).")
                        )
                        return@use
                    }

                    val rawBody = response.body?.string().orEmpty()
                    if (rawBody.isBlank()) {
                        notifyOutcome(onFinished, UpdateCheckOutcome.UpToDate)
                        return@use
                    }

                    val releases = JSONArray(rawBody)
                    val installedVersion = cleanVersion(BuildConfig.VERSION_NAME)
                    var bestCandidate: UpdateInfo? = null

                    for (i in 0 until releases.length()) {
                        val release = releases.optJSONObject(i) ?: continue
                        if (release.optBoolean("draft", false)) continue

                        val isPrerelease = release.optBoolean("prerelease", false)
                        if (!betaEnabled && isPrerelease) continue

                        val tagName = release.optString("tag_name", "").trim()
                        val cleanRemoteVersion = cleanVersion(tagName)
                        if (cleanRemoteVersion.isEmpty()) continue

                        val assets = release.optJSONArray("assets") ?: continue
                        var apkUrl: String? = null
                        var apkSize = 0L
                        for (j in 0 until assets.length()) {
                            val asset = assets.optJSONObject(j) ?: continue
                            val name = asset.optString("name", "")
                            val downloadUrl = asset.optString("browser_download_url", "")
                            if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                                apkUrl = downloadUrl
                                apkSize = asset.optLong("size", 0L)
                                break
                            }
                        }

                        if (apkUrl.isNullOrBlank()) {
                            Log.d(TAG, "Release $tagName has no APK asset, skipping")
                            continue
                        }

                        if (compareVersions(cleanRemoteVersion, installedVersion) <= 0) {
                            continue
                        }

                        val changelog = release.optString("body", "").trim()
                        val candidate = UpdateInfo(
                            versionName = cleanRemoteVersion,
                            tagName = tagName,
                            changelog = changelog,
                            apkUrl = apkUrl,
                            apkSizeBytes = apkSize,
                            isPrerelease = isPrerelease
                        )

                        val currentBest = bestCandidate
                        if (currentBest == null || compareVersions(candidate.versionName, currentBest.versionName) > 0) {
                            bestCandidate = candidate
                        }
                    }

                    // Never change download state or close popup while a download is running
                    if (_download.value is DownloadState.Downloading) {
                        val currentUpdate = _update.value
                        if (bestCandidate != null && (currentUpdate == null || currentUpdate.versionName == bestCandidate.versionName)) {
                            notifyOutcome(onFinished, UpdateCheckOutcome.UpdateFound(currentUpdate ?: bestCandidate))
                        } else if (bestCandidate != null) {
                            notifyOutcome(onFinished, UpdateCheckOutcome.UpdateFound(bestCandidate))
                        } else {
                            notifyOutcome(onFinished, UpdateCheckOutcome.UpToDate)
                        }
                        return@use
                    }

                    if (bestCandidate == null) {
                        clearPostponedVersion(ctx)
                        cleanupCachedApks(ctx, keepFileName = null)
                        _update.value = null
                        _showPopup.value = false
                        _download.value = DownloadState.Idle
                        notifyOutcome(onFinished, UpdateCheckOutcome.UpToDate)
                        return@use
                    }

                    val existing = _update.value
                    val isSameVersionAlreadyLoaded = existing != null &&
                        existing.versionName == bestCandidate.versionName &&
                        existing.isPrerelease == bestCandidate.isPrerelease &&
                        existing.apkUrl == bestCandidate.apkUrl

                    if (isSameVersionAlreadyLoaded) {
                        if (!_showPopup.value && (force || shouldShowPopupForVersion(ctx, bestCandidate.versionName))) {
                            _showPopup.value = true
                        }
                        notifyOutcome(onFinished, UpdateCheckOutcome.UpdateFound(existing!!))
                        return@use
                    }

                    val targetFile = targetApkFile(ctx, bestCandidate.versionName)
                    cleanupCachedApks(ctx, keepFileName = targetFile.name)

                    _download.value = if (isCompleteFile(targetFile, bestCandidate.apkSizeBytes)) {
                        DownloadState.Ready(targetFile)
                    } else {
                        DownloadState.Idle
                    }

                    _update.value = bestCandidate
                    if (force || shouldShowPopupForVersion(ctx, bestCandidate.versionName)) {
                        _showPopup.value = true
                    }
                    notifyOutcome(onFinished, UpdateCheckOutcome.UpdateFound(bestCandidate))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                // Do not throttle when a check fails with a network error so next resume can retry
                lastCheckStartedAtMs = 0L
                Log.w(TAG, "Network error checking for updates: ${e.message}")
                notifyOutcome(
                    onFinished,
                    UpdateCheckOutcome.Failed(e.localizedMessage ?: "Network error while checking for updates.")
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to check for updates: ${e.message}")
                notifyOutcome(
                    onFinished,
                    UpdateCheckOutcome.Failed(e.localizedMessage ?: "Failed to check for updates.")
                )
            } finally {
                checkInProgress = false
                _isChecking.value = false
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
            .putString(KEY_POSTPONED_DATE, todayLocalDateString())
            .apply()
    }

    fun reopenPopup() {
        if (_update.value != null) {
            _showPopup.value = true
        }
    }

    internal fun isRemoteVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
        return compareVersions(remoteVersion, currentVersion) > 0
    }

    internal fun compareVersions(aRaw: String, bRaw: String): Int {
        val a = parseVersion(aRaw)
        val b = parseVersion(bRaw)

        val maxLen = max(a.numericParts.size, b.numericParts.size)
        for (i in 0 until maxLen) {
            val av = a.numericParts.getOrElse(i) { 0 }
            val bv = b.numericParts.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }

        // Equal numeric parts: pre-release < final release (e.g. 1.5-beta.2 < 1.5)
        if (!a.isPrerelease && b.isPrerelease) return 1
        if (a.isPrerelease && !b.isPrerelease) return -1
        if (!a.isPrerelease && !b.isPrerelease) return 0

        if (a.stageRank != b.stageRank) return a.stageRank.compareTo(b.stageRank)

        val maxPreLen = max(a.preNumbers.size, b.preNumbers.size)
        for (i in 0 until maxPreLen) {
            val ap = a.preNumbers.getOrElse(i) { 0 }
            val bp = b.preNumbers.getOrElse(i) { 0 }
            if (ap != bp) return ap.compareTo(bp)
        }

        return a.preLabel.compareTo(b.preLabel, ignoreCase = true)
    }

    private data class ParsedVersion(
        val numericParts: List<Int>,
        val isPrerelease: Boolean,
        val stageRank: Int,
        val preNumbers: List<Int>,
        val preLabel: String
    )

    private fun parseVersion(raw: String): ParsedVersion {
        val cleaned = cleanVersion(raw).substringBefore('+').trim()
        if (cleaned.isEmpty()) {
            return ParsedVersion(
                numericParts = emptyList(),
                isPrerelease = false,
                stageRank = Int.MAX_VALUE,
                preNumbers = emptyList(),
                preLabel = ""
            )
        }

        val dashIndex = cleaned.indexOf('-')
        val coreStr: String
        val preStr: String
        if (dashIndex >= 0) {
            coreStr = cleaned.substring(0, dashIndex).trim()
            preStr = cleaned.substring(dashIndex + 1).trim()
        } else {
            val firstLetterIdx = cleaned.indexOfFirst { it.isLetter() }
            if (firstLetterIdx >= 0) {
                coreStr = cleaned.substring(0, firstLetterIdx).trim().trimEnd('.')
                preStr = cleaned.substring(firstLetterIdx).trim()
            } else {
                coreStr = cleaned
                preStr = ""
            }
        }

        val numericParts = coreStr.split(".")
            .filter { it.isNotEmpty() }
            .map { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }

        val isPrerelease = preStr.isNotEmpty()
        val lowerPre = preStr.lowercase(Locale.US)
        val stageRank = when {
            !isPrerelease -> Int.MAX_VALUE
            lowerPre.contains("alpha") -> 1
            lowerPre.contains("beta") -> 2
            lowerPre.contains("rc") -> 3
            else -> 2
        }
        val preNumbers = if (isPrerelease) {
            PRE_NUMBER_REGEX.findAll(preStr).mapNotNull { it.value.toIntOrNull() }.toList()
        } else {
            emptyList()
        }

        return ParsedVersion(
            numericParts = numericParts,
            isPrerelease = isPrerelease,
            stageRank = stageRank,
            preNumbers = preNumbers,
            preLabel = preStr
        )
    }

    private val PRE_NUMBER_REGEX = Regex("\\d+")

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

    private fun shouldShowPopupForVersion(ctx: Context, foundVersion: String): Boolean {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val postponedVersion = prefs.getString(KEY_POSTPONED_VERSION, null)
        val postponedDate = prefs.getString(KEY_POSTPONED_DATE, null)

        if (postponedVersion.isNullOrBlank() || postponedVersion != foundVersion) {
            return true
        }
        if (postponedDate.isNullOrBlank() || !DATE_REGEX.matches(postponedDate)) {
            return true
        }
        return postponedDate != todayLocalDateString()
    }

    private fun todayLocalDateString(): String {
        val cal = Calendar.getInstance(TimeZone.getDefault(), Locale.US)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    private fun clearPostponedVersion(ctx: Context) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_POSTPONED_VERSION)
            .remove(KEY_POSTPONED_DATE)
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
