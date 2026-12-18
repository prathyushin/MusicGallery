package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemoteVersionManifest(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val minSupportedVersionCode: Int,
    val forceUpdate: Boolean,
    val title: String,
    val message: String,
    val releaseNotes: List<String>,
    val downloadUrl: String
)

data class UpdatePromptState(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val isMandatory: Boolean,
    val title: String,
    val message: String,
    val releaseNotes: List<String>,
    val downloadUrl: String
)

object AppUpdateChecker {
    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/prathyushin/MusicGallery/v6.0-liquid-glass/version.json"

    private const val CONNECT_TIMEOUT_MS = 4_500
    private const val READ_TIMEOUT_MS = 4_500

    suspend fun checkForUpdate(
        currentVersionCode: Int = AppVersion.VERSION_CODE,
        manifestUrl: String = MANIFEST_URL
    ): UpdatePromptState? = withContext(Dispatchers.IO) {
        val json = fetchJson(manifestUrl) ?: return@withContext null
        val manifest = parseManifest(json) ?: return@withContext null
        evaluateUpdate(currentVersionCode, manifest)
    }

    fun evaluateUpdate(
        currentVersionCode: Int,
        manifest: RemoteVersionManifest
    ): UpdatePromptState? {
        if (manifest.latestVersionCode <= currentVersionCode) return null
        val mandatory = manifest.forceUpdate || currentVersionCode < manifest.minSupportedVersionCode
        return UpdatePromptState(
            latestVersionCode = manifest.latestVersionCode,
            latestVersionName = manifest.latestVersionName,
            isMandatory = mandatory,
            title = manifest.title.ifBlank { "Music Gallery new version is out" },
            message = manifest.message.ifBlank {
                "Please update to v${manifest.latestVersionName} now."
            },
            releaseNotes = manifest.releaseNotes,
            downloadUrl = manifest.downloadUrl.ifBlank {
                "https://github.com/prathyushin/MusicGallery/releases/latest"
            }
        )
    }

    fun parseManifest(rawJson: String): RemoteVersionManifest? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val notesArray = obj.optJSONArray("releaseNotes")
            val notes = buildList {
                if (notesArray != null) {
                    for (i in 0 until notesArray.length()) {
                        val line = notesArray.optString(i).trim()
                        if (line.isNotEmpty()) add(line)
                    }
                }
            }
            RemoteVersionManifest(
                latestVersionCode = obj.getInt("latestVersionCode"),
                latestVersionName = obj.getString("latestVersionName"),
                minSupportedVersionCode = obj.optInt("minSupportedVersionCode", 0),
                forceUpdate = obj.optBoolean("forceUpdate", false),
                title = obj.optString("title", "Music Gallery new version is out"),
                message = obj.optString("message", ""),
                releaseNotes = notes,
                downloadUrl = obj.optString(
                    "downloadUrl",
                    "https://github.com/prathyushin/MusicGallery/releases/latest"
                )
            )
        }.getOrNull()
    }

    private fun fetchJson(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 1 * 1024 * 1024) }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
