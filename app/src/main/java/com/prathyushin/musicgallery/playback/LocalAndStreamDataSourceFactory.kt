package com.prathyushin.musicgallery.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener

/**
 * Scheme-aware Media3 DataSource.Factory that routes local device audio
 * (`content://`, `file://`, `android.resource://`, `asset://`) directly to Android's
 * [DefaultDataSource] while routing remote/virtual streams (`http://`, `https://`, `mg://`)
 * through the cached & resolving streaming pipeline.
 *
 * Prevents local MediaStore tracks from hitting `DefaultHttpDataSource` (which only
 * supports HTTP/HTTPS and causes silent playback failures on local files) and avoids
 * unnecessarily copying local files into the streaming `SimpleCache`.
 */
@OptIn(UnstableApi::class)
class LocalAndStreamDataSourceFactory(
    private val localFactory: DataSource.Factory,
    private val remoteFactory: DataSource.Factory,
    private val liveDirectFactory: DataSource.Factory = remoteFactory
) : DataSource.Factory {

    constructor(
        context: Context,
        remoteFactory: DataSource.Factory,
        liveDirectFactory: DataSource.Factory = remoteFactory
    ) : this(
        localFactory = DefaultDataSource.Factory(context.applicationContext),
        remoteFactory = remoteFactory,
        liveDirectFactory = liveDirectFactory
    )

    override fun createDataSource(): DataSource {
        return RoutingDataSource(
            localFactory = localFactory,
            remoteFactory = remoteFactory,
            liveDirectFactory = liveDirectFactory
        )
    }

    private class RoutingDataSource(
        private val localFactory: DataSource.Factory,
        private val remoteFactory: DataSource.Factory,
        private val liveDirectFactory: DataSource.Factory
    ) : DataSource {
        private var localDataSource: DataSource? = null
        private var remoteDataSource: DataSource? = null
        private var liveDirectDataSource: DataSource? = null
        private var activeDataSource: DataSource? = null
        private val transferListeners = mutableListOf<TransferListener>()

        override fun addTransferListener(transferListener: TransferListener) {
            transferListeners += transferListener
            localDataSource?.addTransferListener(transferListener)
            remoteDataSource?.addTransferListener(transferListener)
            liveDirectDataSource?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val isLocal = isLocalMediaScheme(dataSpec.uri.scheme)
            val isLive = !isLocal && isLikelyLiveRadioUrl(dataSpec.uri.toString())
            val target = when {
                isLocal -> {
                    localDataSource ?: localFactory.createDataSource().also { ds ->
                        transferListeners.forEach(ds::addTransferListener)
                        localDataSource = ds
                    }
                }
                isLive -> {
                    liveDirectDataSource ?: liveDirectFactory.createDataSource().also { ds ->
                        transferListeners.forEach(ds::addTransferListener)
                        liveDirectDataSource = ds
                    }
                }
                else -> {
                    remoteDataSource ?: remoteFactory.createDataSource().also { ds ->
                        transferListeners.forEach(ds::addTransferListener)
                        remoteDataSource = ds
                    }
                }
            }
            activeDataSource = target
            return try {
                target.open(dataSpec)
            } catch (io: java.io.IOException) {
                throw io
            } catch (t: Throwable) {
                runCatching { target.close() }
                if (!isLocal && !isLive && remoteFactory !== liveDirectFactory) {
                    val direct = liveDirectDataSource ?: liveDirectFactory.createDataSource().also { ds ->
                        transferListeners.forEach(ds::addTransferListener)
                        liveDirectDataSource = ds
                    }
                    activeDataSource = direct
                    try {
                        direct.open(dataSpec)
                    } catch (io2: java.io.IOException) {
                        throw io2
                    } catch (t2: Throwable) {
                        runCatching { direct.close() }
                        activeDataSource = null
                        throw java.io.IOException("Direct stream open failed: ${t2.message}", t2)
                    }
                } else {
                    activeDataSource = null
                    throw java.io.IOException("Stream open failed: ${t.message}", t)
                }
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            return activeDataSource?.read(buffer, offset, length) ?: -1
        }

        override fun getUri(): Uri? = activeDataSource?.uri

        override fun getResponseHeaders(): Map<String, List<String>> {
            return activeDataSource?.responseHeaders ?: emptyMap()
        }

        override fun close() {
            try {
                activeDataSource?.close()
            } finally {
                activeDataSource = null
            }
        }
    }

    companion object {
        private val LOCAL_SCHEMES = setOf(
            "content",
            "file",
            "android.resource",
            "asset",
            "rawresource",
            "data"
        )

        fun isLocalMediaScheme(scheme: String?): Boolean {
            val normalized = scheme?.trim()?.lowercase().orEmpty()
            return normalized.isEmpty() || normalized in LOCAL_SCHEMES
        }

        /**
         * Detects unbounded live radio streams (Icecast, Shoutcast, HLS, SomaFM, Radio Paradise, etc.)
         * so they bypass disk SimpleCache and start immediately without cache-lock stalls.
         */
        fun isLikelyLiveRadioUrl(url: String?): Boolean {
            val lower = url?.trim()?.lowercase().orEmpty()
            if (lower.isEmpty()) return false
            if (lower.contains(".m3u8")) return true
            if (lower.contains("somafm.com") ||
                lower.contains("radioparadise.com") ||
                lower.contains("icecast") ||
                lower.contains("shoutcast") ||
                lower.contains("streamguys") ||
                lower.contains("streamtheworld") ||
                lower.contains("zeno.fm") ||
                lower.contains("laut.fm") ||
                lower.contains("radiojar") ||
                lower.contains(":8000/") ||
                lower.contains(":8443/")
            ) return true
            // Streaming endpoints without a static file extension (other than Audius/archive) are typically live radio
            val path = lower.substringBefore('?')
            val hasStaticAudioExt = path.endsWith(".mp3") || path.endsWith(".m4a") ||
                path.endsWith(".mp4") || path.endsWith(".aac") || path.endsWith(".alac") ||
                path.endsWith(".aiff") || path.endsWith(".aif") || path.endsWith(".webm") ||
                path.endsWith(".wma") || path.endsWith(".ogg") || path.endsWith(".flac") ||
                path.endsWith(".wav") || path.endsWith(".opus") || path.contains("/v1/tracks/")
            return !hasStaticAudioExt && (lower.startsWith("https://") || lower.startsWith("http://"))
        }
    }
}
