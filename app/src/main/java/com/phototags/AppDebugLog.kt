package com.phototags

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppDebugLog {
    private const val LOG_FILE_NAME = "phototags-debug.log"
    private const val MAX_LOG_BYTES = 1_000_000L
    private const val PREFS_NAME = "phototags_debug_log"
    private const val PREF_LAST_EXIT_TIMESTAMP = "last_exit_timestamp"

    private val lock = Any()
    private val timestampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private var logFile: File? = null
    private var handlerInstalled = false

    fun initialize(context: Context) {
        synchronized(lock) {
            if (logFile == null) logFile = File(context.filesDir, LOG_FILE_NAME)
            trimIfNeeded()
            if (!handlerInstalled) {
                val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                    log("FATAL", "Uncaught exception on ${thread.name}", error)
                    previousHandler?.uncaughtException(thread, error)
                }
                handlerInstalled = true
            }
        }
        recordPreviousExit(context)
        log(
            "APP",
            "PhotoTags started; Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}); " +
                "ABI ${Build.SUPPORTED_ABIS.joinToString()}",
        )
    }

    fun log(tag: String, message: String, error: Throwable? = null) {
        synchronized(lock) {
            val file = logFile ?: return
            runCatching {
                file.parentFile?.mkdirs()
                file.appendText(buildString {
                    append(timestampFormat.format(Date()))
                    append(" [")
                    append(tag)
                    append("] ")
                    append(message)
                    append('\n')
                    if (error != null) {
                        append(StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString())
                        append('\n')
                    }
                })
                trimIfNeeded()
            }
        }
    }

    fun read(): String = synchronized(lock) {
        runCatching { logFile?.takeIf(File::exists)?.readText() }
            .getOrNull()
            .orEmpty()
            .ifBlank { "No application debug activity has been recorded yet." }
    }

    fun clear() {
        synchronized(lock) {
            runCatching { logFile?.writeText("") }
        }
        log("APP", "Debug log cleared")
    }

    private fun recordPreviousExit(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val exit = activityManager.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return
            val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (exit.timestamp <= preferences.getLong(PREF_LAST_EXIT_TIMESTAMP, 0L)) return
            preferences.edit().putLong(PREF_LAST_EXIT_TIMESTAMP, exit.timestamp).apply()
            log(
                "PREVIOUS EXIT",
                "reason=${exitReasonName(exit.reason)}, status=${exit.status}, " +
                    "importance=${exit.importance}, description=${exit.description ?: "none"}",
            )
        }.onFailure {
            log("APP", "Could not read the previous Android process exit reason", it)
        }
    }

    private fun exitReasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH -> "JAVA_CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE_CRASH"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_UNKNOWN -> "UNKNOWN"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        else -> reason.toString()
    }

    private fun trimIfNeeded() {
        val file = logFile ?: return
        if (!file.exists() || file.length() <= MAX_LOG_BYTES) return
        val bytes = file.readBytes()
        val keepFrom = (bytes.size - MAX_LOG_BYTES.toInt() / 2).coerceAtLeast(0)
        file.writeBytes(bytes.copyOfRange(keepFrom, bytes.size))
    }
}
