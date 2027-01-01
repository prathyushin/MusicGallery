package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.webshield.YtClientTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Result of fetching the YT Client catalog for OpenMusicScreen ("Streaming World").
 * Uses the official YouTube Data API v3 when a BYOK API key is configured, and falls back
 * gracefully to public music charts + visible YouTube Music Sandbox handoff when no key is set.
 */
data class YoutubeCatalogFetchResult(
    val tracks: List<YtClientTrack> = emptyList(),
    val chartFallbackItems: List<PublicChartEntry> = emptyList(),
    val needsApiKey: Boolean = false,
    val fromCache: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Compliant native catalog client for the "YT Client" tab in Streaming World (`OpenMusicScreen`).
 *
 * Replaces fragile 1x1dp hidden-WebView DOM scraping with:
 * 1. Official YouTube Data API v3 (`videos?chart=mostPopular&videoCategoryId=10` for Trending,
 *    `search?type=video&videoCategoryId=10` + batch `videos?part=contentDetails` for queries/filters).
 * 2. Instant zero-key fallback using [PublicMusicChartsClient] so users always see live music
 *    cards and can open any song in the visible Brave-shielded YouTube Music Sandbox with 1 tap.
 */
object YoutubeOfficialCatalogClient {
    // Shared with :explorer-youtube's YoutubeCatalogRepository so saving a key in either UI works everywhere.
    private const val PREFS_NAME = "mg_youtube_explorer_isolated_prefs"
    private const val KEY_API_KEY = "yt_data_api_v3_key"
    private const val CACHE_TTL_MS = 15L * 60L * 1000L
    private const val MAX_CACHE_ENTRIES = 24

    private data class CacheEntry(
        val fetchedAtMs: Long,
        val tracks: List<YtClientTrack>
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun getApiKey(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_API_KEY, "").orEmpty()
        if (raw.isEmpty()) return ""
        val plain = SecureCredentialCipher.decrypt(raw).trim()
        if (!SecureCredentialCipher.isEncrypted(raw) && plain.isNotEmpty()) {
            runCatching { prefs.edit().putString(KEY_API_KEY, SecureCredentialCipher.encrypt(plain)).apply() }
        }
        return plain
    }

    fun saveApiKey(context: Context, apiKey: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_API_KEY, SecureCredentialCipher.encrypt(apiKey.trim())).apply()
        cache.clear()
    }

    fun clearCache() {
        cache.clear()
    }

    suspend fun fetchCatalog(
        context: Context,
        query: String,
        quickFilterLabel: String,
        forceRefresh: Boolean = false
    ): YoutubeCatalogFetchResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val filter = quickFilterLabel.trim().ifBlank { "Trending" }
        val apiKey = getApiKey(context)

        if (apiKey.isBlank()) {
            val fallbackCharts = loadPublicFallbackCharts(cleanQuery, filter)
            return@withContext YoutubeCatalogFetchResult(
                tracks = emptyList(),
                chartFallbackItems = fallbackCharts,
                needsApiKey = true
            )
        }

        val cacheKey = "${cleanQuery.lowercase()}|${filter.lowercase()}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cache[cacheKey]?.let { entry ->
                if (now - entry.fetchedAtMs < CACHE_TTL_MS && entry.tracks.isNotEmpty()) {
                    return@withContext YoutubeCatalogFetchResult(
                        tracks = entry.tracks,
                        fromCache = true
                    )
                }
            }
        }

        if (!forceRefresh && !NetworkRateLimiter.allowRequest("yt_official_catalog", minIntervalMs = 450L)) {
            cache[cacheKey]?.let { entry ->
                if (entry.tracks.isNotEmpty()) {
                    return@withContext YoutubeCatalogFetchResult(tracks = entry.tracks, fromCache = true)
                }
            }
        }

        val isDefaultTrending = cleanQuery.isBlank() && filter.equals("Trending", ignoreCase = true)
        val result = if (isDefaultTrending) {
            fetchTrendingMusic(apiKey)
        } else {
            val effectiveQuery = when {
                cleanQuery.isNotBlank() -> cleanQuery
                else -> "$filter hit songs"
            }
            searchMusicWithDurations(apiKey, effectiveQuery)
        }

        result.fold(
            onSuccess = { tracks ->
                if (tracks.isNotEmpty()) {
                    if (cache.size >= MAX_CACHE_ENTRIES) {
                        val oldestKey = cache.entries.minByOrNull { it.value.fetchedAtMs }?.key
                        if (oldestKey != null) cache.remove(oldestKey)
                    }
                    cache[cacheKey] = CacheEntry(System.currentTimeMillis(), tracks)
                }
                YoutubeCatalogFetchResult(
                    tracks = tracks,
                    errorMessage = if (tracks.isEmpty()) "No YouTube Music songs matched this filter." else null
                )
            },
            onFailure = { err ->
                val fallbackCharts = loadPublicFallbackCharts(cleanQuery, filter)
                YoutubeCatalogFetchResult(
                    tracks = emptyList(),
                    chartFallbackItems = fallbackCharts,
                    errorMessage = err.message ?: "Could not reach YouTube Data API v3."
                )
            }
        )
    }

    private suspend fun loadPublicFallbackCharts(query: String, filter: String): List<PublicChartEntry> {
        return runCatching {
            val region = if (filter.equals("English", ignoreCase = true) || filter.equals("Hip Hop", ignoreCase = true)) {
                PublicChartRegion.GLOBAL
            } else {
                PublicChartRegion.INDIA
            }
            val allCharts = PublicMusicChartsClient.fetchTopCharts(
                region = region,
                limit = 20
            ).getOrDefault(emptyList())
            val effective = query.ifBlank {
                if (filter.equals("Trending", ignoreCase = true)) "" else filter
            }.trim().lowercase()
            if (effective.isBlank()) {
                allCharts
            } else {
                val filtered = allCharts.filter {
                    it.title.lowercase().contains(effective) || it.artist.lowercase().contains(effective)
                }
                filtered.ifEmpty { allCharts.take(12) }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchTrendingMusic(apiKey: String): Result<List<YtClientTrack>> = runCatching {
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "https://www.googleapis.com/youtube/v3/videos" +
            "?part=snippet,contentDetails&chart=mostPopular&videoCategoryId=10&regionCode=IN&maxResults=20" +
            "&key=$encodedKey"
        val body = httpGetJson(endpoint)
        parseVideosResponseJson(body)
    }

    private fun searchMusicWithDurations(apiKey: String, query: String): Result<List<YtClientTrack>> = runCatching {
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val searchUrl = "https://www.googleapis.com/youtube/v3/search" +
            "?part=snippet&type=video&videoCategoryId=10&maxResults=20" +
            "&q=$encodedQ&key=$encodedKey"
        val searchBody = httpGetJson(searchUrl)
        val baseTracks = parseSearchResponseJson(searchBody)
        if (baseTracks.isEmpty()) return@runCatching emptyList()

        // Batch-fetch real ISO-8601 durations in 1 extra API call (1 quota unit)
        val ids = baseTracks.map { it.videoId }.distinct().take(20).joinToString(",")
        val durationsById = runCatching {
            val detailsUrl = "https://www.googleapis.com/youtube/v3/videos" +
                "?part=contentDetails&id=${URLEncoder.encode(ids, "UTF-8")}&key=$encodedKey"
            parseVideoDurationsJson(httpGetJson(detailsUrl))
        }.getOrDefault(emptyMap())

        baseTracks.mapNotNull { item ->
            val sec = durationsById[item.videoId] ?: 0
            // Exclude short clips (< 45s) when duration is known
            if (sec in 1..44) return@mapNotNull null
            item.copy(
                durationSec = sec,
                durationText = formatDurationSec(sec)
            )
        }
    }

    private fun httpGetJson(endpoint: String): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", AppVersion.USER_AGENT)
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val apiMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                error(apiMsg.ifBlank { "YouTube API returned HTTP $code" })
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseVideosResponseJson(json: String): List<YtClientTrack> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<YtClientTrack>(items.length())
        val seen = HashSet<String>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val videoId = obj.optString("id").trim()
            if (videoId.isBlank() || !seen.add(videoId)) continue
            val snippet = obj.optJSONObject("snippet") ?: continue
            val durationIso = obj.optJSONObject("contentDetails")?.optString("duration").orEmpty()
            val sec = parseIso8601DurationSec(durationIso)
            if (sec in 1..44) continue
            val title = decodeHtmlEntities(snippet.optString("title").trim())
            if (title.isBlank()) continue
            val artist = cleanChannelArtist(decodeHtmlEntities(snippet.optString("channelTitle").trim()))
            val thumb = extractBestThumbnail(snippet.optJSONObject("thumbnails"), videoId)
            out += YtClientTrack(
                videoId = videoId,
                title = title,
                artist = artist.ifBlank { "YouTube Music" },
                artworkUrl = thumb,
                durationText = formatDurationSec(sec),
                durationSec = sec
            )
        }
        return out
    }

    internal fun parseSearchResponseJson(json: String): List<YtClientTrack> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<YtClientTrack>(items.length())
        val seen = HashSet<String>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val videoId = obj.optJSONObject("id")?.optString("videoId").orEmpty().trim()
            if (videoId.isBlank() || !seen.add(videoId)) continue
            val snippet = obj.optJSONObject("snippet") ?: continue
            val title = decodeHtmlEntities(snippet.optString("title").trim())
            if (title.isBlank()) continue
            val artist = cleanChannelArtist(decodeHtmlEntities(snippet.optString("channelTitle").trim()))
            val thumb = extractBestThumbnail(snippet.optJSONObject("thumbnails"), videoId)
            out += YtClientTrack(
                videoId = videoId,
                title = title,
                artist = artist.ifBlank { "YouTube Music" },
                artworkUrl = thumb,
                durationText = "",
                durationSec = 0
            )
        }
        return out
    }

    internal fun parseVideoDurationsJson(json: String): Map<String, Int> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val items = root.optJSONArray("items") ?: return emptyMap()
        val out = HashMap<String, Int>(items.length())
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            val iso = obj.optJSONObject("contentDetails")?.optString("duration").orEmpty()
            if (id.isNotBlank() && iso.isNotBlank()) {
                out[id] = parseIso8601DurationSec(iso)
            }
        }
        return out
    }

    internal fun parseIso8601DurationSec(iso: String): Int {
        if (iso.isBlank()) return 0
        val rx = Regex("^PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$")
        val match = rx.matchEntire(iso.trim().uppercase()) ?: return 0
        val h = match.groupValues[1].toIntOrNull() ?: 0
        val m = match.groupValues[2].toIntOrNull() ?: 0
        val s = match.groupValues[3].toIntOrNull() ?: 0
        return h * 3600 + m * 60 + s
    }

    internal fun formatDurationSec(sec: Int): String {
        if (sec <= 0) return ""
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    private fun extractBestThumbnail(thumbs: JSONObject?, videoId: String): String {
        return thumbs?.optJSONObject("high")?.optString("url")?.ifBlank { null }
            ?: thumbs?.optJSONObject("medium")?.optString("url")?.ifBlank { null }
            ?: thumbs?.optJSONObject("default")?.optString("url")?.ifBlank { null }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    private fun cleanChannelArtist(channel: String): String {
        return channel
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("VEVO$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun decodeHtmlEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
