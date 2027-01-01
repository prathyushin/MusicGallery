package com.prathyushin.musicgallery.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class SoloistConfig(
    val hostUrl: String = "",
    val apiKey: String = "",
    val savedAtEpochMs: Long = 0L
) {
    val isConfigured: Boolean get() = hostUrl.isNotBlank() && apiKey.isNotBlank()

    fun isTokenExpiringSoon(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (savedAtEpochMs <= 0L) return false
        val ageDays = (nowMs - savedAtEpochMs) / (24L * 3600L * 1000L)
        return ageDays >= 80L
    }
}

/**
 * Quarantined, strictly opt-in storage & transport helpers for optional Commercial Remotes
 * (Music Gallery LAN Desktop Remote & Foreground Web Video Companion).
 * Completely isolated from MusicGallery's Open Zero-Cost Core and local playback queues.
 */
class CommercialRemotesStore(context: Context) {
    private val prefs = context.getSharedPreferences("music_gallery_commercial_remotes", Context.MODE_PRIVATE)

    fun saveSoloistConfig(hostUrl: String, apiKey: String) {
        prefs.edit()
            .putString(KEY_SOLOIST_HOST, hostUrl.trim())
            .putString(KEY_SOLOIST_KEY, SecureCredentialCipher.encrypt(apiKey.trim()))
            .putLong(KEY_SOLOIST_SAVED_AT, System.currentTimeMillis())
            .apply()
    }

    fun loadSoloistConfig(): SoloistConfig {
        return SoloistConfig(
            hostUrl = prefs.getString(KEY_SOLOIST_HOST, "").orEmpty(),
            apiKey = SecureCredentialCipher.decrypt(prefs.getString(KEY_SOLOIST_KEY, "").orEmpty()),
            savedAtEpochMs = prefs.getLong(KEY_SOLOIST_SAVED_AT, 0L)
        )
    }

    fun saveYouTubeApiKey(apiKey: String) {
        prefs.edit().putString(KEY_YT_API_KEY, SecureCredentialCipher.encrypt(apiKey.trim())).apply()
    }

    fun loadYouTubeApiKey(): String =
        SecureCredentialCipher.decrypt(prefs.getString(KEY_YT_API_KEY, "").orEmpty())

    fun saveYouTubeOAuthClientId(clientId: String) {
        prefs.edit().putString(KEY_YT_OAUTH_CLIENT_ID, SecureCredentialCipher.encrypt(clientId.trim())).apply()
    }

    fun loadYouTubeOAuthClientId(): String {
        val raw = prefs.getString(KEY_YT_OAUTH_CLIENT_ID, "").orEmpty()
        if (raw.isEmpty()) return ""
        val plain = SecureCredentialCipher.decrypt(raw)
        if (!SecureCredentialCipher.isEncrypted(raw) && plain.isNotEmpty()) {
            runCatching { prefs.edit().putString(KEY_YT_OAUTH_CLIENT_ID, SecureCredentialCipher.encrypt(plain)).apply() }
        }
        return plain
    }

    fun saveYouTubeOAuthToken(token: String) {
        prefs.edit().putString(KEY_YT_OAUTH_TOKEN, SecureCredentialCipher.encrypt(token.trim())).apply()
    }

    fun loadYouTubeOAuthToken(): String =
        SecureCredentialCipher.decrypt(prefs.getString(KEY_YT_OAUTH_TOKEN, "").orEmpty())

    companion object {
        private const val KEY_SOLOIST_HOST = "soloist_host_url"
        private const val KEY_SOLOIST_KEY = "soloist_api_key"
        private const val KEY_SOLOIST_SAVED_AT = "soloist_saved_at"
        private const val KEY_YT_API_KEY = "youtube_byok_api_key"
        private const val KEY_YT_OAUTH_CLIENT_ID = "youtube_oauth_client_id"
        private const val KEY_YT_OAUTH_TOKEN = "youtube_oauth_token"
    }
}

object DesktopLanRemoteClient {
    enum class TransportCommand(val path: String, val label: String) {
        PLAY_PAUSE("/v1/transport/playpause", "Play / Pause"),
        NEXT("/v1/transport/next", "Next"),
        PREVIOUS("/v1/transport/previous", "Previous")
    }

    suspend fun sendCommand(config: SoloistConfig, cmd: TransportCommand): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = InputSanitizer.validateServerUrl(config.hostUrl).getOrThrow()
                require(config.apiKey.isNotBlank()) { "Desktop LAN API key is required" }
                val conn = (URL("$base${cmd.path}").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    requestMethod = "POST"
                    setRequestProperty("Authorization", "Bearer ${config.apiKey}")
                    setRequestProperty("Content-Type", "application/json")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) error("Desktop LAN HTTP $code")
                    "${cmd.label} sent to desktop"
                } finally {
                    conn.disconnect()
                }
            }
        }
}

object WebVideoCompanionHelper {
    const val EMBED_BASE_URL = "https://musicgallery.app/"
    private val YT_ID_REGEX = Regex("""(?:v=|youtu\.be/|embed/)([A-Za-z0-9_-]{11})""")

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.matches(Regex("^[A-Za-z0-9_-]{11}$"))) return trimmed
        return YT_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
    }

    fun buildIFrameHtml(videoId: String): String {
        val safeId = videoId.replace(Regex("[^A-Za-z0-9_-]"), "").take(11)
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <meta name="referrer" content="strict-origin-when-cross-origin">
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#04141E; overflow:hidden; }
                iframe { width:100%; height:100%; border:0; }
              </style>
            </head>
            <body>
              <iframe id="mgYtPlayer"
                src="https://www.youtube.com/embed/$safeId?enablejsapi=1&playsinline=1&rel=0"
                allow="autoplay; encrypted-media"
                referrerpolicy="strict-origin-when-cross-origin"
                allowfullscreen>
              </iframe>
            </body>
            </html>
        """.trimIndent()
    }
}
