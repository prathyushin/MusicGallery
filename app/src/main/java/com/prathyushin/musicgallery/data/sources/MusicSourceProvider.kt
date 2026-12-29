package com.prathyushin.musicgallery.data.sources

import android.content.Context
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.CcMixterCatalogClient
import com.prathyushin.musicgallery.data.FunkwhaleCatalogClient
import com.prathyushin.musicgallery.data.JamendoCatalogClient
import com.prathyushin.musicgallery.data.LibriVoxCatalogClient
import com.prathyushin.musicgallery.data.MusopenCommonsClient
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.SomaFmCatalogClient
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.LegalCatalogCredStore
import com.prathyushin.musicgallery.data.NetworkAudioStore
import com.prathyushin.musicgallery.data.NetworkRateLimiter
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.data.OpenverseAudioClient
import com.prathyushin.musicgallery.data.SelfHostedMusicClient
import com.prathyushin.musicgallery.data.ServerProtocol
import com.prathyushin.musicgallery.model.SourceCapability
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.radio.CanonicalTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Resolved playback stream descriptor returned by [MusicSourceProvider.resolveStream].
 * Carries per-request HTTP headers, cache key, HLS flag, TTL expiry, and optional server loudness.
 */
data class ResolvedStream(
    val uri: String,
    val headers: Map<String, String> = emptyMap(),
    val expiresAtEpochMs: Long = System.currentTimeMillis() + DEFAULT_TTL_MS,
    val customCacheKey: String? = null,
    val isHls: Boolean = false,
    val loudnessDb: Float? = null,
    val license: String? = null,
    val isDash: Boolean = false
) {
    val url: String get() = uri
    val expiresAt: Long get() = expiresAtEpochMs
    fun isExpired(nowMs: Long = System.currentTimeMillis(), safetyBufferMs: Long = 60_000L): Boolean {
        return nowMs + safetyBufferMs >= expiresAtEpochMs
    }

    companion object {
        const val DEFAULT_TTL_MS = 6L * 3600L * 1000L // 6 hours
        const val OPENSUBSONIC_TRANSCODE_TTL_MS = 48L * 3600L * 1000L // 48 hours per OpenSubsonic spec
    }
}

/**
 * Unified abstraction over all compliant music sources (Local, OpenSubsonic/Navidrome,
 * Jellyfin, Audius, Jamendo, Internet Archive, SoundCloud HLS, and Sandboxed JS Plugins).
 */
interface MusicSourceProvider {
    val sourceId: String
    val displayName: String
    val capabilities: Set<SourceCapability>

    suspend fun search(context: Context, query: String, limit: Int = 25): Result<List<Track>>

    suspend fun browse(context: Context, category: String = "trending", limit: Int = 25): Result<List<Track>>

    suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String = "high"
    ): Result<ResolvedStream>

    /** Whether this source permits legal offline downloading. */
    fun supportsDownload(): Boolean = SourceCapability.DOWNLOAD in capabilities

    /** Resolves a direct downloadable HTTPS audio URL when [supportsDownload] is true. */
    suspend fun resolveDownloadUrl(context: Context, remoteItemId: String): Result<String> {
        if (!supportsDownload()) {
            return Result.failure(UnsupportedOperationException("$displayName does not support offline downloads"))
        }
        return resolveStream(context, remoteItemId, qualityTier = "high").map { it.uri }
    }

    /** Optional source-native lyrics lookup invoked prior to LRCLIB fallback. */
    suspend fun fetchLyrics(context: Context, track: Track): String? = null
}

/**
 * Aggregated result from [MusicSourceRegistry.unifiedSearch] across multiple open/self-hosted sources.
 */
data class UnifiedSourceSearchResult(
    val tracks: List<Track>,
    val countsBySource: Map<String, Int>
)

/**
 * Official SoundCloud REST API v2/OpenAPI HLS client (BYOK OAuth token — zero scraping).
 * Resolves SoundCloud's modern AAC HLS `.m3u8` transcodings directly into `media3-exoplayer-hls`.
 */
object SoundCloudHlsClient {
    private const val API_BASE = "https://api.soundcloud.com"
    private const val TIMEOUT_MS = 9_000

    suspend fun searchTracks(
        oauthToken: String,
        query: String,
        limit: Int = 20
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = oauthToken.trim()
            require(token.isNotBlank()) { "Add your SoundCloud OAuth token in Pods & Keys first" }
            val clean = InputSanitizer.sanitizeSearchQuery(query)
            require(clean.isNotBlank()) { "Enter a search query" }
            if (!NetworkRateLimiter.allowRequest("soundcloud_search", 450L)) {
                error("Rate limit active, retry shortly")
            }
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "$API_BASE/tracks?q=$encoded&access=playable&limit=${limit.coerceIn(5, 30)}"
            val body = httpGet(url, token)
            parseTracksJson(body)
        }
    }

    suspend fun resolveHlsStream(oauthToken: String, trackId: String): Result<ResolvedStream> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = oauthToken.trim()
                require(token.isNotBlank()) { "SoundCloud OAuth token missing" }
                val cleanId = trackId.trim()
                require(cleanId.isNotBlank()) { "Missing SoundCloud track ID" }
                val streamsBody = httpGet("$API_BASE/tracks/${URLEncoder.encode(cleanId, "UTF-8")}/streams", token)
                val obj = JSONObject(streamsBody)
                val hlsUrl = obj.optString("hls_aac_160_url")
                    .ifBlank { obj.optString("hls_aac_96_url") }
                    .ifBlank { obj.optString("hls_mp3_128_url") }
                    .ifBlank { obj.optString("http_mp3_128_url") }
                    .trim()
                require(hlsUrl.isNotBlank() && InputSanitizer.isSafePublicHttpsUrl(hlsUrl)) {
                    "No playable SoundCloud HLS stream available for this track"
                }
                ResolvedStream(
                    uri = hlsUrl,
                    headers = mapOf("Authorization" to "OAuth $token"),
                    expiresAtEpochMs = System.currentTimeMillis() + 30L * 60L * 1000L,
                    customCacheKey = "soundcloud:$cleanId:hls",
                    isHls = hlsUrl.contains(".m3u8", ignoreCase = true) || hlsUrl.contains("hls", ignoreCase = true)
                )
            }
        }

    internal fun parseTracksJson(json: String): List<Track> {
        val arr = JSONArray(json)
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val title = o.optString("title").trim()
                if (id.isEmpty() || title.isEmpty()) continue
                val artist = o.optJSONObject("user")?.optString("username")?.trim().orEmpty()
                    .ifBlank { "SoundCloud Artist" }
                val durationMs = o.optLong("duration", 0L).coerceAtLeast(0L)
                val art = o.optString("artwork_url").trim()
                    .replace("-large.", "-t500x500.")
                    .takeIf { it.startsWith("https://") }
                val mgUri = "mg-stream://soundcloud/${URLEncoder.encode(id, "UTF-8")}?q=hls"
                add(
                    Track(
                        id = -6_000_000_000L - (abs(id.hashCode().toLong()) % 900_000_000L),
                        title = title,
                        artist = artist,
                        album = o.optString("genre", "SoundCloud").ifBlank { "SoundCloud" },
                        durationMs = durationMs,
                        artworkUri = art,
                        contentUri = mgUri,
                        folderPath = "Open Catalog · SoundCloud",
                        folderName = "SoundCloud",
                        filePath = mgUri,
                        source = TrackSource.OpenCatalog("SOUNDCLOUD", id),
                        stableTrackKey = "open:soundcloud:$id"
                    )
                )
            }
        }
    }

    private fun httpGet(url: String, oauthToken: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("Authorization", "OAuth $oauthToken")
            setRequestProperty("Accept", "application/json; charset=utf-8")
            setRequestProperty("User-Agent", AppVersion.USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { InputSanitizer.readBoundedUtf8(it, 2 * 1024 * 1024) }.orEmpty()
            if (code !in 200..299) error("SoundCloud HTTP $code")
            body
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Central registry uniting native open/self-hosted [MusicSourceProvider] implementations
 * and dynamically loaded sandboxed JavaScript plugins.
 */
object MusicSourceRegistry {
    private val providers = ConcurrentHashMap<String, MusicSourceProvider>()

    init {
        register(OpenSubsonicSourceProvider)
        register(JellyfinSourceProvider)
        register(AudiusSourceProvider)
        register(InternetArchiveSourceProvider)
        register(FreeMusicArchiveSourceProvider)
        register(OpenverseSourceProvider)
        register(SoundCloudSourceProvider)
        register(SomaFmSourceProvider)
        register(FunkwhaleSourceProvider)
        register(JamendoSourceProvider)
        register(CcMixterSourceProvider)
        register(MusopenSourceProvider)
        register(LibriVoxSourceProvider)
        register(RadioBrowserSourceProvider)
        register(JioSaavnSourceAdapter)
    }

    fun register(provider: MusicSourceProvider) {
        providers[provider.sourceId.lowercase()] = provider
    }

    fun unregister(sourceId: String) {
        providers.remove(sourceId.lowercase())
    }

    fun get(sourceId: String): MusicSourceProvider? = providers[sourceId.lowercase()]

    fun allProviders(): List<MusicSourceProvider> = providers.values.sortedBy { it.displayName }

    /**
     * Queries the track's originating [MusicSourceProvider] for source-native lyrics
     * before [com.prathyushin.musicgallery.data.LyricsRepository] falls back to LRCLIB.
     */
    suspend fun fetchProviderLyrics(context: Context, track: Track): String? {
        val providerId = when (val src = track.resolvedSource()) {
            is TrackSource.SelfHosted -> src.protocol.lowercase()
            is TrackSource.OpenCatalog -> src.providerId.lowercase()
            is TrackSource.PluginStream -> "plugin:${src.pluginId}"
            else -> return null
        }
        val provider = get(providerId) ?: return null
        if (SourceCapability.LYRICS !in provider.capabilities) return null
        return runCatching { provider.fetchLyrics(context, track) }.getOrNull()
    }

    /**
     * Searches multiple registered [MusicSourceProvider] implementations in parallel,
     * deduplicating overlapping releases via [CanonicalTrackMatcher] while preserving
     * per-source counts and clear source attribution.
     */
    suspend fun unifiedSearch(
        context: Context,
        query: String,
        sourceFilterIds: Set<String> = emptySet(),
        limitPerSource: Int = 10,
        perSourceTimeoutMs: Long = 3_500L
    ): UnifiedSourceSearchResult = withContext(Dispatchers.IO) {
        val cleanQuery = InputSanitizer.sanitizeSearchQuery(query)
        val targets = allProviders().filter { provider ->
            SourceCapability.SEARCH in provider.capabilities &&
                (sourceFilterIds.isEmpty() || provider.sourceId.lowercase() in sourceFilterIds)
        }
        if (targets.isEmpty()) {
            return@withContext UnifiedSourceSearchResult(emptyList(), emptyMap())
        }

        val perSourceResults = coroutineScope {
            targets.map { provider ->
                async {
                    val tracks = withTimeoutOrNull(perSourceTimeoutMs) {
                        val res = if (cleanQuery.isBlank()) {
                            provider.browse(context, "trending", limitPerSource)
                        } else {
                            provider.search(context, cleanQuery, limitPerSource)
                        }
                        res.getOrNull().orEmpty()
                    }.orEmpty()
                    provider to tracks
                }
            }.awaitAll()
        }

        val counts = LinkedHashMap<String, Int>()
        val seenKeys = HashSet<String>()
        val interleaved = ArrayList<Track>()
        val nonEmpty = perSourceResults.filter { it.second.isNotEmpty() }
        val maxLen = nonEmpty.maxOfOrNull { it.second.size } ?: 0

        for (i in 0 until maxLen) {
            for ((provider, list) in nonEmpty) {
                if (i >= list.size) continue
                val track = list[i]
                val canonical = CanonicalTrackMatcher.canonicalKey(track.title, track.artist)
                    .ifBlank { "${track.title.lowercase()}|${track.artist.lowercase()}" }
                if (seenKeys.add(canonical)) {
                    val badged = if (track.folderName.isBlank()) {
                        track.copy(folderName = provider.displayName)
                    } else {
                        track
                    }
                    interleaved += badged
                    counts[provider.displayName] = (counts[provider.displayName] ?: 0) + 1
                }
            }
        }

        UnifiedSourceSearchResult(tracks = interleaved, countsBySource = counts)
    }
}

private object OpenSubsonicSourceProvider : MusicSourceProvider {
    override val sourceId = "opensubsonic"
    override val displayName = "OpenSubsonic / Navidrome"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD,
        SourceCapability.LOSSLESS_FLAC,
        SourceCapability.SCROBBLE,
        SourceCapability.TRANSCODE_NEGOTIATION
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> {
        val cfg = NetworkAudioStore(context).loadServerConfig()
        if (!cfg.isConfigured || cfg.protocol != ServerProtocol.SUBSONIC) {
            return Result.failure(IllegalStateException("OpenSubsonic server not configured"))
        }
        return SelfHostedMusicClient.fetchTracks(cfg, query = query, limit = limit)
    }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = "", limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val cfg = NetworkAudioStore(context).loadServerConfig()
        if (!cfg.isConfigured || cfg.protocol != ServerProtocol.SUBSONIC) {
            return Result.failure(IllegalStateException("OpenSubsonic server not configured"))
        }
        val negotiated = SelfHostedMusicClient.negotiateTranscodeStream(cfg, remoteItemId)
        if (negotiated != null) return Result.success(negotiated)
        val direct = SelfHostedMusicClient.buildSubsonicStreamUrl(cfg, remoteItemId)
            ?: return Result.failure(IllegalStateException("Unable to build Subsonic stream URL"))
        return Result.success(
            ResolvedStream(
                uri = direct,
                expiresAtEpochMs = System.currentTimeMillis() + ResolvedStream.OPENSUBSONIC_TRANSCODE_TTL_MS,
                customCacheKey = "opensubsonic:$remoteItemId:$qualityTier"
            )
        )
    }
}

private object JellyfinSourceProvider : MusicSourceProvider {
    override val sourceId = "jellyfin"
    override val displayName = "Jellyfin"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD,
        SourceCapability.LOSSLESS_FLAC
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> {
        val cfg = NetworkAudioStore(context).loadServerConfig()
        if (!cfg.isConfigured || cfg.protocol != ServerProtocol.JELLYFIN) {
            return Result.failure(IllegalStateException("Jellyfin server not configured"))
        }
        return SelfHostedMusicClient.fetchTracks(cfg, query = query, limit = limit)
    }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = "", limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val cfg = NetworkAudioStore(context).loadServerConfig()
        if (!cfg.isConfigured || cfg.protocol != ServerProtocol.JELLYFIN) {
            return Result.failure(IllegalStateException("Jellyfin server not configured"))
        }
        val url = SelfHostedMusicClient.buildJellyfinStreamUrl(cfg, remoteItemId)
            ?: return Result.failure(IllegalStateException("Unable to build Jellyfin stream URL"))
        val headers = if (cfg.jellyfinAccessToken.isNotBlank()) {
            mapOf("X-Emby-Token" to cfg.jellyfinAccessToken)
        } else emptyMap()
        return Result.success(
            ResolvedStream(
                uri = url,
                headers = headers,
                customCacheKey = "jellyfin:$remoteItemId:$qualityTier"
            )
        )
    }
}

private object AudiusSourceProvider : MusicSourceProvider {
    override val sourceId = "audius"
    override val displayName = "Audius Open Audio"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        AudiusCatalogClient.searchTracks(query, limit = limit).map { list -> list.map { it.toTrack() } }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        AudiusCatalogClient.searchTracks("", limit = limit).map { list -> list.map { it.toTrack() } }

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val url = AudiusCatalogClient.resolveStreamUrl(remoteItemId)
            ?: return Result.failure(IllegalStateException("Audius stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = url,
                customCacheKey = "audius:$remoteItemId:$qualityTier"
            )
        )
    }
}

private object InternetArchiveSourceProvider : MusicSourceProvider {
    override val sourceId = "archive"
    override val displayName = "Internet Archive"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD,
        SourceCapability.LOSSLESS_FLAC
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        OpenMusicCatalog.fetchCatalog(userQuery = query, limit = limit).map { items ->
            items.mapNotNull { item ->
                OpenMusicCatalog.resolvePlayableTrack(item).getOrNull()
            }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = category.ifBlank { "flac" }, limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val url = OpenMusicCatalog.resolveFirstPlayableUrl(remoteItemId)
            ?: return Result.failure(IllegalStateException("Internet Archive stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = url,
                customCacheKey = "archive:$remoteItemId:$qualityTier"
            )
        )
    }
}

private object SoundCloudSourceProvider : MusicSourceProvider {
    override val sourceId = "soundcloud"
    override val displayName = "SoundCloud HLS"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.STREAM_HLS
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> {
        val token = LegalCatalogCredStore(context).getSoundCloudToken()
        return SoundCloudHlsClient.searchTracks(token, query, limit)
    }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, category.ifBlank { "ambient" }, limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val token = LegalCatalogCredStore(context).getSoundCloudToken()
        return SoundCloudHlsClient.resolveHlsStream(token, remoteItemId)
    }
}

private object SomaFmSourceProvider : MusicSourceProvider {
    override val sourceId = "somafm"
    override val displayName = "SomaFM"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        SomaFmCatalogClient.fetchChannels(query, limit).map { list -> list.map { it.toTrack() } }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        SomaFmCatalogClient.fetchChannels("", limit).map { list -> list.map { it.toTrack() } }

    override suspend fun resolveStream(context: Context, remoteItemId: String, qualityTier: String): Result<ResolvedStream> {
        val cleanId = remoteItemId.removePrefix("somafm_").trim()
        val url = "https://ice2.somafm.com/${cleanId}-128-mp3"
        return Result.success(ResolvedStream(uri = url, customCacheKey = "somafm:$cleanId"))
    }
}

private object FunkwhaleSourceProvider : MusicSourceProvider {
    override val sourceId = "funkwhale"
    override val displayName = "Funkwhale Open.Audio"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        FunkwhaleCatalogClient.searchTracks(query, limit).map { list -> list.map { it.toTrack() } }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        FunkwhaleCatalogClient.searchTracks("", limit).map { list -> list.map { it.toTrack() } }

    override suspend fun resolveStream(context: Context, remoteItemId: String, qualityTier: String): Result<ResolvedStream> {
        return Result.failure(IllegalStateException("Funkwhale tracks stream via direct listen_url"))
    }
}

private object FreeMusicArchiveSourceProvider : MusicSourceProvider {
    override val sourceId = "fma"
    override val displayName = "Free Music Archive"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        OpenMusicCatalog.fetchCatalog(
            category = OpenMusicCategory.FREE_MUSIC_ARCHIVE,
            userQuery = query,
            limit = limit
        ).map { items ->
            items.take(limit).mapNotNull { item ->
                OpenMusicCatalog.resolvePlayableTrack(item).getOrNull()?.copy(
                    folderName = "Free Music Archive",
                    source = TrackSource.OpenCatalog("FMA", item.identifier)
                )
            }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = "", limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val url = OpenMusicCatalog.resolveFirstPlayableUrl(remoteItemId)
            ?: return Result.failure(IllegalStateException("Free Music Archive stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = url,
                customCacheKey = "fma:$remoteItemId:$qualityTier"
            )
        )
    }
}

private object OpenverseSourceProvider : MusicSourceProvider {
    override val sourceId = "openverse"
    override val displayName = "Openverse"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        OpenverseAudioClient.searchAudio(query.ifBlank { "music" }, pageSize = limit).map { items ->
            items.map { item ->
                val cat = item.toLegalCatalogTrack()
                cat.toTrack().copy(
                    folderName = "Openverse",
                    source = TrackSource.OpenCatalog("OPENVERSE", item.id),
                    stableTrackKey = "open:openverse:${item.id}"
                )
            }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = category.ifBlank { "ambient music" }, limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        return Result.failure(IllegalStateException("Openverse tracks stream directly via verified Creative Commons URL"))
    }
}

private object JamendoSourceProvider : MusicSourceProvider {
    override val sourceId = "jamendo"
    override val displayName = "Jamendo"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        JamendoCatalogClient.searchTracks(context, query = query, limit = limit).map { items ->
            items.map { item ->
                item.toTrack().copy(
                    folderName = "Jamendo",
                    source = TrackSource.OpenCatalog("JAMENDO", item.id),
                    stableTrackKey = "open:jamendo:${item.id}"
                )
            }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = category.takeIf { it.isNotBlank() && !it.equals("trending", true) }.orEmpty(), limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val list = JamendoCatalogClient.searchTracks(context, query = remoteItemId, limit = 10).getOrNull()
        val hit = list?.firstOrNull { it.id == remoteItemId }
            ?: return Result.failure(IllegalStateException("Jamendo stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = hit.streamUrl,
                customCacheKey = "jamendo:$remoteItemId:$qualityTier",
                license = hit.licenseBadge
            )
        )
    }
}

private object CcMixterSourceProvider : MusicSourceProvider {
    override val sourceId = "ccmixter"
    override val displayName = "ccMixter"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        CcMixterCatalogClient.searchTracks(query = query, limit = limit).map { items ->
            items.map { item ->
                item.toTrack().copy(
                    folderName = "ccMixter",
                    source = TrackSource.OpenCatalog("CCMIXTER", item.id),
                    stableTrackKey = "open:ccmixter:${item.id}"
                )
            }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = category.takeIf { it.isNotBlank() && !it.equals("trending", true) }.orEmpty(), limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val list = CcMixterCatalogClient.searchTracks(query = remoteItemId, limit = 10).getOrNull()
        val hit = list?.firstOrNull { it.id == remoteItemId }
            ?: return Result.failure(IllegalStateException("ccMixter stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = hit.streamUrl,
                customCacheKey = "ccmixter:$remoteItemId:$qualityTier",
                license = hit.licenseBadge
            )
        )
    }
}

private object MusopenSourceProvider : MusicSourceProvider {
    override val sourceId = "musopen"
    override val displayName = "Musopen"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        MusopenCommonsClient.searchRecordings(query = query.ifBlank { "Musopen" }, limit = limit).map { items ->
            items.map { item ->
                item.toTrack().copy(
                    folderName = "Musopen",
                    source = TrackSource.OpenCatalog("MUSOPEN", item.id),
                    stableTrackKey = "open:musopen:${item.id}"
                )
            }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = category.ifBlank { "Musopen" }, limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val list = MusopenCommonsClient.searchRecordings(query = remoteItemId, limit = 10).getOrNull()
        val hit = list?.firstOrNull { it.id == remoteItemId }
            ?: return Result.failure(IllegalStateException("Musopen stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = hit.streamUrl,
                customCacheKey = "musopen:$remoteItemId:$qualityTier",
                license = hit.licenseBadge
            )
        )
    }
}

private object LibriVoxSourceProvider : MusicSourceProvider {
    override val sourceId = "librivox"
    override val displayName = "LibriVox"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE,
        SourceCapability.DOWNLOAD
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        LibriVoxCatalogClient.searchAudiobooks(query = query, limit = limit).map { items ->
            items.map { item ->
                item.toTrack().copy(
                    folderName = "LibriVox",
                    source = TrackSource.OpenCatalog("LIBRIVOX", item.id),
                    stableTrackKey = "open:librivox:${item.id}"
                )
            }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, query = category.takeIf { it.isNotBlank() && !it.equals("trending", true) }.orEmpty(), limit = limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val list = LibriVoxCatalogClient.searchAudiobooks(query = remoteItemId, limit = 10).getOrNull()
        val hit = list?.firstOrNull { it.id == remoteItemId }
            ?: return Result.failure(IllegalStateException("LibriVox stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = hit.streamUrl,
                customCacheKey = "librivox:$remoteItemId:$qualityTier",
                license = hit.licenseBadge
            )
        )
    }
}

private object RadioBrowserSourceProvider : MusicSourceProvider {
    override val sourceId = "radiobrowser"
    override val displayName = "Internet Radio"
    override val capabilities = setOf(
        SourceCapability.SEARCH,
        SourceCapability.BROWSE,
        SourceCapability.STREAM_PROGRESSIVE
    )

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> =
        RadioBrowserClient.searchStations(query = query, limit = limit).map { stations ->
            stations.map { RadioBrowserClient.toTrack(it) }
        }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> {
        val q = when (category.lowercase()) {
            "indic", "regional", "malayalam", "tamil", "hindi", "carnatic" -> category
            else -> ""
        }
        return RadioBrowserClient.searchStations(query = q, limit = limit).map { stations ->
            stations.map { RadioBrowserClient.toTrack(it) }
        }
    }

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val url = RadioBrowserClient.resolveStationClickUrl(remoteItemId)
            ?: RadioBrowserClient.peekCachedStreamUrl(remoteItemId)
            ?: return Result.failure(IllegalStateException("Radio station stream unavailable"))
        return Result.success(
            ResolvedStream(
                uri = url,
                expiresAtEpochMs = System.currentTimeMillis() + 30L * 60L * 1000L,
                customCacheKey = "radiobrowser:$remoteItemId:live",
                license = "Public Broadcast"
            )
        )
    }
}
