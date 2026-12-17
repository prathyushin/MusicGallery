package com.prathyushin.musicgallery.data

import android.content.Context
import android.os.Build
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FeedbackCategory(val label: String, val wireValue: String) {
    BUG_CRASH("Bug / Crash", "BUG_CRASH"),
    FEATURE_IDEA("Feature Idea", "FEATURE_IDEA"),
    UI_UX("UI / UX Feedback", "UI_UX"),
    GENERAL("General Feedback", "GENERAL")
}

/**
 * Privacy-first crash capture and in-app report submission.
 * Crashes are stored locally and are never uploaded unless the user explicitly submits a report.
 */
object FeedbackReportHelper {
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

    fun isSubmissionConfigured(): Boolean = BuildConfig.FEEDBACK_API_URL.startsWith("https://")

    suspend fun submitReport(
        category: FeedbackCategory,
        userMessage: String,
        contact: String,
        includeDiagnostics: Boolean,
        customization: AppCustomization,
        lastCrash: Pair<String, String>? = null
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.FEEDBACK_API_URL.trim().trimEnd('/')
        require(baseUrl.startsWith("https://")) {
            "The Music Gallery report service is not configured yet. Please try again after the next app update."
        }
        val message = userMessage.trim()
        require(message.length >= 8) { "Please describe the issue in at least 8 characters." }
        require(message.length <= 4_000) { "Your report is too long. Please keep it under 4,000 characters." }
        require(contact.isBlank() || Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(contact.trim())) {
            "Enter a valid contact email or leave it blank."
        }

        val payload = JSONObject()
            .put("category", category.wireValue)
            .put("message", message)
            .put("contact", contact.trim())
            .put("appVersion", AppVersion.NAME)
            .put("buildNumber", AppVersion.VERSION_CODE.toString())
            .put("androidVersion", Build.VERSION.RELEASE ?: "Unknown")
            .put("androidApi", Build.VERSION.SDK_INT)
            .put("deviceModel", "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim())
            .put("website", "")

        if (includeDiagnostics) {
            val diagnostics = JSONObject()
                .put("theme", "${if (customization.isLightMode) "Light" else "Dark"} · ${customization.accentPreset.label}")
                .put("experienceMode", customization.experienceMode.label)
            if (lastCrash != null) {
                diagnostics.put("crashTrace", "Captured: ${lastCrash.first}\n${lastCrash.second.take(1_500)}")
            }
            payload.put("diagnostics", diagnostics)
        }

        val connection = (URL("$baseUrl/api/reports").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = runCatching { JSONObject(responseText) }.getOrNull()
            if (code !in 200..299) {
                throw IllegalStateException(response?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: "Could not send your report (HTTP $code). Please try again.")
            }
            response?.optString("reportId")?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("The server received an unexpected response. Please try again.")
        } finally {
            connection.disconnect()
        }
    }
}
