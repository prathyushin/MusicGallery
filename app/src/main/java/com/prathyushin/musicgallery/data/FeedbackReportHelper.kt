package com.prathyushin.musicgallery.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.prathyushin.musicgallery.AppVersion
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FeedbackCategory(val label: String, val githubLabel: String) {
    BUG_CRASH("Bug / Crash", "bug"),
    FEATURE_IDEA("Feature Idea", "enhancement"),
    UI_UX("UI / UX Feedback", "ui-ux"),
    GENERAL("General Feedback", "feedback")
}

/**
 * Zero-popup, privacy-first crash capture & feedback dispatcher.
 * Silently records the most recent uncaught crash locally (never auto-uploaded)
 * and builds pre-filled GitHub Issue, Share Sheet, or clipboard reports when the user chooses
 * to send feedback — never exposing any personal email address in the app.
 */
object FeedbackReportHelper {
    const val GITHUB_ISSUES_URL = "https://github.com/prathyushin/MusicGallery/issues/new"

    private const val PREFS_NAME = "mg_crash_store"
    private const val KEY_LAST_CRASH = "last_crash_trace"
    private const val KEY_LAST_CRASH_TIME = "last_crash_time"
    private var handlerInstalled = false

    fun installCrashHandler(context: Context) {
        if (handlerInstalled) return
        handlerInstalled = true
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val trace = InputSanitizer.redactSensitiveForLogs(sw.toString()).take(2400)
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_CRASH, "Thread: ${thread.name}\n$trace")
                    .putString(KEY_LAST_CRASH_TIME, timestamp)
                    .apply()
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun getLastCrashReport(context: Context): Pair<String, String>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trace = prefs.getString(KEY_LAST_CRASH, null)?.takeIf { it.isNotBlank() } ?: return null
        val time = prefs.getString(KEY_LAST_CRASH_TIME, "Unknown time") ?: "Unknown time"
        return time to trace
    }

    fun clearLastCrashReport(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_CRASH)
            .remove(KEY_LAST_CRASH_TIME)
            .apply()
    }

    fun buildReportBody(
        category: FeedbackCategory,
        userMessage: String,
        includeDiagnostics: Boolean,
        customization: AppCustomization,
        lastCrash: Pair<String, String>? = null
    ): String {
        val sb = StringBuilder()
        sb.appendLine("### ${category.label}")
        sb.appendLine()
        sb.appendLine(userMessage.trim().ifBlank { "(Describe the issue or suggestion here)" })
        if (includeDiagnostics) {
            sb.appendLine()
            sb.appendLine("---")
            sb.appendLine("**App & Device Info**")
            sb.appendLine("- App Version: v${AppVersion.NAME} (Build ${AppVersion.VERSION_CODE})")
            sb.appendLine("- Experience Mode: ${customization.experienceMode.label}")
            sb.appendLine("- Theme: ${if (customization.isLightMode) "White Mode" else "Dark Mode"} · ${customization.accentPreset.label}")
            sb.appendLine("- Android: ${Build.VERSION.RELEASE ?: "Unknown"} (API ${Build.VERSION.SDK_INT})")
            sb.appendLine("- Device: ${Build.MANUFACTURER ?: ""} ${Build.MODEL ?: ""}".trim())
            if (lastCrash != null) {
                sb.appendLine()
                sb.appendLine("**Last Local Crash (${lastCrash.first})**")
                sb.appendLine("```")
                sb.appendLine(lastCrash.second.take(1500))
                sb.appendLine("```")
            }
        }
        return sb.toString().trim()
    }

    fun buildShareReportIntent(
        category: FeedbackCategory,
        userMessage: String,
        includeDiagnostics: Boolean,
        customization: AppCustomization,
        lastCrash: Pair<String, String>? = null
    ): Intent {
        val subject = "[Music Gallery v${AppVersion.NAME}] ${category.label}"
        val body = buildReportBody(category, userMessage, includeDiagnostics, customization, lastCrash)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return Intent.createChooser(sendIntent, "Share diagnostic report")
    }

    fun buildGitHubIssueUri(
        category: FeedbackCategory,
        userMessage: String,
        includeDiagnostics: Boolean,
        customization: AppCustomization,
        lastCrash: Pair<String, String>? = null
    ): Uri {
        val firstLine = userMessage.trim().lineSequence().firstOrNull().orEmpty().take(72)
        val title = if (firstLine.isNotBlank()) "[${category.label}] $firstLine" else "[${category.label}] Music Gallery v${AppVersion.NAME}"
        val body = buildReportBody(category, userMessage, includeDiagnostics, customization, lastCrash)
        return Uri.parse(
            "$GITHUB_ISSUES_URL?title=${encode(title)}&labels=${encode(category.githubLabel)}&body=${encode(body)}"
        )
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
