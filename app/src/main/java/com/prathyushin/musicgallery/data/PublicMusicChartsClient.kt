package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class PublicChartRegion(
    val label: String,
    val countryCode: String
) {
    FULL_SONGS("Full Songs", "open"),
    INDIA("India Today", "in"),
    GLOBAL("Global Vibe", "global"),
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
    val durationMs: Long = 0L,
    val previewUrl: String? = null,
    val fullTrack: Track? = null
)

sealed class ChartResolutionOutcome {
    data class ResolvedFullTrack(val track: Track) : ChartResolutionOutcome()
    data class ResolvedPreviewTrack(val track: Track) : ChartResolutionOutcome()
    data class FallbackSearchQuery(val query: String) : ChartResolutionOutcome()
}

/**
 * Layer 1 — Zero-tracking live public music charts with full-song resolution.
 *
 * - [PublicChartRegion.FULL_SONGS] fetches live trending full-length open-platform tracks
 *   that play from start to finish immediately (no 30-second previews).
 * - Regional charts ([PublicChartRegion.INDIA], [PublicChartRegion.GLOBAL], etc.) fetch free
 *   unauthenticated public chart feeds and resolve each song to a full-length track across the
 *   user's local library, connected servers/plugins ([MusicSourceRegistry]), and open catalogs.
 */
object PublicMusicChartsClient {
    private const val CONNECT_TIMEOUT_MS = 4_500
    private const val READ_TIMEOUT_MS = 6_000
    private const val CACHE_TTL_MS = 15L * 60L * 1000L
    private const val DEFAULT_LIMIT = 25
    private const val MIN_FULL_SONG_MS = 60_000L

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
            PublicChartRegion.FULL_SONGS -> fetchFullLengthOpenCharts(limit)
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
     * Fetches live trending full-length tracks directly from Music Gallery's open catalogs
     * so every ranked card plays the complete song with zero 30-second cutoffs.
     */
    private suspend fun fetchFullLengthOpenCharts(limit: Int): List<PublicChartEntry> {
        val primary = runCatching {
            AudiusCatalogClient.searchTracks(query = "", limit = limit.coerceAtLeast(25), offset = 0)
                .getOrNull()
                .orEmpty()
        }.getOrDefault(emptyList())

        val combined = if (primary.size >= limit) {
            primary
        } else {
            val extra = runCatching {
                FreeMusicMegaAggregator.fetchUnifiedPage(query = "", pageIndex = 1, limitPerSource = 12)
                    .getOrNull()
                    .orEmpty()
            }.getOrDefault(emptyList())
            (primary + extra)
        }

        val seen = HashSet<String>()
        val entries = ArrayList<PublicChartEntry>(limit)
        for (item in combined) {
            if (entries.size >= limit) break
            if (item.streamUrl.isBlank() || item.title.isBlank()) continue
            if (item.durationMs in 1L until MIN_FULL_SONG_MS) continue
            val key = "${cleanForSearch(item.title).lowercase(Locale.US)}|${cleanForSearch(item.artist).lowercase(Locale.US)}"
            if (!seen.add(key)) continue
            val playable = item.toTrack()
            entries += PublicChartEntry(
                rank = entries.size + 1,
                title = item.title,
                artist = item.artist,
                album = item.album,
                artworkUrl = item.artworkUrl,
                genre = item.provider,
                durationMs = item.durationMs,
                fullTrack = playable
            )
        }
        return entries
    }

    /**
     * Resolves a chart entry strictly to a **full-length** playable song across:
     * 1. Embedded verified full track (instant for [PublicChartRegion.FULL_SONGS]).
     * 2. User's local library on device ([localTracks]).
     * 3. All registered [MusicSourceRegistry] providers (self-hosted servers, plugins, Audius,
     *    Internet Archive, SoundCloud, Jamendo, Funkwhale, ccMixter).
     * 4. Direct open-catalog search ([FreeMusicMegaAggregator]) by title+artist, then title.
     *
     * Never silently substitutes a 30-second commercial preview clip.
     */
    suspend fun resolveToFullTrack(
        context: Context,
        entry: PublicChartEntry,
        localTracks: List<Track> = emptyList()
    ): ChartResolutionOutcome = withContext(Dispatchers.IO) {
        entry.fullTrack?.let { ready ->
            return@withContext ChartResolutionOutcome.ResolvedFullTrack(ready)
        }

        // 1. Check user's local device library for an exact full-length match first
        findBestLocalMatch(entry, localTracks)?.let { localMatch ->
            return@withContext ChartResolutionOutcome.ResolvedFullTrack(localMatch)
        }

        val cleanTitle = cleanForSearch(entry.title)
        val cleanArtist = cleanForSearch(entry.artist)
        val fullQuery = "$cleanTitle $cleanArtist".trim()

        // 2. Search ALL registered MusicSourceRegistry providers (servers, plugins, open catalogs)
        val registryCandidates = runCatching {
            MusicSourceRegistry.unifiedSearch(
                context = context,
                query = fullQuery,
                limitPerSource = 8,
                perSourceTimeoutMs = 4_000L
            ).tracks
        }.getOrDefault(emptyList())

        pickBestFullTrack(entry, registryCandidates)?.let { matched ->
            val withArt = if (matched.artworkUri.isNullOrBlank() && entry.artworkUrl.isNotBlank()) {
                matched.copy(artworkUri = entry.artworkUrl)
            } else {
                matched
            }
            return@withContext ChartResolutionOutcome.ResolvedFullTrack(withArt)
        }

        // 3. Fallback search across FreeMusicMegaAggregator (title+artist, then title alone)
        val openCandidates = runCatching {
            val firstPass = FreeMusicMegaAggregator.fetchUnifiedPage(
                query = fullQuery,
                pageIndex = 1,
                limitPerSource = 10
            ).getOrNull().orEmpty()
            if (firstPass.isNotEmpty() || cleanTitle.isBlank()) {
                firstPass
            } else {
                FreeMusicMegaAggregator.fetchUnifiedPage(
                    query = cleanTitle,
                    pageIndex = 1,
                    limitPerSource = 10
                ).getOrNull().orEmpty()
            }
        }.getOrDefault(emptyList())

        val bestOpen = openCandidates
            .filter { it.streamUrl.isNotBlank() && isFullLengthDuration(it.durationMs) }
            .map { it to scoreChartMatch(entry, it.title, it.artist) }
            .filter { (_, score) -> score >= 0.45 }
            .maxByOrNull { (_, score) -> score }
            ?.first

        if (bestOpen != null) {
            val mergedArt = bestOpen.artworkUrl.ifBlank { entry.artworkUrl }
            return@withContext ChartResolutionOutcome.ResolvedFullTrack(
                bestOpen.copy(artworkUrl = mergedArt).toTrack()
            )
        }

        val rawPreview = entry.previewUrl?.trim()
        val upgradedPreview = when {
            rawPreview.isNullOrBlank() -> null
            rawPreview.startsWith("http://", ignoreCase = true) -> "https://" + rawPreview.substring(7)
            else -> rawPreview
        }
        val preview = upgradedPreview?.takeIf { InputSanitizer.isSafePublicHttpsUrl(it) }
        if (preview != null) {
            val stableId = -((preview.hashCode().toLong() and 0x7FFFFFFFL) + 800_000_000L)
            val previewTrack = Track(
                id = stableId,
                title = entry.title,
                artist = entry.artist,
                album = entry.album.ifBlank { "Top Charts Preview" },
                albumId = 0L,
                durationMs = if (entry.durationMs > 0L) entry.durationMs else 30_000L,
                filePath = preview,
                folderName = "Top Charts",
                year = 2026,
                artworkUri = entry.artworkUrl.ifBlank { null },
                contentUri = preview
            )
            return@withContext ChartResolutionOutcome.ResolvedPreviewTrack(previewTrack)
        }

        ChartResolutionOutcome.FallbackSearchQuery(fullQuery.ifBlank { entry.title })
    }

    internal fun findBestLocalMatch(entry: PublicChartEntry, localTracks: List<Track>): Track? {
        if (localTracks.isEmpty()) return null
        return localTracks
            .filter { isFullLengthDuration(it.durationMs) }
            .map { it to scoreChartMatch(entry, it.title, it.artist) }
            .filter { (_, score) -> score >= 0.70 }
            .maxByOrNull { (_, score) -> score }
            ?.first
    }

    private fun pickBestFullTrack(entry: PublicChartEntry, candidates: List<Track>): Track? {
        if (candidates.isEmpty()) return null
        return candidates
            .filter { !it.contentUri.isNullOrBlank() && isFullLengthDuration(it.durationMs) }
            .map { it to scoreChartMatch(entry, it.title, it.artist) }
            .filter { (_, score) -> score >= 0.45 }
            .maxByOrNull { (_, score) -> score }
            ?.first
    }

    internal fun isFullLengthDuration(durationMs: Long): Boolean =
        durationMs == 0L || durationMs >= MIN_FULL_SONG_MS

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
            val linksAny = item.opt("link")
            val linkList = when (linksAny) {
                is JSONArray -> (0 until linksAny.length()).mapNotNull { linksAny.optJSONObject(it) }
                is JSONObject -> listOf(linksAny)
                else -> emptyList()
            }
            for (lk in linkList) {
                val attrs = lk.optJSONObject("attributes") ?: continue
                val rel = attrs.optString("rel")
                val type = attrs.optString("type")
                val href = attrs.optString("href").trim()
                if (rel.equals("enclosure", ignoreCase = true) && type.startsWith("audio/", ignoreCase = true) && href.startsWith("http", ignoreCase = true)) {
                    previewUrl = href
                    break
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

            val previewUrl = item.optString("preview").trim().takeIf { it.startsWith("http", ignoreCase = true) }
            out += PublicChartEntry(
                rank = out.size + 1,
                title = title,
                artist = artist,
                album = album,
                artworkUrl = art,
                genre = "",
                previewUrl = previewUrl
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
