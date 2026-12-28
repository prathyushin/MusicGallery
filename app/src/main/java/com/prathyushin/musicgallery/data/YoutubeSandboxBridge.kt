package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class YouTubeUserPlaylist(
    val id: String,
    val title: String,
    val description: String = "",
    val thumbnailUrl: String = "",
    val itemCount: Int = 0
)

data class YouTubePlaylistTrackItem(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = ""
)

sealed class YouTubePlaylistsResult {
    data class Success(val playlists: List<YouTubeUserPlaylist>) : YouTubePlaylistsResult()
    data object MissingOAuthToken : YouTubePlaylistsResult()
    data class Error(val message: String) : YouTubePlaylistsResult()
}

sealed class YouTubePlaylistItemsResult {
    data class Success(val items: List<YouTubePlaylistTrackItem>) : YouTubePlaylistItemsResult()
    data class Error(val message: String) : YouTubePlaylistItemsResult()
}

/**
 * Compliant bridge connecting MusicGallery's Web Sandbox (`YtClientSandboxView`) and official
 * YouTube Data API v3 user playlists with MusicGallery's local Stats, Streak, Taste, Playlists,
 * and Home Screen without extracting raw streams or mixing files into OfflineDownloadManager.
 */
object YoutubeSandboxBridge {
    const val SANDBOX_URI_PREFIX = "yt-sandbox://"
    const val YOUTUBE_LIKED_PLAYLIST_NAME = "YouTube Liked"

    private const val PREFS_NAME = "music_gallery_yt_sandbox_bridge"
    private const val KEY_STATS_SYNC_ENABLED = "sync_sandbox_stats_taste"
    private const val SANDBOX_ID_NAMESPACE_BASE = -7_000_000_000L

    fun isSandboxTrack(track: Track): Boolean = isSandboxUri(track.contentUri)

    fun isSandboxUri(uri: String?): Boolean =
        uri?.trim()?.startsWith(SANDBOX_URI_PREFIX, ignoreCase = true) == true

    fun extractVideoIdFromUri(uri: String?): String? {
        if (!isSandboxUri(uri)) return null
        val raw = uri!!.trim().substring(SANDBOX_URI_PREFIX.length).trim()
        return raw.takeIf { it.isNotBlank() && it.matches(Regex("^[A-Za-z0-9_-]{6,20}$")) }
    }

    fun watchUrlForVideoId(videoId: String): String =
        "https://music.youtube.com/watch?v=${videoId.trim()}"

    fun stableTrackId(videoId: String): Long {
        val clean = videoId.trim()
        val positiveHash = (clean.hashCode().toLong() and 0x7FFFFFFFL)
        return SANDBOX_ID_NAMESPACE_BASE - positiveHash
    }

    fun buildSandboxTrack(
        videoId: String,
        title: String,
        artist: String,
        artworkUrl: String = "",
        durationMs: Long = 0L
    ): Track {
        val cleanId = videoId.trim()
        val resolvedArtwork = artworkUrl.trim().ifBlank {
            "https://i.ytimg.com/vi/$cleanId/hqdefault.jpg"
        }
        return Track(
            id = stableTrackId(cleanId),
            title = title.trim().ifBlank { "YouTube Track" },
            artist = artist.trim().ifBlank { "YouTube Music" },
            album = "YouTube Sandbox",
            albumId = -700L,
            durationMs = durationMs.coerceAtLeast(0L),
            filePath = watchUrlForVideoId(cleanId),
            folderName = "YouTube Sandbox",
            year = 0,
            artworkUri = resolvedArtwork,
            contentUri = "$SANDBOX_URI_PREFIX$cleanId",
            stableTrackKey = "youtube_music:$cleanId",
            source = com.prathyushin.musicgallery.model.TrackSource.OpenCatalog(providerId = "YT_CLIENT", remoteItemId = cleanId)
        )
    }

    const val DEFAULT_STATS_SYNC_ENABLED = true

    fun isStatsSyncEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_STATS_SYNC_ENABLED, DEFAULT_STATS_SYNC_ENABLED)
    }

    fun setStatsSyncEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_STATS_SYNC_ENABLED, enabled).apply()
    }

    /**
     * Fetches the user's real YouTube / YouTube Music playlists using the official
     * YouTube Data API v3 (`playlists.list?mine=true`) with an OAuth Bearer token.
     */
    suspend fun fetchUserPlaylists(oauthToken: String): YouTubePlaylistsResult = withContext(Dispatchers.IO) {
        val token = oauthToken.trim()
        if (token.isBlank()) return@withContext YouTubePlaylistsResult.MissingOAuthToken

        runCatching {
            val endpoint = "https://www.googleapis.com/youtube/v3/playlists" +
                "?part=snippet,contentDetails&mine=true&maxResults=25"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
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
                    return@withContext YouTubePlaylistsResult.Error(
                        apiError.ifBlank { "YouTube API returned HTTP $code" }
                    )
                }
                YouTubePlaylistsResult.Success(parsePlaylistsJson(body))
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            YouTubePlaylistsResult.Error(err.message ?: "Network error while loading YouTube playlists.")
        }
    }

    /**
     * Fetches items for a specific YouTube playlist using official YouTube Data API v3
     * (`playlistItems.list`).
     */
    suspend fun fetchPlaylistItems(
        oauthToken: String,
        playlistId: String
    ): YouTubePlaylistItemsResult = withContext(Dispatchers.IO) {
        val token = oauthToken.trim()
        val cleanPid = playlistId.trim()
        if (token.isBlank() || cleanPid.isBlank()) {
            return@withContext YouTubePlaylistItemsResult.Error("Missing OAuth token or playlist ID.")
        }

        runCatching {
            val encodedPid = URLEncoder.encode(cleanPid, "UTF-8")
            val endpoint = "https://www.googleapis.com/youtube/v3/playlistItems" +
                "?part=snippet&playlistId=$encodedPid&maxResults=50"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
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
                    return@withContext YouTubePlaylistItemsResult.Error(
                        apiError.ifBlank { "YouTube API returned HTTP $code" }
                    )
                }
                YouTubePlaylistItemsResult.Success(parsePlaylistItemsJson(body))
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            YouTubePlaylistItemsResult.Error(err.message ?: "Network error while loading playlist tracks.")
        }
    }

    internal fun parsePlaylistsJson(json: String): List<YouTubeUserPlaylist> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<YouTubeUserPlaylist>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isBlank()) continue
            val snippet = obj.optJSONObject("snippet") ?: continue
            val title = decodeHtmlEntities(snippet.optString("title").trim())
            if (title.isBlank()) continue
            val desc = decodeHtmlEntities(snippet.optString("description").trim())
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumb = thumbs?.optJSONObject("high")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("medium")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()
            val count = obj.optJSONObject("contentDetails")?.optInt("itemCount", 0) ?: 0
            out += YouTubeUserPlaylist(
                id = id,
                title = title,
                description = desc,
                thumbnailUrl = thumb,
                itemCount = count
            )
        }
        return out
    }

    internal fun parsePlaylistItemsJson(json: String): List<YouTubePlaylistTrackItem> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<YouTubePlaylistTrackItem>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val snippet = obj.optJSONObject("snippet") ?: continue
            val videoId = snippet.optJSONObject("resourceId")?.optString("videoId").orEmpty().trim()
            if (videoId.isBlank()) continue
            val title = decodeHtmlEntities(snippet.optString("title").trim())
            if (title.isBlank() || title.equals("Private video", ignoreCase = true) || title.equals("Deleted video", ignoreCase = true)) {
                continue
            }
            val artist = decodeHtmlEntities(
                snippet.optString("videoOwnerChannelTitle").trim()
                    .ifBlank { snippet.optString("channelTitle").trim() }
                    .removeSuffix(" - Topic")
            ).ifBlank { "YouTube Music" }
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumb = thumbs?.optJSONObject("high")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("medium")?.optString("url")?.ifBlank { null }
                ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()
            out += YouTubePlaylistTrackItem(
                videoId = videoId,
                title = title,
                artist = artist,
                thumbnailUrl = thumb
            )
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
