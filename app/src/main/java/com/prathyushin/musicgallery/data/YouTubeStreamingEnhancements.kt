package com.prathyushin.musicgallery.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Base64
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

data class YouTubeVideoResult(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String = "",
    val description: String = ""
)

data class YouTubeVideoChapter(
    val timestampSec: Int,
    val formattedTime: String,
    val title: String
)

data class YouTubePlaylistSummary(
    val playlistId: String,
    val title: String,
    val itemCount: Int,
    val thumbnailUrl: String = ""
)

data class YouTubePlaylistItem(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String = ""
)

enum class PlaylistMatchKind {
    MATCHED_LOCAL,
    MATCHED_ONLINE,
    YOUTUBE_HANDOFF
}

data class PlaylistMatchResult(
    val sourceItem: YouTubePlaylistItem,
    val kind: PlaylistMatchKind,
    val matchedTrack: Track? = null,
    val matchScore: Double = 0.0,
    val youtubeMusicUrl: String = "https://music.youtube.com/watch?v=${sourceItem.videoId}"
)

enum class StreamQualityTier(val label: String, val bitrateKbps: Int) {
    DATA_SAVER_128K("Data Saver (128k)", 128),
    BALANCED_192K("Balanced (192k)", 192),
    HIGH_320K("High (320k)", 320),
    LOSSLESS_FLAC("Lossless / FLAC", 1411);

    companion object {
        fun fromName(name: String?, fallback: StreamQualityTier): StreamQualityTier {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: fallback
        }
    }
}

data class StreamQualitySettings(
    val wifiQuality: StreamQualityTier = StreamQualityTier.LOSSLESS_FLAC,
    val cellularQuality: StreamQualityTier = StreamQualityTier.DATA_SAVER_128K,
    val prefetchNextTrack: Boolean = true,
    val autoCatalogFallback: Boolean = true,
    val cacheCapMb: Int = DEFAULT_CACHE_CAP_MB,
    val onlineMixPercent: Int = DEFAULT_ONLINE_MIX_PERCENT
) {
    val onlineMixFraction: Double get() = onlineMixPercent.coerceIn(0, 100) / 100.0
    val cacheCapBytes: Long get() = cacheCapMb.coerceIn(MIN_CACHE_CAP_MB, MAX_CACHE_CAP_MB).toLong() * 1024L * 1024L

    companion object {
        const val MIN_CACHE_CAP_MB = 512
        const val MAX_CACHE_CAP_MB = 4096
        const val DEFAULT_CACHE_CAP_MB = 512
        const val DEFAULT_ONLINE_MIX_PERCENT = 20
        val CACHE_CAP_PRESETS_MB = listOf(512, 1024, 2048, 4096)
    }
}

data class OriginalMatchCandidate(
    val track: Track,
    val sourceBadge: String,
    val score: Double,
    val isLocal: Boolean
)

/**
 * Official YouTube Data API v3 & Google OAuth (`youtube.readonly`) client.
 * Uses only official YouTube API endpoints and user-provided API keys / OAuth tokens.
 */
object YouTubeDataApiClient {
    const val GOOGLE_OAUTH_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
    const val YOUTUBE_READONLY_SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
    const val DEFAULT_REDIRECT_URI = "musicgallery://youtube-callback"

    fun generatePkceVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun computePkceChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generateOAuthState(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return runCatching {
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }.getOrElse {
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }
    }

    fun buildGoogleOAuthUrl(
        clientId: String,
        codeChallenge: String,
        redirectUri: String = DEFAULT_REDIRECT_URI,
        state: String = generateOAuthState()
    ): String {
        val encClient = URLEncoder.encode(clientId.trim(), "UTF-8")
        val encRedirect = URLEncoder.encode(redirectUri, "UTF-8")
        val encScope = URLEncoder.encode(YOUTUBE_READONLY_SCOPE, "UTF-8")
        val encChallenge = URLEncoder.encode(codeChallenge, "UTF-8")
        val encState = URLEncoder.encode(state, "UTF-8")
        return "$GOOGLE_OAUTH_AUTH_URL?client_id=$encClient&redirect_uri=$encRedirect" +
            "&response_type=code&scope=$encScope&access_type=offline&code_challenge=$encChallenge&code_challenge_method=S256&state=$encState"
    }

    suspend fun searchMusicVideos(
        query: String,
        apiKey: String,
        maxResults: Int = 8
    ): Result<List<YouTubeVideoResult>> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "YouTube Data API v3 key is required" }
            val cleanQ = InputSanitizer.sanitizeSearchQuery(query, 90)
            require(cleanQ.isNotBlank()) { "Search query is empty" }
            val encQ = URLEncoder.encode(cleanQ, "UTF-8")
            val encKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val endpoint = "https://www.googleapis.com/youtube/v3/search" +
                "?part=snippet&type=video&videoCategoryId=10&maxResults=${maxResults.coerceIn(1, 15)}&q=$encQ&key=$encKey"
            val body = httpGet(endpoint)
            parseSearchJson(body)
        }
    }

    suspend fun fetchVideoDescription(
        videoId: String,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "YouTube Data API v3 key is required" }
            val safeId = videoId.replace(Regex("[^A-Za-z0-9_-]"), "").take(11)
            require(safeId.length == 11) { "Invalid YouTube video ID" }
            val encKey = URLEncoder.encode(apiKey.trim(), "UTF-8")
            val endpoint = "https://www.googleapis.com/youtube/v3/videos?part=snippet&id=$safeId&key=$encKey"
            val body = httpGet(endpoint)
            parseVideoDescriptionJson(body)
        }
    }

    suspend fun fetchUserPlaylists(accessToken: String): Result<List<YouTubePlaylistSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(accessToken.isNotBlank()) { "Google OAuth access token is required" }
                val endpoint = "https://www.googleapis.com/youtube/v3/playlists" +
                    "?part=snippet,contentDetails&mine=true&maxResults=25"
                val body = httpGet(endpoint, bearerToken = accessToken.trim())
                parsePlaylistsJson(body)
            }
        }

    suspend fun fetchPlaylistItems(
        playlistId: String,
        accessToken: String,
        maxResults: Int = 50
    ): Result<List<YouTubePlaylistItem>> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "Google OAuth access token is required" }
            val safePid = URLEncoder.encode(playlistId.trim(), "UTF-8")
            val endpoint = "https://www.googleapis.com/youtube/v3/playlistItems" +
                "?part=snippet&playlistId=$safePid&maxResults=${maxResults.coerceIn(1, 50)}"
            val body = httpGet(endpoint, bearerToken = accessToken.trim())
            parsePlaylistItemsJson(body)
        }
    }

    internal fun parseSearchJson(json: String): List<YouTubeVideoResult> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<YouTubeVideoResult>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val idObj = item.optJSONObject("id")
            val videoId = idObj?.optString("videoId").orEmpty().trim()
            if (videoId.length != 11) continue
            val snippet = item.optJSONObject("snippet") ?: continue
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumbUrl = thumbs?.optJSONObject("high")?.optString("url")
                ?: thumbs?.optJSONObject("medium")?.optString("url")
                ?: thumbs?.optJSONObject("default")?.optString("url")
                ?: ""
            out += YouTubeVideoResult(
                videoId = videoId,
                title = decodeHtmlEntities(snippet.optString("title").orEmpty()),
                channelTitle = decodeHtmlEntities(snippet.optString("channelTitle").orEmpty()),
                thumbnailUrl = thumbUrl,
                description = snippet.optString("description").orEmpty()
            )
        }
        return out
    }

    internal fun parseVideoDescriptionJson(json: String): String {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return ""
        val first = items.optJSONObject(0) ?: return ""
        return first.optJSONObject("snippet")?.optString("description").orEmpty()
    }

    internal fun parsePlaylistsJson(json: String): List<YouTubePlaylistSummary> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<YouTubePlaylistSummary>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id").orEmpty().trim()
            if (id.isBlank()) continue
            val snippet = item.optJSONObject("snippet") ?: continue
            val details = item.optJSONObject("contentDetails")
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumbUrl = thumbs?.optJSONObject("medium")?.optString("url")
                ?: thumbs?.optJSONObject("default")?.optString("url")
                ?: ""
            out += YouTubePlaylistSummary(
                playlistId = id,
                title = decodeHtmlEntities(snippet.optString("title", "Untitled Playlist")),
                itemCount = details?.optInt("itemCount", 0) ?: 0,
                thumbnailUrl = thumbUrl
            )
        }
        return out
    }

    internal fun parsePlaylistItemsJson(json: String): List<YouTubePlaylistItem> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<YouTubePlaylistItem>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val snippet = item.optJSONObject("snippet") ?: continue
            val resId = snippet.optJSONObject("resourceId")
            val videoId = resId?.optString("videoId").orEmpty().trim()
            if (videoId.length != 11) continue
            val title = decodeHtmlEntities(snippet.optString("title").orEmpty())
            if (title.equals("Deleted video", ignoreCase = true) || title.equals("Private video", ignoreCase = true)) {
                continue
            }
            val channel = decodeHtmlEntities(
                snippet.optString("videoOwnerChannelTitle").ifBlank { snippet.optString("channelTitle") }
            )
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumbUrl = thumbs?.optJSONObject("medium")?.optString("url")
                ?: thumbs?.optJSONObject("default")?.optString("url")
                ?: ""
            out += YouTubePlaylistItem(
                videoId = videoId,
                title = title,
                channelTitle = channel,
                thumbnailUrl = thumbUrl
            )
        }
        return out
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }

    private fun httpGet(url: String, bearerToken: String? = null): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("YouTube API HTTP $code")
            }
            text
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Extracts timestamped tracklist chapters (e.g. `00:00 Intro`, `1:04:15 Finale`) from
 * YouTube concert/DJ-set descriptions or user-pasted tracklists.
 */
object YouTubeChapterParser {
    private val CHAPTER_REGEX = Regex("""^(?:\d+[.)]\s*)?[\[\(]?(\d{1,2}:\d{2}(?::\d{2})?)[\]\)]?\s*[-–—|:•]?\s*(.+)""")
    private val TRAILING_TS_REGEX = Regex("""^(.+?)\s*[-–—|:•]?\s*[\[\(]?(\d{1,2}:\d{2}(?::\d{2})?)[\]\)]?\s*$""")

    fun parseChapters(description: String): List<YouTubeVideoChapter> {
        if (description.isBlank()) return emptyList()
        val chapters = LinkedHashMap<Int, YouTubeVideoChapter>()
        description.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.length < 4) return@forEach
            val leadMatch = CHAPTER_REGEX.find(line)
            val pair = if (leadMatch != null) {
                leadMatch.groupValues[1] to leadMatch.groupValues[2]
            } else {
                val trailMatch = TRAILING_TS_REGEX.find(line)
                if (trailMatch != null) trailMatch.groupValues[2] to trailMatch.groupValues[1] else null
            } ?: return@forEach

            val seconds = parseTimestampToSeconds(pair.first) ?: return@forEach
            val cleanTitle = pair.second
                .trim()
                .replace(Regex("""^[\d.)\s\-–—|:•]+"""), "")
                .trim()
            if (cleanTitle.length >= 2 && !chapters.containsKey(seconds)) {
                chapters[seconds] = YouTubeVideoChapter(
                    timestampSec = seconds,
                    formattedTime = formatSeconds(seconds),
                    title = cleanTitle.take(80)
                )
            }
        }
        return chapters.values.sortedBy { it.timestampSec }
    }

    fun parseTimestampToSeconds(ts: String): Int? {
        val parts = ts.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> {
                val (m, s) = parts
                if (s in 0..59 && m >= 0) m * 60 + s else null
            }
            3 -> {
                val (h, m, s) = parts
                if (h >= 0 && m in 0..59 && s in 0..59) h * 3600 + m * 60 + s else null
            }
            else -> null
        }
    }

    fun formatSeconds(totalSec: Int): String {
        val safe = totalSec.coerceAtLeast(0)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
    }

    /**
     * Builds the JavaScript command to seek the official embedded YouTube IFrame player to [seconds].
     */
    fun buildIFrameSeekJs(seconds: Int): String {
        val safeSec = seconds.coerceAtLeast(0)
        return "document.getElementById('mgYtPlayer')?.contentWindow?.postMessage(" +
            "'{\"event\":\"command\",\"func\":\"seekTo\",\"args\":[$safeSec,true]}', '*');"
    }
}

/**
 * Matches imported YouTube / YouTube Music playlist items against the user's local library
 * and open/self-hosted streaming catalog pool, falling back to official YouTube Music handoff.
 */
object YouTubePlaylistMatcher {
    private val NOISE_REGEX = Regex(
        """\((?:official|lyric|audio|video|hd|4k|hq|music video|visualizer|mv|full)[^)]*\)|\[(?:official|lyric|audio|video|hd|4k|hq|mv)[^\]]*]""",
        RegexOption.IGNORE_CASE
    )

    fun cleanYouTubeTitle(rawTitle: String, channelTitle: String): Pair<String, String> {
        val stripped = rawTitle.replace(NOISE_REGEX, " ").replace(Regex("""\s+"""), " ").trim()
        val splitParts = stripped.split(Regex("""\s[-–—|]\s"""), limit = 2)
        return if (splitParts.size == 2 && splitParts[0].length in 2..48 && splitParts[1].length >= 2) {
            splitParts[1].trim() to splitParts[0].trim()
        } else {
            val cleanArtist = channelTitle
                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
                .trim()
            stripped to cleanArtist
        }
    }

    fun matchImportedItems(
        items: List<YouTubePlaylistItem>,
        localTracks: List<Track>,
        onlinePool: List<Track>
    ): List<PlaylistMatchResult> {
        val localKeys = localTracks.map { it to HybridEndlessQueueEngine.canonicalCompositionKey(it) }
        val onlineKeys = onlinePool.map { it to HybridEndlessQueueEngine.canonicalCompositionKey(it) }

        return items.map { item ->
            val (cleanTitle, cleanArtist) = cleanYouTubeTitle(item.title, item.channelTitle)
            val probe = Track(
                id = -1L,
                title = cleanTitle,
                artist = cleanArtist,
                album = "",
                durationMs = 0L
            )
            val bestLocal = findBestMatch(probe, cleanArtist, localKeys)
            if (bestLocal != null && bestLocal.second >= 0.72) {
                PlaylistMatchResult(
                    sourceItem = item,
                    kind = PlaylistMatchKind.MATCHED_LOCAL,
                    matchedTrack = bestLocal.first,
                    matchScore = bestLocal.second
                )
            } else {
                val bestOnline = findBestMatch(probe, cleanArtist, onlineKeys)
                if (bestOnline != null && bestOnline.second >= 0.72) {
                    PlaylistMatchResult(
                        sourceItem = item,
                        kind = PlaylistMatchKind.MATCHED_ONLINE,
                        matchedTrack = bestOnline.first,
                        matchScore = bestOnline.second
                    )
                } else {
                    PlaylistMatchResult(
                        sourceItem = item,
                        kind = PlaylistMatchKind.YOUTUBE_HANDOFF,
                        matchedTrack = null,
                        matchScore = 0.0
                    )
                }
            }
        }
    }

    private fun findBestMatch(
        probe: Track,
        probeArtist: String,
        pool: List<Pair<Track, String>>
    ): Pair<Track, Double>? {
        val probeKey = HybridEndlessQueueEngine.canonicalCompositionKey(probe)
        val probeTokens = probeKey.split(" ").filter { it.length >= 2 }.toSet()
        if (probeTokens.isEmpty()) return null
        val artistNorm = probeArtist.lowercase().trim()

        var bestTrack: Track? = null
        var bestScore = 0.0
        for ((cand, candKey) in pool) {
            if (candKey.isBlank()) continue
            var score = when {
                candKey == probeKey -> 0.90
                else -> {
                    val candTokens = candKey.split(" ").filter { it.length >= 2 }.toSet()
                    val shared = probeTokens.count { it in candTokens }
                    if (shared == 0) 0.0
                    else (shared.toDouble() / (probeTokens.size + candTokens.size - shared).coerceAtLeast(1)) * 0.85
                }
            }
            if (score <= 0.0) continue
            val candArtist = cand.artist.lowercase().trim()
            if (artistNorm.isNotBlank() && candArtist.isNotBlank() &&
                (candArtist.contains(artistNorm) || artistNorm.contains(candArtist))
            ) {
                score += 0.15
            }
            if (!HybridEndlessQueueEngine.isDerivativeEdit(cand)) {
                score += 0.05
            }
            if (score > bestScore) {
                bestScore = score
                bestTrack = cand
            }
        }
        return bestTrack?.let { it to bestScore.coerceAtMost(1.0) }
    }
}

/**
 * Network-aware streaming quality controller, gapless next-track pre-buffering,
 * and automatic cross-catalog fallback settings.
 */
class StreamQualityPolicyStore(context: Context) {
    private val prefs = context.getSharedPreferences("music_gallery_stream_quality", Context.MODE_PRIVATE)

    fun load(): StreamQualitySettings {
        return StreamQualitySettings(
            wifiQuality = StreamQualityTier.fromName(
                prefs.getString(KEY_WIFI, null),
                StreamQualityTier.LOSSLESS_FLAC
            ),
            cellularQuality = StreamQualityTier.fromName(
                prefs.getString(KEY_CELLULAR, null),
                StreamQualityTier.DATA_SAVER_128K
            ),
            prefetchNextTrack = prefs.getBoolean(KEY_PREFETCH, true),
            autoCatalogFallback = prefs.getBoolean(KEY_FALLBACK, true),
            cacheCapMb = prefs.getInt(KEY_CACHE_CAP_MB, StreamQualitySettings.DEFAULT_CACHE_CAP_MB)
                .coerceIn(StreamQualitySettings.MIN_CACHE_CAP_MB, StreamQualitySettings.MAX_CACHE_CAP_MB),
            onlineMixPercent = prefs.getInt(KEY_ONLINE_MIX_PERCENT, StreamQualitySettings.DEFAULT_ONLINE_MIX_PERCENT)
                .coerceIn(0, 100)
        )
    }

    fun save(settings: StreamQualitySettings) {
        prefs.edit()
            .putString(KEY_WIFI, settings.wifiQuality.name)
            .putString(KEY_CELLULAR, settings.cellularQuality.name)
            .putBoolean(KEY_PREFETCH, settings.prefetchNextTrack)
            .putBoolean(KEY_FALLBACK, settings.autoCatalogFallback)
            .putInt(
                KEY_CACHE_CAP_MB,
                settings.cacheCapMb.coerceIn(StreamQualitySettings.MIN_CACHE_CAP_MB, StreamQualitySettings.MAX_CACHE_CAP_MB)
            )
            .putInt(KEY_ONLINE_MIX_PERCENT, settings.onlineMixPercent.coerceIn(0, 100))
            .apply()
    }

    companion object {
        private const val KEY_WIFI = "wifi_quality"
        private const val KEY_CELLULAR = "cellular_quality"
        private const val KEY_PREFETCH = "prefetch_next_track"
        private const val KEY_FALLBACK = "auto_catalog_fallback"
        private const val KEY_CACHE_CAP_MB = "audio_cache_cap_mb"
        private const val KEY_ONLINE_MIX_PERCENT = "online_mix_percent"
    }
}

object StreamQualityAndPrefetchEngine {
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastPrefetchedUri: String? = null

    fun isOnUnmeteredWifi(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(true)
    }

    fun resolveActiveQualityTier(
        settings: StreamQualitySettings,
        isUnmeteredWifi: Boolean
    ): StreamQualityTier {
        return if (isUnmeteredWifi) settings.wifiQuality else settings.cellularQuality
    }

    /**
     * Applies bitrate caps to supported self-hosted and open-licensed streaming URLs
     * (OpenSubsonic `maxBitRate`, Jellyfin `maxStreamingBitrate`, Jamendo `audioformat`).
     */
    fun applyQualityCapToUrl(url: String, tier: StreamQualityTier): String {
        if (url.isBlank() || (!url.startsWith("http://", true) && !url.startsWith("https://", true))) {
            return url
        }
        val lower = url.lowercase()
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return url
        return when {
            lower.contains("/rest/stream") -> {
                if (tier == StreamQualityTier.LOSSLESS_FLAC) url
                else replaceOrAppendQueryParam(parsed, "maxBitRate", tier.bitrateKbps.toString())
            }
            lower.contains("/audio/") && lower.contains("universal") -> {
                if (tier == StreamQualityTier.LOSSLESS_FLAC) url
                else replaceOrAppendQueryParam(parsed, "maxStreamingBitrate", (tier.bitrateKbps * 1000).toString())
            }
            lower.contains("jamendo.com") && lower.contains("audioformat=") -> {
                val fmt = if (tier == StreamQualityTier.LOSSLESS_FLAC) "flac" else "mp32"
                replaceOrAppendQueryParam(parsed, "audioformat", fmt)
            }
            else -> url
        }
    }

    private fun replaceOrAppendQueryParam(uri: Uri, key: String, value: String): String {
        val builder = uri.buildUpon().clearQuery()
        var replaced = false
        for (name in uri.queryParameterNames) {
            if (name.equals(key, ignoreCase = true)) {
                builder.appendQueryParameter(key, value)
                replaced = true
            } else {
                uri.getQueryParameters(name).forEach { v -> builder.appendQueryParameter(name, v) }
            }
        }
        if (!replaced) builder.appendQueryParameter(key, value)
        return builder.build().toString()
    }

    /**
     * Non-blocking next-track pre-buffer: warms up HTTP connection & first 192 KB of the upcoming
     * online track so transitions between online streams feel gapless.
     */
    fun prebufferNextTrackAsync(context: Context, nextTrack: Track?) {
        if (nextTrack == null || !HybridEndlessQueueEngine.isOnlineTrack(nextTrack)) return
        if (HybridEndlessQueueEngine.isLiveRadioTrack(nextTrack)) return
        val rawUri = nextTrack.contentUri.orEmpty()
        if (!rawUri.startsWith("http://", true) && !rawUri.startsWith("https://", true)) return
        if (lastPrefetchedUri == rawUri) return

        val settings = StreamQualityPolicyStore(context).load()
        if (!settings.prefetchNextTrack) return
        val tier = resolveActiveQualityTier(settings, isOnUnmeteredWifi(context))
        val targetUrl = applyQualityCapToUrl(rawUri, tier)
        lastPrefetchedUri = rawUri

        prefetchScope.launch {
            runCatching {
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    requestMethod = "GET"
                    setRequestProperty("Range", "bytes=0-196607")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val buf = ByteArray(16_384)
                        conn.inputStream.use { stream ->
                            var readTotal = 0
                            while (readTotal < 196_608) {
                                val n = stream.read(buf)
                                if (n <= 0) break
                                readTotal += n
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }
    }
}

/**
 * Cross-catalog "Find Clean Original" matcher: strips derivative spam words from a track
 * and locates clean original or local lossless equivalents across local library + open/self-hosted catalogs.
 */
object CrossCatalogOriginalMatcher {
    fun buildCleanSearchQuery(track: Track): String {
        val coreTitle = HybridEndlessQueueEngine.canonicalCompositionKey(track)
        val artist = InputSanitizer.sanitizeSearchQuery(track.artist, 40)
            .takeUnless {
                it.isBlank() ||
                    it.contains("dj ", ignoreCase = true) ||
                    it.contains("lofi", ignoreCase = true) ||
                    it.contains("uploader", ignoreCase = true) ||
                    it.equals("Open Music Artist", ignoreCase = true) ||
                    it.equals("Audius Artist", ignoreCase = true)
            }.orEmpty()
        return "$coreTitle $artist".trim().ifBlank { track.title }
    }

    fun rankCleanOriginals(
        target: Track,
        localLibrary: List<Track>,
        onlineCandidates: List<Track>
    ): List<OriginalMatchCandidate> {
        val targetCore = HybridEndlessQueueEngine.canonicalCompositionKey(target)
        val targetTokens = targetCore.split(" ").filter { it.length >= 2 }.toSet()
        if (targetTokens.isEmpty()) return emptyList()

        val results = mutableListOf<OriginalMatchCandidate>()
        val seenKeys = mutableSetOf<String>()

        fun evaluate(cand: Track, isLocal: Boolean) {
            if (cand.id == target.id) return
            val candCore = HybridEndlessQueueEngine.canonicalCompositionKey(cand)
            val candTokens = candCore.split(" ").filter { it.length >= 2 }.toSet()
            if (candTokens.isEmpty()) return
            val shared = targetTokens.count { it in candTokens }
            if (shared == 0) return
            val jaccard = shared.toDouble() / (targetTokens.size + candTokens.size - shared).coerceAtLeast(1)
            if (jaccard < 0.55) return

            val isDeriv = HybridEndlessQueueEngine.isDerivativeEdit(cand)
            var score = jaccard * 0.70
            if (!isDeriv) score += 0.35 else score -= 0.40
            if (isLocal) score += 0.25
            if (cand.filePath.endsWith(".flac", true) || cand.filePath.endsWith(".wav", true) || cand.filePath.endsWith(".alac", true)) {
                score += 0.12
            }
            if (cand.durationMs in 120_000L..420_000L) score += 0.06

            val dedupKey = "${cand.id}|${cand.normalizedMatchKey()}"
            if (seenKeys.add(dedupKey) && score > 0.35) {
                val badge = when {
                    isLocal && (cand.filePath.endsWith(".flac", true) || cand.filePath.endsWith(".wav", true) || cand.filePath.endsWith(".alac", true)) -> "Local Lossless"
                    isLocal -> "Local Library"
                    isDeriv -> "Alternate Edit"
                    cand.album.contains("Jamendo", true) -> "Jamendo Original"
                    cand.album.contains("Funkwhale", true) -> "Funkwhale Clean"
                    cand.album.contains("Audius", true) -> "Audius Clean"
                    else -> "Clean Original"
                }
                results += OriginalMatchCandidate(
                    track = cand,
                    sourceBadge = badge,
                    score = score,
                    isLocal = isLocal
                )
            }
        }

        localLibrary.forEach { evaluate(it, isLocal = true) }
        onlineCandidates.forEach { evaluate(it, isLocal = false) }

        return results.sortedByDescending { it.score }.take(10)
    }

    suspend fun searchCleanOriginalsAcrossCatalogs(
        context: Context,
        target: Track,
        localLibrary: List<Track>
    ): List<OriginalMatchCandidate> = withContext(Dispatchers.IO) {
        val query = buildCleanSearchQuery(target)
        val onlinePool = mutableListOf<Track>()
        for (provider in MusicSourceRegistry.allProviders()) {
            runCatching {
                provider.search(context, query, limit = 6).onSuccess { hits ->
                    onlinePool += hits
                }
            }
        }
        runCatching {
            val megaTracks = FreeMusicMegaAggregator.fetchUnifiedPage(
                query = query,
                pageIndex = 1,
                limitPerSource = 6
            ).getOrDefault(emptyList())
            onlinePool += megaTracks.map { it.toTrack() }
        }
        rankCleanOriginals(target, localLibrary, onlinePool)
    }
}
