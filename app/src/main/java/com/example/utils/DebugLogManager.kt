package com.example.utils

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Manages local debug log files stored in context.filesDir/debug/:
 * - treedump.txt: full accessibility tree dumps (TreeDump)
 * - reelcount.txt: ReelCount state/count/skip/layout-mismatch logs
 *
 * Caps each file at ~500 KB (trimming oldest content on newline boundaries)
 * and provides zip + FileProvider export and clear helpers for SettingsScreen.
 */
object DebugLogManager {
    private const val TAG = "DebugLogManager"
    private const val DEBUG_DIR_NAME = "debug"
    const val TREE_DUMP_FILE_NAME = "treedump.txt"
    const val REEL_COUNT_FILE_NAME = "reelcount.txt"
    private const val ZIP_FILE_NAME = "scroll_guardian_debug_logs.zip"

    const val MAX_LOG_FILE_BYTES: Long = 500L * 1024L // 500 KB

    private val fileLock = Any()

    private val timestampFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat {
            return SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        }
    }

    fun currentTimestamp(timeMs: Long = System.currentTimeMillis()): String {
        val formatter = timestampFormat.get()
            ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        return formatter.format(Date(timeMs))
    }

    fun getDebugDir(context: Context): File {
        return File(context.applicationContext.filesDir, DEBUG_DIR_NAME)
    }

    fun getTreeDumpFile(context: Context): File {
        return File(getDebugDir(context), TREE_DUMP_FILE_NAME)
    }

    fun getReelCountFile(context: Context): File {
        return File(getDebugDir(context), REEL_COUNT_FILE_NAME)
    }

    fun appendTreeDump(context: Context, content: String) {
        appendWithCap(getTreeDumpFile(context), content)
    }

    fun appendReelCount(context: Context, content: String) {
        appendWithCap(getReelCountFile(context), content)
    }

    fun getLogFileSizes(context: Context): Pair<Long, Long> {
        synchronized(fileLock) {
            val treeFile = getTreeDumpFile(context)
            val reelFile = getReelCountFile(context)
            val treeSize = if (treeFile.exists()) treeFile.length() else 0L
            val reelSize = if (reelFile.exists()) reelFile.length() else 0L
            return Pair(treeSize, reelSize)
        }
    }

    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun clearLogs(context: Context): Boolean {
        synchronized(fileLock) {
            var allOk = true
            val files = listOf(
                getTreeDumpFile(context),
                getReelCountFile(context),
                File(getDebugDir(context), ZIP_FILE_NAME)
            )
            for (f in files) {
                if (f.exists() && !f.delete()) {
                    allOk = false
                }
            }
            return allOk
        }
    }

    /**
     * Zips treedump.txt and reelcount.txt (whichever exist and are non-empty) into
     * context.filesDir/debug/scroll_guardian_debug_logs.zip and returns a chooser Intent
     * backed by FileProvider, or null if no logs exist yet.
     */
    fun createShareLogsIntent(context: Context): Intent? {
        val zipFile = createLogsZip(context) ?: return null
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, zipFile)

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Scroll Guardian Debug Logs")
            putExtra(
                Intent.EXTRA_TEXT,
                "Attached Scroll Guardian debug logs (treedump.txt and reelcount.txt)."
            )
            clipData = ClipData.newRawUri("Scroll Guardian Debug Logs", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        return Intent.createChooser(shareIntent, "Share debug logs").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun createLogsZip(context: Context): File? {
        synchronized(fileLock) {
            val debugDir = getDebugDir(context)
            val sources = listOf(
                getTreeDumpFile(context),
                getReelCountFile(context)
            ).filter { it.exists() && it.length() > 0L }

            if (sources.isEmpty()) return null

            debugDir.mkdirs()
            val zipFile = File(debugDir, ZIP_FILE_NAME)
            if (zipFile.exists()) {
                zipFile.delete()
            }

            return try {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                    val buffer = ByteArray(8192)
                    for (src in sources) {
                        zos.putNextEntry(ZipEntry(src.name))
                        FileInputStream(src).use { fis ->
                            while (true) {
                                val read = fis.read(buffer)
                                if (read <= 0) break
                                zos.write(buffer, 0, read)
                            }
                        }
                        zos.closeEntry()
                    }
                }
                zipFile
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create debug logs zip", e)
                null
            }
        }
    }

    private fun appendWithCap(file: File, content: String) {
        synchronized(fileLock) {
            try {
                file.parentFile?.mkdirs()
                val newBytes = content.toByteArray(Charsets.UTF_8)
                val cap = MAX_LOG_FILE_BYTES.toInt()

                if (newBytes.size >= cap) {
                    val trimmed = sliceAfterFirstNewline(newBytes, newBytes.size - cap)
                    FileOutputStream(file, false).use { fos ->
                        if (trimmed.isNotEmpty()) {
                            fos.write(trimmed)
                        } else {
                            fos.write(newBytes, newBytes.size - cap, cap)
                        }
                    }
                    return
                }

                val existingSize = if (file.exists()) file.length() else 0L
                if (existingSize + newBytes.size <= MAX_LOG_FILE_BYTES) {
                    FileOutputStream(file, true).use { fos ->
                        fos.write(newBytes)
                    }
                } else {
                    val existingBytes = if (file.exists()) file.readBytes() else ByteArray(0)
                    val noticeBytes = "[...older logs trimmed to stay within 500 KB cap...]\n"
                        .toByteArray(Charsets.UTF_8)
                    val budgetForOld = (cap - newBytes.size - noticeBytes.size).coerceAtLeast(0)
                    val tail = if (budgetForOld > 0 && existingBytes.size > budgetForOld) {
                        sliceAfterFirstNewline(existingBytes, existingBytes.size - budgetForOld)
                    } else if (budgetForOld > 0) {
                        existingBytes
                    } else {
                        ByteArray(0)
                    }
                    FileOutputStream(file, false).use { fos ->
                        fos.write(noticeBytes)
                        if (tail.isNotEmpty()) {
                            fos.write(tail)
                        }
                        fos.write(newBytes)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write debug log to ${file.name}", e)
            }
        }
    }

    private fun sliceAfterFirstNewline(bytes: ByteArray, fromIndex: Int): ByteArray {
        var idx = fromIndex.coerceIn(0, bytes.size)
        val newline = '\n'.code.toByte()
        while (idx < bytes.size && bytes[idx] != newline) {
            idx++
        }
        if (idx < bytes.size && bytes[idx] == newline) {
            idx++
        }
        return if (idx < bytes.size) bytes.copyOfRange(idx, bytes.size) else ByteArray(0)
    }
}
