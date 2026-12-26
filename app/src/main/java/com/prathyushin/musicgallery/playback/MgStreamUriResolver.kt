package com.prathyushin.musicgallery.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.NetworkAudioStore
import com.prathyushin.musicgallery.data.NetworkRateLimiter
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.SelfHostedMusicClient
import com.prathyushin.musicgallery.data.ServerProtocol
import com.prathyushin.musicgallery.data.StreamQualityAndPrefetchEngine
import com.prathyushin.musicgallery.data.StreamQualityPolicyStore
import com.prathyushin.musicgallery.data.plugins.PluginStore
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.data.sources.ResolvedStream
import com.prathyushin.musicgallery.data.sources.SourceHealthRegistry
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual `mg-stream://<provider>/<id>?q=<tier>` (and legacy `mg://<provider>/<id>`) URI resolver
 * for Media3 `ResolvingDataSource`.
 *
 * Features:
 * - In-memory TTL cache honoring provider expiry (e.g., OpenSubsonic 48h transcode window,
 *   signed CDN TTLs) with a 60s pre-expiry safety buffer and explicit invalidation on HTTP 410.
 * - Per-request HTTP header injection (`Authorization`, `X-Emby-Token`, custom plugin headers).
 * - Stable `customCacheKey` preservation across rotating CDN URLs.
 * - Strict SSRF & public HTTPS validation via `InputSanitizer`.
 */
@OptIn(UnstableApi::class)
class MgStreamUriResolver(private val context: Context) : ResolvingDataSource.Resolver {

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        return try {
            resolveDataSpecInternal(dataSpec)
        } catch (io: IOException) {
            throw io
        } catch (t: Throwable) {
            throw IOException("Unexpected error resolving stream URI ${dataSpec.uri}: ${t.message}", t)
        }
    }

    private fun resolveDataSpecInternal(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        val qualitySettings = runCatching { StreamQualityPolicyStore(context).load() }
            .getOrElse { com.prathyushin.musicgallery.data.StreamQualitySettings() }
        val activeTier = StreamQualityAndPrefetchEngine.resolveActiveQualityTier(
            settings = qualitySettings,
            isUnmeteredWifi = StreamQualityAndPrefetchEngine.isOnUnmeteredWifi(context)
        )
        if (!isVirtualStreamScheme(uri.scheme)) {
            val rawUrl = uri.toString()
            val cappedUrl = StreamQualityAndPrefetchEngine.applyQualityCapToUrl(rawUrl, activeTier)
            return if (cappedUrl != rawUrl) {
                dataSpec.buildUpon().setUri(Uri.parse(cappedUrl)).build()
            } else {
                dataSpec
            }
        }

        val parsed = parseStreamUri(uri)
            ?: throw IOException("Malformed virtual stream URI: $uri")

        val resolved = resolveWithTtlCache(parsed.provider, parsed.itemId, parsed.qualityTier)
            ?: throw IOException("Unable to resolve stream for ${parsed.provider}/${parsed.itemId}")

        val allowHttp = parsed.provider in LOCAL_OR_RADIO_HTTP_PROVIDERS
        if (!allowHttp && !InputSanitizer.isSafePublicHttpsUrl(resolved.uri)) {
            throw IOException("Blocked unsafe resolved stream URL for provider ${parsed.provider}")
        }
        if (allowHttp) {
            val validated = InputSanitizer.validateServerUrl(resolved.uri)
            if (validated.isFailure) {
                throw IOException("Blocked invalid stream URL for provider ${parsed.provider}")
            }
        }

        val qualityAdjustedUri = StreamQualityAndPrefetchEngine.applyQualityCapToUrl(resolved.uri, activeTier)
        val builder = dataSpec.buildUpon()
            .setUri(Uri.parse(qualityAdjustedUri))

        if (resolved.headers.isNotEmpty()) {
            val merged = LinkedHashMap<String, String>(dataSpec.httpRequestHeaders)
            merged.putAll(resolved.headers)
            builder.setHttpRequestHeaders(merged)
        }
        if (dataSpec.key.isNullOrBlank()) {
            val cacheKey = resolved.customCacheKey
                ?: "${parsed.provider}:${parsed.itemId}:${parsed.qualityTier}"
            builder.setKey(cacheKey)
        }
        return builder.build()
    }

    /**
     * Prefetches a virtual `mg-stream://` or `mg://` URI into the TTL cache without blocking
     * playback, so the queue holds stable IDs while the next 2–3 tracks resolve ahead of time.
     */
    fun prefetchVirtualUri(uri: Uri): Boolean {
        val parsed = parseStreamUri(uri) ?: return false
        return resolveWithTtlCache(parsed.provider, parsed.itemId, parsed.qualityTier) != null
    }

    internal fun resolveWithTtlCache(
        provider: String,
        itemId: String,
        qualityTier: String = "high"
    ): ResolvedStream? {
        val cacheKey = "$provider:$itemId:$qualityTier"
        ttlCache[cacheKey]?.let { cached ->
            if (!cached.isExpired()) return cached
            ttlCache.remove(cacheKey)
        }
        val normProvider = provider.lowercase()
        val pipelineHealth = StreamingPipelineRuntime.engine.healthTracker
        if (SourceHealthRegistry.isHealthy(normProvider) &&
            pipelineHealth.isHealthy(normProvider) &&
            !pipelineHealth.isRateLimited(normProvider)
        ) {
            // Stage 4: resolve late with 1 retry (1s backoff) and rolling 20-attempt health tracking
            for (attempt in 0..1) {
                if (attempt == 1) {
                    runCatching { Thread.sleep(StreamingPipelineEngine.RETRY_BACKOFF_MS) }
                }
                val started = System.currentTimeMillis()
                val primary = runCatching { resolveProviderStream(normProvider, itemId, qualityTier) }.getOrNull()
                val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                if (primary != null) {
                    SourceHealthRegistry.markHealthy(normProvider)
                    pipelineHealth.recordSuccess(normProvider, bufferingTimeMs = elapsed)
                    ttlCache[cacheKey] = primary
                    return primary
                }
                pipelineHealth.recordFailure(normProvider, bufferingTimeMs = elapsed)
                if (!pipelineHealth.isHealthy(normProvider)) break
            }
        }
        // Mark primary unhealthy for cooldown window and fail over if autoCatalogFallback is enabled
        SourceHealthRegistry.markUnhealthy(normProvider)
        val allowFallback = runCatching { StreamQualityPolicyStore(context).load().autoCatalogFallback }.getOrDefault(true)
        if (!allowFallback || normProvider in LOCAL_OR_RADIO_HTTP_PROVIDERS) return null

        val fallbackProviders = MusicSourceRegistry.allProviders()
            .filter {
                !it.sourceId.equals(normProvider, ignoreCase = true) &&
                    SourceHealthRegistry.isHealthy(it.sourceId) &&
                    pipelineHealth.isHealthy(it.sourceId) &&
                    !pipelineHealth.isRateLimited(it.sourceId)
            }
        for (alt in fallbackProviders) {
            val started = System.currentTimeMillis()
            val altResolved = runCatching {
                runBlocking { alt.resolveStream(context, itemId, qualityTier).getOrNull() }
            }.getOrNull()
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
            if (altResolved != null) {
                SourceHealthRegistry.markHealthy(alt.sourceId)
                pipelineHealth.recordSuccess(alt.sourceId, bufferingTimeMs = elapsed)
                ttlCache[cacheKey] = altResolved
                return altResolved
            }
            pipelineHealth.recordFailure(alt.sourceId, bufferingTimeMs = elapsed)
        }
        return null
    }

    internal fun resolveProviderStream(
        provider: String,
        itemId: String,
        qualityTier: String = "high"
    ): ResolvedStream? {
        val normProvider = provider.lowercase()
        // Ensure installed JS plugins are registered if a plugin stream is requested
        if (normProvider.startsWith("plugin:") && MusicSourceRegistry.get(normProvider) == null) {
            runCatching { PluginStore(context).syncEnabledPluginsToRegistry() }
        }

        return when (normProvider) {
            "radiobrowser" -> {
                val url = if (!NetworkRateLimiter.allowRequest("mg_rb_$itemId", 1_000L)) {
                    RadioBrowserClient.peekCachedStreamUrl(itemId)
                } else {
                    runBlocking { RadioBrowserClient.resolveStationClickUrl(itemId) }
                } ?: return null
                ResolvedStream(
                    uri = url,
                    expiresAtEpochMs = System.currentTimeMillis() + 30L * 60L * 1000L,
                    customCacheKey = "radiobrowser:$itemId:live"
                )
            }
            "audius" -> {
                if (!NetworkRateLimiter.allowRequest("mg_audius_$itemId", 400L)) return null
                val url = runBlocking { AudiusCatalogClient.resolveStreamUrl(itemId) } ?: return null
                ResolvedStream(uri = url, customCacheKey = "audius:$itemId:$qualityTier")
            }
            "archive" -> {
                if (!NetworkRateLimiter.allowRequest("mg_archive_$itemId", 400L)) return null
                val url = runBlocking { OpenMusicCatalog.resolveFirstPlayableUrl(itemId) } ?: return null
                ResolvedStream(uri = url, customCacheKey = "archive:$itemId:$qualityTier")
            }
            "subsonic", "opensubsonic" -> {
                val cfg = NetworkAudioStore(context).loadServerConfig()
                if (!cfg.isConfigured || cfg.protocol != ServerProtocol.SUBSONIC) return null
                val negotiated = runBlocking { SelfHostedMusicClient.negotiateTranscodeStream(cfg, itemId) }
                if (negotiated != null) return negotiated
                val direct = SelfHostedMusicClient.buildSubsonicStreamUrl(cfg, itemId) ?: return null
                ResolvedStream(
                    uri = direct,
                    expiresAtEpochMs = System.currentTimeMillis() + ResolvedStream.OPENSUBSONIC_TRANSCODE_TTL_MS,
                    customCacheKey = "opensubsonic:$itemId:$qualityTier"
                )
            }
            "jellyfin" -> {
                val cfg = NetworkAudioStore(context).loadServerConfig()
                if (!cfg.isConfigured || cfg.protocol != ServerProtocol.JELLYFIN) return null
                val url = SelfHostedMusicClient.buildJellyfinStreamUrl(cfg, itemId) ?: return null
                val headers = if (cfg.jellyfinAccessToken.isNotBlank()) {
                    mapOf("X-Emby-Token" to cfg.jellyfinAccessToken)
                } else emptyMap()
                ResolvedStream(uri = url, headers = headers, customCacheKey = "jellyfin:$itemId:$qualityTier")
            }
            else -> {
                val registered = MusicSourceRegistry.get(normProvider) ?: return null
                runBlocking { registered.resolveStream(context, itemId, qualityTier).getOrNull() }
            }
        }
    }

    internal fun resolveProviderUrl(provider: String, itemId: String): String? =
        resolveProviderStream(provider, itemId)?.uri

    data class ParsedVirtualStream(
        val provider: String,
        val itemId: String,
        val qualityTier: String = "high"
    )

    companion object {
        const val MG_SCHEME = "mg"
        const val MG_STREAM_SCHEME = "mg-stream"

        private val LOCAL_OR_RADIO_HTTP_PROVIDERS = setOf(
            "radiobrowser", "subsonic", "opensubsonic", "jellyfin", "funkwhale"
        )

        private val ttlCache = ConcurrentHashMap<String, ResolvedStream>()

        fun isVirtualStreamScheme(scheme: String?): Boolean {
            return scheme.equals(MG_SCHEME, ignoreCase = true) ||
                scheme.equals(MG_STREAM_SCHEME, ignoreCase = true)
        }

        fun invalidate(provider: String, itemId: String, qualityTier: String = "high") {
            ttlCache.remove("${provider.lowercase()}:$itemId:$qualityTier")
        }

        fun clearTtlCache() {
            ttlCache.clear()
        }

        fun buildMgStreamUri(provider: String, id: String, qualityTier: String = "high"): String {
            val cleanProvider = provider.trim().lowercase().replace(Regex("[^a-z0-9_:-]"), "")
            val cleanId = Uri.encode(id.trim())
            val cleanQ = qualityTier.trim().lowercase().ifBlank { "high" }
            return "$MG_STREAM_SCHEME://$cleanProvider/$cleanId?q=$cleanQ"
        }

        fun buildMgUri(provider: String, id: String): String {
            val cleanProvider = provider.trim().lowercase().replace(Regex("[^a-z0-9_:-]"), "")
            val cleanId = Uri.encode(id.trim())
            return "$MG_SCHEME://$cleanProvider/$cleanId"
        }

        fun parseStreamUri(uri: Uri): ParsedVirtualStream? {
            if (!isVirtualStreamScheme(uri.scheme)) return null
            val provider = (uri.authority ?: uri.host)?.trim()?.lowercase().orEmpty()
            val id = uri.path?.trimStart('/')?.let { Uri.decode(it) }.orEmpty()
            if (provider.isEmpty() || id.isEmpty()) return null
            val quality = uri.getQueryParameter("q")?.trim()?.lowercase().orEmpty().ifBlank { "high" }
            return ParsedVirtualStream(provider = provider, itemId = id, qualityTier = quality)
        }

        fun parseMgUri(uri: Uri): Pair<String, String>? {
            val parsed = parseStreamUri(uri) ?: return null
            return parsed.provider to parsed.itemId
        }
    }
}
