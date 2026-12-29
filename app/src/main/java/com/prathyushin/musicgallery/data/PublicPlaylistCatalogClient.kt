package com.prathyushin.musicgallery.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class PublicPlaylistSummary(
    val id: String,
    val title: String,
    val curator: String,
    val trackCount: Int,
    val artworkUrl: String,
    val sourceProvider: String,
    val tracksEndpoint: String,
    val tag: String = ""
)

/**
 * Fetches live, unauthenticated public playlists for the Explore feed (Deezer public chart/search
 * playlists + Audius trending public playlists) with local persistence cache so Explore loads
 * public playlists immediately and supports opening, playing, and saving them to Library.
 */
object PublicPlaylistCatalogClient {
    private const val PREFS_NAME = "mg_public_playlists_cache_v1"
    private const val KEY_CACHED_LIST_PREFIX = "playlists_"
    private const val KEY_CACHED_TS_PREFIX = "playlists_ts_"
    private const val MEMORY_TTL_MS = 15L * 60L * 1000L
    private const val CONNECT_TIMEOUT_MS = 4_500
    private const val READ_TIMEOUT_MS = 6_000

    private val memoryCache = ConcurrentHashMap<String, Pair<Long, List<PublicPlaylistSummary>>>()
    private val tracksCache = ConcurrentHashMap<String, Pair<Long, List<PublicChartEntry>>>()

    fun loadCachedPlaylists(context: Context, cacheKey: String): List<PublicPlaylistSummary> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CACHED_LIST_PREFIX + cacheKey, null) ?: return emptyList()
        return deserializeSummaries(raw)
    }

    suspend fun fetchExplorePlaylists(
        context: Context,
        queryHint: String = "",
        limit: Int = 16,
        forceRefresh: Boolean = false
    ): Result<List<PublicPlaylistSummary>> = withContext(Dispatchers.IO) {
        val cleanHint = queryHint.trim().lowercase()
        val cacheKey = cleanHint.ifBlank { "featured" }
        val now = System.currentTimeMillis()

        if (!forceRefresh) {
            memoryCache[cacheKey]?.let { (ts, cached) ->
                if (now - ts < MEMORY_TTL_MS && cached.isNotEmpty()) {
                    return@withContext Result.success(cached.take(limit))
                }
            }
        }

        val combined = coroutineScope {
            val deezerJob = async {
                if (cleanHint.isBlank()) {
                    fetchDeezerChartPlaylists(limit = 12).getOrDefault(emptyList())
                } else {
                    fetchDeezerSearchPlaylists(query = cleanHint, limit = 12).getOrDefault(emptyList())
                }
            }
            val audiusJob = async {
                if (cleanHint.isBlank()) {
                    fetchAudiusTrendingPlaylists(limit = 8).getOrDefault(emptyList())
                } else {
                    fetchAudiusSearchPlaylists(query = cleanHint, limit = 8).getOrDefault(emptyList())
                }
            }
            val primary = deezerJob.await()
            val secondary = audiusJob.await()
            val deduped = LinkedHashMap<String, PublicPlaylistSummary>()
            (primary + secondary).forEach { pl ->
                val k = pl.title.trim().lowercase()
                if (k.isNotBlank() && !StreamingQualityFilter.containsReligiousContent(pl.title, pl.curator)) {
                    deduped.putIfAbsent(k, pl)
                }
            }
            deduped.values.toList()
        }

        if (combined.isNotEmpty()) {
            val finalList = combined.take(limit)
            memoryCache[cacheKey] = now to finalList
            saveCachedPlaylists(context, cacheKey, finalList, now)
            Result.success(finalList)
        } else {
            val persisted = loadCachedPlaylists(context, cacheKey)
            if (persisted.isNotEmpty()) {
                Result.success(persisted.take(limit))
            } else {
                Result.failure(IllegalStateException("No public playlists available right now"))
            }
        }
    }

    suspend fun fetchPlaylistTracks(
        playlist: PublicPlaylistSummary,
        limit: Int = 35
    ): Result<List<PublicChartEntry>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        tracksCache[playlist.id]?.let { (ts, cached) ->
            if (now - ts < MEMORY_TTL_MS && cached.isNotEmpty()) {
                return@withContext Result.success(cached.take(limit))
            }
        }
        val fetched = when (playlist.sourceProvider) {
            "Audius" -> fetchAudiusPlaylistTracks(playlist.tracksEndpoint, limit)
            else -> fetchDeezerPlaylistTracks(playlist.tracksEndpoint, limit)
        }
        if (fetched.isNotEmpty()) {
            tracksCache[playlist.id] = now to fetched
            Result.success(fetched.take(limit))
        } else {
            Result.failure(IllegalStateException("Could not load tracks for ${playlist.title}"))
        }
    }

    private fun saveCachedPlaylists(
        context: Context,
        cacheKey: String,
        items: List<PublicPlaylistSummary>,
        nowMs: Long
    ) {
        runCatching {
            val arr = JSONArray()
            items.forEach { pl ->
                arr.put(
                    JSONObject().apply {
                        put("id", pl.id)
                        put("title", pl.title)
                        put("curator", pl.curator)
                        put("trackCount", pl.trackCount)
                        put("artworkUrl", pl.artworkUrl)
                        put("sourceProvider", pl.sourceProvider)
                        put("tracksEndpoint", pl.tracksEndpoint)
                        put("tag", pl.tag)
                    }
                )
            }
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_LIST_PREFIX + cacheKey, arr.toString())
                .putLong(KEY_CACHED_TS_PREFIX + cacheKey, nowMs)
                .apply()
        }
    }

    internal fun deserializeSummaries(raw: String): List<PublicPlaylistSummary> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").trim()
                val title = o.optString("title").trim()
                if (id.isBlank() || title.isBlank()) return@mapNotNull null
                PublicPlaylistSummary(
                    id = id,
                    title = title,
                    curator = o.optString("curator", "Public Curator"),
                    trackCount = o.optInt("trackCount", 0),
                    artworkUrl = o.optString("artworkUrl", ""),
                    sourceProvider = o.optString("sourceProvider", "Public"),
                    tracksEndpoint = o.optString("tracksEndpoint", ""),
                    tag = o.optString("tag", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun httpGet(urlString: String): String? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) null
                else conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun fetchDeezerChartPlaylists(limit: Int): Result<List<PublicPlaylistSummary>> {
        val body = httpGet("https://api.deezer.com/chart/0/playlists?limit=$limit")
            ?: return Result.failure(IllegalStateException("Public chart playlists unavailable"))
        return Result.success(parseDeezerPlaylistsJson(body, limit, tag = "Trending"))
    }

    private fun fetchDeezerSearchPlaylists(query: String, limit: Int): Result<List<PublicPlaylistSummary>> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("https://api.deezer.com/search/playlist?q=$enc&limit=$limit")
            ?: return Result.failure(IllegalStateException("Public playlist search unavailable"))
        return Result.success(parseDeezerPlaylistsJson(body, limit, tag = query.replaceFirstChar { it.uppercase() }))
    }

    private fun fetchDeezerPlaylistTracks(endpoint: String, limit: Int): List<PublicChartEntry> {
        if (endpoint.isBlank()) return emptyList()
        val body = httpGet(endpoint) ?: return emptyList()
        return parseDeezerPlaylistTracksJson(body, limit)
    }

    private fun fetchAudiusTrendingPlaylists(limit: Int): Result<List<PublicPlaylistSummary>> {
        val body = httpGet("https://discoveryprovider.audius.co/v1/playlists/trending?app_name=MusicGallery&limit=$limit")
            ?: return Result.failure(IllegalStateException("Open trending playlists unavailable"))
        return Result.success(parseAudiusPlaylistsJson(body, limit, tag = "Open Indie"))
    }

    private fun fetchAudiusSearchPlaylists(query: String, limit: Int): Result<List<PublicPlaylistSummary>> {
        val enc = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("https://discoveryprovider.audius.co/v1/playlists/search?query=$enc&app_name=MusicGallery&limit=$limit")
            ?: return Result.failure(IllegalStateException("Open playlist search unavailable"))
        return Result.success(parseAudiusPlaylistsJson(body, limit, tag = query.replaceFirstChar { it.uppercase() }))
    }

    private fun fetchAudiusPlaylistTracks(endpoint: String, limit: Int): List<PublicChartEntry> {
        if (endpoint.isBlank()) return emptyList()
        val body = httpGet(endpoint) ?: return emptyList()
        return parseAudiusPlaylistTracksJson(body, limit)
    }

    internal fun parseDeezerPlaylistsJson(body: String, limit: Int, tag: String = ""): List<PublicPlaylistSummary> {
        return runCatching {
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: return@runCatching emptyList()
            val out = ArrayList<PublicPlaylistSummary>()
            for (i in 0 until minOf(data.length(), limit)) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                if (id.isBlank() || title.isBlank()) continue
                val userObj = obj.optJSONObject("user")
                val curator = userObj?.optString("name")?.takeIf { it.isNotBlank() } ?: "Editorial"
                val trackCount = obj.optInt("nb_tracks", 0)
                val art = obj.optString("picture_xl")
                    .ifBlank { obj.optString("picture_big") }
                    .ifBlank { obj.optString("picture_medium") }
                val tracklist = obj.optString("tracklist").ifBlank { "https://api.deezer.com/playlist/$id/tracks" }
                out += PublicPlaylistSummary(
                    id = "pub_pl_$id",
                    title = title,
                    curator = curator,
                    trackCount = trackCount,
                    artworkUrl = art,
                    sourceProvider = "Public Charts",
                    tracksEndpoint = tracklist,
                    tag = tag
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    internal fun parseDeezerPlaylistTracksJson(body: String, limit: Int): List<PublicChartEntry> {
        return runCatching {
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: return@runCatching emptyList()
            val out = ArrayList<PublicChartEntry>()
            for (i in 0 until minOf(data.length(), limit)) {
                val obj = data.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val artist = obj.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
                if (title.isBlank() || artist.isBlank()) continue
                val durationSec = obj.optLong("duration", 0L)
                if (durationSec in 1L..59L) continue
                val albumObj = obj.optJSONObject("album")
                val album = albumObj?.optString("title").orEmpty()
                val art = albumObj?.optString("cover_xl")
                    ?.ifBlank { albumObj.optString("cover_big") }
                    ?.ifBlank { albumObj.optString("cover_medium") }
                    .orEmpty()
                val preview = obj.optString("preview").takeIf { it.startsWith("http") }
                out += PublicChartEntry(
                    rank = out.size + 1,
                    title = title,
                    artist = artist,
                    album = album,
                    artworkUrl = art,
                    durationMs = durationSec * 1000L,
                    previewUrl = preview
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    internal fun parseAudiusPlaylistsJson(body: String, limit: Int, tag: String = ""): List<PublicPlaylistSummary> {
        return runCatching {
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: return@runCatching emptyList()
            val out = ArrayList<PublicPlaylistSummary>()
            for (i in 0 until minOf(data.length(), limit)) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("playlist_name").trim()
                if (id.isBlank() || title.isBlank()) continue
                val curator = obj.optJSONObject("user")?.optString("name")?.takeIf { it.isNotBlank() } ?: "Community"
                val artObj = obj.optJSONObject("artwork")
                val art = artObj?.optString("1000x1000")
                    ?.ifBlank { artObj.optString("480x480") }
                    ?.ifBlank { artObj.optString("150x150") }
                    .orEmpty()
                val count = obj.optJSONArray("playlist_contents")?.length() ?: obj.optInt("track_count", 0)
                out += PublicPlaylistSummary(
                    id = "open_pl_$id",
                    title = title,
                    curator = curator,
                    trackCount = count,
                    artworkUrl = art,
                    sourceProvider = "Audius",
                    tracksEndpoint = "https://discoveryprovider.audius.co/v1/playlists/$id/tracks?app_name=MusicGallery",
                    tag = tag
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    internal fun parseAudiusPlaylistTracksJson(body: String, limit: Int): List<PublicChartEntry> {
        return runCatching {
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: return@runCatching emptyList()
            val out = ArrayList<PublicChartEntry>()
            for (i in 0 until minOf(data.length(), limit)) {
                val obj = data.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val artist = obj.optJSONObject("user")?.optString("name")?.trim().orEmpty()
                if (title.isBlank() || artist.isBlank()) continue
                val durationSec = obj.optLong("duration", 0L)
                if (durationSec in 1L..59L) continue
                val artObj = obj.optJSONObject("artwork")
                val art = artObj?.optString("1000x1000")
                    ?.ifBlank { artObj.optString("480x480") }
                    .orEmpty()
                val trackId = obj.optString("id").trim()
                val streamUrl = if (trackId.isNotBlank()) {
                    "https://discoveryprovider.audius.co/v1/tracks/$trackId/stream?app_name=MusicGallery"
                } else null
                out += PublicChartEntry(
                    rank = out.size + 1,
                    title = title,
                    artist = artist,
                    album = obj.optString("genre", "Public Playlist"),
                    artworkUrl = art,
                    durationMs = durationSec * 1000L,
                    previewUrl = streamUrl
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
