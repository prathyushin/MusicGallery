package com.prathyushin.musicgallery.youtube.data

import android.content.Context
import com.prathyushin.musicgallery.explorer.api.SharedCredentialCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Isolated repository for official YouTube Data API v3 music search (anonymous / API-key only, no Google login).
 * Never touches the main app's local library, playlists, or OfflineDownloadManager.
 */
object YoutubeCatalogRepository {
    private const val PREFS_NAME = "mg_youtube_explorer_isolated_prefs"
    private const val KEY_API_KEY = "yt_data_api_v3_key"

    fun getApiKey(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_API_KEY, "").orEmpty()
        if (raw.isEmpty()) return ""
        val plain = SharedCredentialCipher.decrypt(raw).trim()
        if (!SharedCredentialCipher.isEncrypted(raw) && plain.isNotEmpty()) {
            runCatching { prefs.edit().putString(KEY_API_KEY, SharedCredentialCipher.encrypt(plain)).apply() }
        }
        return plain
    }

    fun saveApiKey(context: Context, apiKey: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_API_KEY, SharedCredentialCipher.encrypt(apiKey.trim())).apply()
    }

    fun buildOfficialSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return "https://music.youtube.com/search?q=$encoded"
    }

    suspend fun searchMusic(
        context: Context,
        query: String,
        maxResults: Int = 15
    ): YoutubeSearchResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext YoutubeSearchResult.Error("Enter at least 2 characters to search.")
        }
        val apiKey = getApiKey(context)
        if (apiKey.isBlank()) {
            return@withContext YoutubeSearchResult.MissingApiKey(clean)
        }

        val normalized = clean.lowercase()
        YoutubeTempCache.readCachedSearchJson(context, normalized)?.let { cachedJson ->
            val parsed = parseOfficialSearchJson(cachedJson)
            if (parsed.isNotEmpty()) {
                return@withContext YoutubeSearchResult.Success(parsed, fromCache = true)
            }
        }

        runCatching {
            val encodedQ = URLEncoder.encode(clean, "UTF-8")
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val endpoint = "https://www.googleapis.com/youtube/v3/search" +
                "?part=snippet&type=video&videoCategoryId=10&maxResults=${maxResults.coerceIn(1, 25)}" +
                "&q=$encodedQ&key=$encodedKey"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val apiError = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val reason = apiError.ifBlank { "YouTube API returned HTTP $code" }
                    return@withContext YoutubeSearchResult.Error(reason)
                }
                YoutubeTempCache.writeCachedSearchJson(context, normalized, body)
                val items = parseOfficialSearchJson(body)
                YoutubeSearchResult.Success(items, fromCache = false)
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            YoutubeSearchResult.Error(err.message ?: "Network error while searching YouTube.")
        }
    }

    internal fun parseOfficialSearchJson(json: String): List<YoutubeTrackItem> {
        val out = ArrayList<YoutubeTrackItem>()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val videoId = item.optJSONObject("id")?.optString("videoId").orEmpty().trim()
            if (videoId.isBlank()) continue
            val snippet = item.optJSONObject("snippet") ?: continue
            val title = decodeHtmlEntities(snippet.optString("title").trim())
            val channel = decodeHtmlEntities(snippet.optString("channelTitle").trim())
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumbUrl = thumbs?.optJSONObject("high")?.optString("url")
                ?.ifBlank { null }
                ?: thumbs?.optJSONObject("medium")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()
            if (title.isNotBlank()) {
                out += YoutubeTrackItem(
                    videoId = videoId,
                    title = title,
                    channelTitle = channel.ifBlank { "YouTube" },
                    thumbnailUrl = thumbUrl
                )
            }
        }
        return out
    }

    private fun decodeHtmlEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
