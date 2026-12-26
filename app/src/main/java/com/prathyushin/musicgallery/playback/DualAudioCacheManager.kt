package com.prathyushin.musicgallery.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import android.net.Uri
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.prathyushin.musicgallery.data.StreamQualityPolicyStore
import com.prathyushin.musicgallery.data.StreamQualitySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Dual-Pool Media3 SimpleCache architecture:
 * - Pool A (Ephemeral Streaming Buffer): 150 MB LRU cache inside dedicated `cacheDir/stream_cache`
 *   (warmed asynchronously on `Dispatchers.IO` to avoid blocking main-thread service creation).
 * - Pool B (Persistent Licensed Offline Downloads): NoOpCacheEvictor pool paired with a read-only
 *   CacheDataSource (`setCacheWriteDataSinkFactory(null)`) for license-verified CC0/CC-BY/PD/self-hosted tracks.
 */
@OptIn(UnstableApi::class)
object DualAudioCacheManager {
    private const val DEFAULT_EPHEMERAL_CACHE_BYTES = 512L * 1024L * 1024L
    private const val MIN_CACHE_BYTES = StreamQualitySettings.MIN_CACHE_CAP_MB.toLong() * 1024L * 1024L
    private const val MAX_CACHE_BYTES = StreamQualitySettings.MAX_CACHE_CAP_MB.toLong() * 1024L * 1024L

    @Volatile
    private var activeCapBytes: Long = DEFAULT_EPHEMERAL_CACHE_BYTES

    fun configuredCacheCapBytes(context: Context): Long {
        return runCatching {
            StreamQualityPolicyStore(context.applicationContext).load().cacheCapBytes
                .coerceIn(MIN_CACHE_BYTES, MAX_CACHE_BYTES)
        }.getOrDefault(DEFAULT_EPHEMERAL_CACHE_BYTES)
    }

    fun updateCacheCapMb(context: Context, capMb: Int) {
        val clampedMb = capMb.coerceIn(
            StreamQualitySettings.MIN_CACHE_CAP_MB,
            StreamQualitySettings.MAX_CACHE_CAP_MB
        )
        val store = StreamQualityPolicyStore(context.applicationContext)
        store.save(store.load().copy(cacheCapMb = clampedMb))
        activeCapBytes = clampedMb.toLong() * 1024L * 1024L
    }
    private const val EPHEMERAL_DIR = "stream_cache"
    private const val PERSISTENT_DIR = "mg_persistent_offline_cache"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var ephemeralCache: SimpleCache? = null

    @Volatile
    private var persistentCache: SimpleCache? = null

    @Volatile
    private var dbProvider: StandaloneDatabaseProvider? = null

    /**
     * Pre-warms singleton [SimpleCache] instances on a background IO thread so directory
     * scanning never blocks `MusicPlaybackService.onCreate()` on the main thread.
     */
    fun warmUpAsync(context: Context) {
        val appCtx = context.applicationContext
        ioScope.launch {
            runCatching {
                getEphemeralCache(appCtx)
                getPersistentCache(appCtx)
            }
        }
    }

    private fun ensureDbProvider(context: Context): StandaloneDatabaseProvider {
        return dbProvider ?: synchronized(this) {
            dbProvider ?: StandaloneDatabaseProvider(context.applicationContext).also { dbProvider = it }
        }
    }

    fun getEphemeralCache(context: Context): SimpleCache {
        return ephemeralCache ?: synchronized(this) {
            val capBytes = configuredCacheCapBytes(context)
            activeCapBytes = capBytes
            ephemeralCache ?: SimpleCache(
                File(context.applicationContext.cacheDir, EPHEMERAL_DIR).apply { mkdirs() },
                LeastRecentlyUsedCacheEvictor(capBytes),
                ensureDbProvider(context)
            ).also { ephemeralCache = it }
        }
    }

    /**
     * Checks whether a track's audio bytes are already present in either the persistent
     * offline cache or the user-sized LRU streaming cache (for offline fallback).
     */
    fun isTrackCached(context: Context, cacheKey: String?): Boolean {
        if (cacheKey.isNullOrBlank()) return false
        return runCatching {
            val pCached = persistentCache?.getCachedBytes(cacheKey, 0L, Long.MAX_VALUE) ?: 0L
            if (pCached > 0L) return true
            val eCached = ephemeralCache?.getCachedBytes(cacheKey, 0L, Long.MAX_VALUE) ?: 0L
            eCached > 0L
        }.getOrDefault(false)
    }

    /**
     * Selectively caches a track the user finished or liked into the LRU SimpleCache
     * so likely replays start instantaneously and remain available offline.
     */
    fun cacheCompletedOrLikedTrackAsync(
        context: Context,
        uri: String?,
        cacheKey: String?,
        upstreamFactory: DataSource.Factory
    ) {
        if (uri.isNullOrBlank()) return
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return
        val scheme = parsed.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https" && !MgStreamUriResolver.isVirtualStreamScheme(scheme)) return
        val appCtx = context.applicationContext
        ioScope.launch {
            runCatching {
                val ds = CacheDataSource.Factory()
                    .setCache(getEphemeralCache(appCtx))
                    .setUpstreamDataSourceFactory(upstreamFactory)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
                val spec = DataSpec.Builder()
                    .setUri(parsed)
                    .apply { if (!cacheKey.isNullOrBlank()) setKey(cacheKey) }
                    .build()
                CacheWriter(ds, spec, null, null).cache()
            }
        }
    }

    fun getPersistentCache(context: Context): SimpleCache {
        return persistentCache ?: synchronized(this) {
            persistentCache ?: SimpleCache(
                File(context.applicationContext.filesDir, PERSISTENT_DIR).apply { mkdirs() },
                NoOpCacheEvictor(),
                ensureDbProvider(context)
            ).also { persistentCache = it }
        }
    }

    /**
     * Playback DataSource factory: checks persistent licensed offline cache first (read-only),
     * then falls back to the 150 MB LRU ephemeral streaming buffer (`FLAG_IGNORE_CACHE_ON_ERROR`).
     * Defers `SimpleCache` initialization lazily to ExoPlayer's background loader thread when
     * `warmUpAsync` has not yet finished.
     */
    fun buildPlaybackCacheDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory
    ): DataSource.Factory {
        val appCtx = context.applicationContext
        warmUpAsync(appCtx)
        return DataSource.Factory {
            runCatching {
                val ephemeralFactory = CacheDataSource.Factory()
                    .setCache(getEphemeralCache(appCtx))
                    .setUpstreamDataSourceFactory(upstreamFactory)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

                CacheDataSource.Factory()
                    .setCache(getPersistentCache(appCtx))
                    .setUpstreamDataSourceFactory(ephemeralFactory)
                    .setCacheWriteDataSinkFactory(null) // Read-only during playback; persistent writes are license-gated
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
            }.getOrElse { err ->
                android.util.Log.w("DualAudioCacheManager", "SimpleCache unavailable; falling back to direct stream", err)
                upstreamFactory.createDataSource()
            }
        }
    }

    /**
     * Enforces open-license / self-hosted download eligibility before persisting audio offline.
     * Blocks commercial/non-downloadable catalog tracks (e.g. Jamendo `audiodownload_allowed == false`).
     */
    fun isPersistentDownloadPermitted(
        provider: String,
        licenseBadge: String,
        audiodownloadAllowed: Boolean = true
    ): Boolean {
        if (!audiodownloadAllowed) return false
        val normalized = provider.lowercase().trim()
        if (normalized == "radiobrowser" || normalized == "spotify" || normalized == "youtube") {
            return false
        }
        if (normalized == "subsonic" || normalized == "opensubsonic" || normalized == "jellyfin" ||
            normalized == "funkwhale" || normalized == "archive" || normalized == "fma" ||
            normalized == "librivox" || normalized == "musopen" || normalized == "ccmixter"
        ) {
            return true
        }
        val lic = licenseBadge.uppercase()
        return lic.contains("CC0") || lic.contains("CC-BY") || lic.contains("CC BY") ||
            lic.contains("PD") || lic.contains("PUBLIC DOMAIN")
    }

    @Synchronized
    fun release() {
        runCatching { ephemeralCache?.release() }
        runCatching { persistentCache?.release() }
        ephemeralCache = null
        persistentCache = null
        dbProvider = null
    }
}
