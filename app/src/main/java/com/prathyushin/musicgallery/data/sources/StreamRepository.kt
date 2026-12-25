package com.prathyushin.musicgallery.data.sources

import android.content.Context
import android.util.LruCache
import com.prathyushin.musicgallery.data.NetworkRateLimiter
import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.toRecoCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared interface for first-class streaming sources (CC catalogs, self-hosted OpenSubsonic/Jellyfin,
 * Internet Radio directories, and debug-only user-installed plugins).
 */
interface StreamSource {
    val id: String
    val priority: Int
    suspend fun search(q: String, limit: Int = 20): List<Candidate>
    suspend fun resolve(c: Candidate): ResolvedStream?
    suspend fun healthy(): Boolean
}

/**
 * Process-wide source health cooldown tracker shared between [StreamRepository],
 * `MgStreamUriResolver`, and `MusicPlaybackService`.
 *
 * When a source fails or errors during stream resolution/playback, it is marked unhealthy
 * for [DEFAULT_COOLDOWN_MS] (5 minutes) so subsequent resolutions fail over immediately.
 */
object SourceHealthRegistry {
    const val DEFAULT_COOLDOWN_MS: Long = 5L * 60L * 1000L

    private val unhealthyUntilMs = ConcurrentHashMap<String, Long>()

    fun markUnhealthy(
        sourceId: String,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val key = sourceId.trim().lowercase()
        if (key.isEmpty()) return
        unhealthyUntilMs[key] = nowMs + cooldownMs.coerceAtLeast(1_000L)
    }

    fun markHealthy(sourceId: String) {
        val key = sourceId.trim().lowercase()
        if (key.isEmpty()) return
        unhealthyUntilMs.remove(key)
    }

    fun isHealthy(sourceId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val key = sourceId.trim().lowercase()
        val until = unhealthyUntilMs[key] ?: return true
        if (nowMs >= until) {
            unhealthyUntilMs.remove(key)
            return true
        }
        return false
    }

    fun reset() {
        unhealthyUntilMs.clear()
    }
}

/**
 * Unified stream resolution repository with:
 * - LRU in-memory TTL cache ([resolveCache])
 * - Per-source rate limiting ([limiter])
 * - Priority-ordered automatic failover with temporary unhealthy cooldown marking
 * - Queue lookahead prefetching for the next 2–3 upcoming items
 */
class StreamRepository(
    private val sources: List<StreamSource>,
    private val limiter: NetworkRateLimiter = NetworkRateLimiter,
    private val resolveCache: LruCache<String, ResolvedStream> = LruCache(256),
    private val unhealthyCooldownMs: Long = SourceHealthRegistry.DEFAULT_COOLDOWN_MS,
    private val nowMs: () -> Long = System::currentTimeMillis
) {
    private val localUnhealthyUntil = ConcurrentHashMap<String, Long>()

    fun isSourceHealthy(sourceId: String): Boolean {
        val now = nowMs()
        val key = sourceId.lowercase()
        val localUntil = localUnhealthyUntil[key]
        if (localUntil != null) {
            if (now < localUntil) return false
            localUnhealthyUntil.remove(key)
        }
        return SourceHealthRegistry.isHealthy(key, now)
    }

    fun markUnhealthy(sourceId: String, cooldownMs: Long = unhealthyCooldownMs) {
        val now = nowMs()
        val key = sourceId.lowercase()
        localUnhealthyUntil[key] = now + cooldownMs.coerceAtLeast(1_000L)
        SourceHealthRegistry.markUnhealthy(key, cooldownMs, now)
    }

    fun markHealthy(sourceId: String) {
        val key = sourceId.lowercase()
        localUnhealthyUntil.remove(key)
        SourceHealthRegistry.markHealthy(key)
    }

    fun invalidate(candidateId: String) {
        resolveCache.remove(candidateId)
    }

    fun peekCached(candidateId: String): ResolvedStream? {
        val cached = resolveCache.get(candidateId) ?: return null
        return if (cached.expiresAt > nowMs()) cached else {
            resolveCache.remove(candidateId)
            null
        }
    }

    suspend fun searchAll(query: String, limitPerSource: Int = 20): List<Candidate> =
        withContext(Dispatchers.IO) {
            val active = sources
                .filter { isSourceHealthy(it.id) && runCatching { it.healthy() }.getOrDefault(false) }
                .sortedBy { it.priority }
            coroutineScope {
                active.map { source ->
                    async {
                        runCatching {
                            limiter.run("search:${source.id}", minIntervalMs = 250L) {
                                source.search(query, limitPerSource)
                            }.orEmpty()
                        }.getOrElse {
                            markUnhealthy(source.id)
                            emptyList()
                        }
                    }
                }.awaitAll().flatten()
            }
        }

    /**
     * Resolves a playable HTTPS/local stream URL for [c], checking [resolveCache] first
     * and failing over across healthy sources sorted by [StreamSource.priority].
     * Any source that throws or fails resolution is marked unhealthy for [unhealthyCooldownMs].
     */
    suspend fun resolve(c: Candidate): ResolvedStream? {
        val now = nowMs()
        resolveCache.get(c.id)?.takeIf { it.expiresAt > now }?.let { return it }

        val orderedSources = sources
            .filter { isSourceHealthy(it.id) }
            .sortedWith(
                compareByDescending<StreamSource> {
                    !c.catalogId.isNullOrBlank() && it.id.equals(c.catalogId, ignoreCase = true)
                }.thenBy { it.priority }
            )

        for (source in orderedSources) {
            val isReady = runCatching { source.healthy() }.getOrDefault(false)
            if (!isReady) {
                markUnhealthy(source.id)
                continue
            }
            val resolved = try {
                limiter.run("resolve:${source.id}:${c.id}", minIntervalMs = 200L) {
                    source.resolve(c)
                }
            } catch (_: Throwable) {
                markUnhealthy(source.id)
                null
            }
            if (resolved != null && resolved.url.isNotBlank()) {
                markHealthy(source.id)
                resolveCache.put(c.id, resolved)
                return resolved
            } else if (c.catalogId != null && source.id.equals(c.catalogId, ignoreCase = true)) {
                // Primary catalog for this candidate failed to resolve; cool it down and fail over.
                markUnhealthy(source.id)
            }
        }
        return null
    }

    /**
     * Resolves URLs for the next 2–3 upcoming queue items into [resolveCache] while the current track plays.
     */
    suspend fun prefetch(candidates: List<Candidate>, maxItems: Int = 3): Int =
        withContext(Dispatchers.IO) {
            val targets = candidates.take(maxItems.coerceIn(1, 5))
            coroutineScope {
                targets.map { cand ->
                    async {
                        if (peekCached(cand.id) != null) true
                        else runCatching { resolve(cand) != null }.getOrDefault(false)
                    }
                }.awaitAll().count { it }
            }
        }
}

/**
 * Adapts any registered [MusicSourceProvider] onto the prioritized [StreamSource] interface.
 */
class MusicSourceProviderStreamAdapter(
    private val context: Context,
    private val provider: MusicSourceProvider,
    override val priority: Int
) : StreamSource {
    override val id: String = provider.sourceId.lowercase()

    override suspend fun search(q: String, limit: Int): List<Candidate> {
        val tracks = provider.search(context, q, limit).getOrNull().orEmpty()
        return tracks.map { it.toRecoCandidate() }
    }

    override suspend fun resolve(c: Candidate): ResolvedStream? {
        val rawId = extractRemoteItemId(c.id, id)
        val direct = provider.resolveStream(context, rawId).getOrNull()
        if (direct != null) return direct
        // Cross-source failover lookup by artist + candidate id/title when primary source dropped
        if (c.artist.isNotBlank()) {
            val alt = provider.search(context, c.artist, limit = 5).getOrNull().orEmpty()
                .firstOrNull { it.contentUri?.startsWith("http", ignoreCase = true) == true }
            if (alt != null && !alt.contentUri.isNullOrBlank()) {
                return ResolvedStream(
                    uri = alt.contentUri,
                    customCacheKey = "$id:${alt.resolvedStableKey()}",
                    license = "Open License"
                )
            }
        }
        return null
    }

    override suspend fun healthy(): Boolean = SourceHealthRegistry.isHealthy(id)

    private fun extractRemoteItemId(candidateId: String, sourceId: String): String {
        val prefixes = listOf(
            "open:$sourceId:",
            "selfhosted:$sourceId:",
            "$sourceId:"
        )
        for (prefix in prefixes) {
            if (candidateId.startsWith(prefix, ignoreCase = true)) {
                return candidateId.substring(prefix.length)
            }
        }
        return candidateId
    }
}

object StreamRepositoryFactory {
    private val DEFAULT_PRIORITIES = mapOf(
        "opensubsonic" to 10,
        "jellyfin" to 15,
        "audius" to 20,
        "jamendo" to 25,
        "archive" to 30,
        "fma" to 35,
        "ccmixter" to 40,
        "openverse" to 45,
        "musopen" to 50,
        "funkwhale" to 55,
        "librivox" to 60,
        "radiobrowser" to 70,
        "somafm" to 75,
        "soundcloud" to 80
    )

    fun createDefault(context: Context): StreamRepository {
        val appCtx = context.applicationContext
        val adapted = MusicSourceRegistry.allProviders().map { provider ->
            val prio = DEFAULT_PRIORITIES[provider.sourceId.lowercase()] ?: 100
            MusicSourceProviderStreamAdapter(appCtx, provider, prio)
        }
        return StreamRepository(sources = adapted)
    }
}
