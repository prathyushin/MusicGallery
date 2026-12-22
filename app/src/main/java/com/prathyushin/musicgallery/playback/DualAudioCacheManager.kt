package com.prathyushin.musicgallery.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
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
    private const val EPHEMERAL_CACHE_BYTES = 150L * 1024L * 1024L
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
            ephemeralCache ?: SimpleCache(
                File(context.applicationContext.cacheDir, EPHEMERAL_DIR).apply { mkdirs() },
                LeastRecentlyUsedCacheEvictor(EPHEMERAL_CACHE_BYTES),
                ensureDbProvider(context)
            ).also { ephemeralCache = it }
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
