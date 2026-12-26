package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

enum class PublicChartRegion(
    val label: String,
    val countryCode: String
) {
    INDIA("India", "in"),
    GLOBAL("Global", "global"),
    USA("USA", "us"),
    UK("UK", "gb")
}

data class PublicChartEntry(
    val rank: Int,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String = "",
    val genre: String = "",
    val previewUrl: String? = null
)

sealed class ChartResolutionOutcome {
    data class ResolvedOpenTrack(val track: Track, val isPreviewFallback: Boolean = false) : ChartResolutionOutcome()
    data class FallbackSearchQuery(val query: String) : ChartResolutionOutcome()
}

/**
 * Layer 1 — Zero-tracking live public music charts.
 *
 * Fetches free, unauthenticated public regional & global chart feeds (iTunes RSS Top Songs
 * and Deezer Public Charts — zero API keys, zero backend storage, zero user telemetry)
 * and resolves each chart song directly against Music Gallery's open streaming platform.
 */
object PublicMusicChartsClient {
    private const val CONNECT_TIMEOUT_MS = 4_500
    private const val READ_TIMEOUT_MS = 6_000
    private const val CACHE_TTL_MS = 15L * 60L * 1000L
    private const val DEFAULT_LIMIT = 25

    private val chartCache = ConcurrentHashMap<PublicChartRegion, Pair<Long, List<PublicChartEntry>>>()

    suspend fun fetchTopCharts(
        region: PublicChartRegion,
        limit: Int = DEFAULT_LIMIT,
        forceRefresh: Boolean = false
    ): Result<List<PublicChartEntry>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            chartCache[region]?.let { (cachedAt, entries) ->
                if (now - cachedAt < CACHE_TTL_MS && entries.isNotEmpty()) {
                    return@withContext Result.success(entries.take(limit))
                }
            }
        }

        val fetched = when (region) {
            PublicChartRegion.GLOBAL -> {
                val deezer = fetchDeezerGlobalChart(limit).getOrNull().orEmpty()
                if (deezer.isNotEmpty()) {
                    deezer
                } else {
                    fetchItunesCountryChart("us", limit).getOrNull().orEmpty()
                }
            }
            else -> {
                val itunes = fetchItunesCountryChart(region.countryCode, limit).getOrNull().orEmpty()
                if (itunes.isNotEmpty()) {
                    itunes
                } else {
                    fetchDeezerGlobalChart(limit).getOrNull().orEmpty()
                }
            }
        }

        if (fetched.isNotEmpty()) {
            chartCache[region] = now to fetched
            Result.success(fetched.take(limit))
        } else {
            chartCache[region]?.second?.takeIf { it.isNotEmpty() }?.let { stale ->
                Result.success(stale.take(limit))
            } ?: Result.failure(IllegalStateException("Public chart feeds are temporarily unreachable."))
        }
    }

    /**
     * Resolves a public chart entry directly inside Music Gallery's open streaming platform.
     *
     * Priority:
     * 1. Best verified full-length open stream from [FreeMusicMegaAggregator].
     * 2. Public audio preview fallback (if provided by the chart feed and valid HTTPS).
     * 3. Clean search query fallback so the user immediately sees related open versions.
     */
    suspend fun resolveToOpenPlatform(entry: PublicChartEntry): ChartResolutionOutcome =
        withContext(Dispatchers.IO) {
            val cleanQuery = "${cleanForSearch(entry.title)} ${cleanForSearch(entry.artist)}".trim()
            val candidates = runCatching {
                FreeMusicMegaAggregator.fetchUnifiedPage(
                    query = cleanQuery,
                    pageIndex = 1,
                    limitPerSource = 8
                ).getOrNull().orEmpty()
            }.getOrDefault(emptyList())

            val bestCandidate = candidates
                .filter { it.streamUrl.isNotBlank() }
                .map { it to scoreChartMatch(entry, it.title, it.artist) }
                .filter { (_, score) -> score >= 0.45 }
                .maxByOrNull { (_, score) -> score }
                ?.first

            if (bestCandidate != null) {
                val mergedArt = bestCandidate.artworkUrl.ifBlank { entry.artworkUrl }
                val playable = bestCandidate.copy(artworkUrl = mergedArt).toTrack()
                return@withContext ChartResolutionOutcome.ResolvedOpenTrack(
                    track = playable,
                    isPreviewFallback = false
                )
            }

            val preview = entry.previewUrl?.takeIf { InputSanitizer.isSafePublicHttpsUrl(it) }
            if (preview != null) {
                val idHash = -abs("chart_preview_${entry.title}_${entry.artist}".hashCode().toLong())
                    .coerceAtLeast(1L)
                val previewTrack = Track(
                    id = idHash,
                    title = entry.title,
                    artist = entry.artist,
                    album = entry.album.ifBlank { "Top Charts" },
                    albumId = -abs("top_charts_preview".hashCode().toLong()),
                    durationMs = 30_000L,
                    filePath = preview,
                    folderName = "Top Charts",
                    year = 0,
                    artworkUri = entry.artworkUrl.takeIf { it.isNotBlank() },
                    contentUri = preview
                )
                return@withContext ChartResolutionOutcome.ResolvedOpenTrack(
                    track = previewTrack,
                    isPreviewFallback = true
                )
            }

            ChartResolutionOutcome.FallbackSearchQuery(cleanQuery.ifBlank { entry.title })
        }

    private fun fetchItunesCountryChart(countryCode: String, limit: Int): Result<List<PublicChartEntry>> =
        runCatching {
            val clamped = limit.coerceIn(5, 50)
            val safeCountry = countryCode.lowercase(Locale.US).filter { it in 'a'..'z' }.ifBlank { "in" }
            val url = "https://itunes.apple.com/$safeCountry/rss/topsongs/limit=$clamped/json"
            val raw = httpGet(url)
            parseItunesRssJson(raw, clamped)
        }

    private fun fetchDeezerGlobalChart(limit: Int): Result<List<PublicChartEntry>> =
        runCatching {
            val clamped = limit.coerceIn(5, 50)
            val url = "https://api.deezer.com/chart/0/tracks?limit=$clamped"
            val raw = httpGet(url)
            parseDeezerChartJson(raw, clamped)
        }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", AppVersion.USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseItunesRssJson(rawJson: String, limit: Int = DEFAULT_LIMIT): List<PublicChartEntry> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val feed = root.optJSONObject("feed") ?: return emptyList()
        val entriesAny = feed.opt("entry") ?: return emptyList()
        val entries = when (entriesAny) {
            is JSONArray -> entriesAny
            is JSONObject -> JSONArray().put(entriesAny)
            else -> return emptyList()
        }

        val out = ArrayList<PublicChartEntry>(minOf(entries.length(), limit))
        for (i in 0 until entries.length()) {
            if (out.size >= limit) break
            val item = entries.optJSONObject(i) ?: continue
            val title = item.optJSONObject("im:name")?.optString("label").orEmpty().trim()
            val artist = item.optJSONObject("im:artist")?.optString("label").orEmpty().trim()
            if (title.isBlank() || artist.isBlank()) continue

            val album = item.optJSONObject("im:collection")
                ?.optJSONObject("im:name")
                ?.optString("label")
                .orEmpty()
                .trim()

            val genre = item.optJSONObject("category")
                ?.optJSONObject("attributes")
                ?.optString("label")
                .orEmpty()
                .trim()

            var bestArt = ""
            val images = item.optJSONArray("im:image")
            if (images != null && images.length() > 0) {
                bestArt = images.optJSONObject(images.length() - 1)
                    ?.optString("label")
                    .orEmpty()
                    .trim()
                    .replace("170x170bb", "600x600bb")
                    .replace("100x100bb", "600x600bb")
                    .replace("60x60bb", "600x600bb")
            }

            var previewUrl: String? = null
            val links = item.optJSONArray("link")
            if (links != null) {
                for (j in 0 until links.length()) {
                    val attrs = links.optJSONObject(j)?.optJSONObject("attributes") ?: continue
                    val type = attrs.optString("type")
                    val rel = attrs.optString("rel")
                    val href = attrs.optString("href").trim()
                    if ((rel.equals("enclosure", ignoreCase = true) || type.startsWith("audio/")) &&
                        href.startsWith("https://")
                    ) {
                        previewUrl = href
                        break
                    }
                }
            }

            out += PublicChartEntry(
                rank = out.size + 1,
                title = title,
                artist = artist,
                album = album,
                artworkUrl = bestArt,
                genre = genre,
                previewUrl = previewUrl
            )
        }
        return out
    }

    internal fun parseDeezerChartJson(rawJson: String, limit: Int = DEFAULT_LIMIT): List<PublicChartEntry> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val data = root.optJSONArray("data") ?: return emptyList()
        val out = ArrayList<PublicChartEntry>(minOf(data.length(), limit))
        for (i in 0 until data.length()) {
            if (out.size >= limit) break
            val item = data.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val artist = item.optJSONObject("artist")?.optString("name").orEmpty().trim()
            if (title.isBlank() || artist.isBlank()) continue

            val albumObj = item.optJSONObject("album")
            val album = albumObj?.optString("title").orEmpty().trim()
            val art = albumObj?.optString("cover_xl").orEmpty().ifBlank {
                albumObj?.optString("cover_big").orEmpty().ifBlank {
                    albumObj?.optString("cover_medium").orEmpty()
                }
            }.trim()
            val preview = item.optString("preview").trim().takeIf { it.startsWith("https://") }

            out += PublicChartEntry(
                rank = out.size + 1,
                title = title,
                artist = artist,
                album = album,
                artworkUrl = art,
                genre = "",
                previewUrl = preview
            )
        }
        return out
    }

    internal fun scoreChartMatch(
        entry: PublicChartEntry,
        candidateTitle: String,
        candidateArtist: String
    ): Double {
        val targetTitleTokens = tokenize(entry.title)
        val candTitleTokens = tokenize(candidateTitle)
        if (targetTitleTokens.isEmpty() || candTitleTokens.isEmpty()) return 0.0

        val titleOverlap = targetTitleTokens.intersect(candTitleTokens).size.toDouble() /
            targetTitleTokens.size.toDouble()

        val targetArtistTokens = tokenize(entry.artist)
        val candArtistTokens = tokenize("$candidateArtist $candidateTitle")
        val artistOverlap = if (targetArtistTokens.isEmpty()) {
            0.0
        } else {
            targetArtistTokens.intersect(candArtistTokens).size.toDouble() /
                targetArtistTokens.size.toDouble()
        }

        // Title match carries 70% weight, artist match 30% weight
        return (titleOverlap * 0.70) + (artistOverlap * 0.30)
    }

    internal fun cleanForSearch(raw: String): String {
        return raw
            .replace(Regex("\\s*[\\(\\[]\\s*(feat\\.?|ft\\.?|from\\s+[^\\)\\]]+|official[^\\)\\]]*)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun tokenize(text: String): Set<String> {
        return cleanForSearch(text)
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
    }

    private val STOP_WORDS = setOf("the", "and", "feat", "ft", "from", "with", "official", "audio", "video", "song")
}
