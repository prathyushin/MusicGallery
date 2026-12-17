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
    private val remoteFactory: DataSource.Factory
) : DataSource.Factory {

    constructor(context: Context, remoteFactory: DataSource.Factory) : this(
        localFactory = DefaultDataSource.Factory(context.applicationContext),
        remoteFactory = remoteFactory
    )

    override fun createDataSource(): DataSource {
        return RoutingDataSource(
            localFactory = localFactory,
            remoteFactory = remoteFactory
        )
    }

    private class RoutingDataSource(
        private val localFactory: DataSource.Factory,
        private val remoteFactory: DataSource.Factory
    ) : DataSource {
        private var localDataSource: DataSource? = null
        private var remoteDataSource: DataSource? = null
        private var activeDataSource: DataSource? = null
        private val transferListeners = mutableListOf<TransferListener>()

        override fun addTransferListener(transferListener: TransferListener) {
            transferListeners += transferListener
            localDataSource?.addTransferListener(transferListener)
            remoteDataSource?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val target = if (isLocalMediaScheme(dataSpec.uri.scheme)) {
                localDataSource ?: localFactory.createDataSource().also { ds ->
                    transferListeners.forEach(ds::addTransferListener)
                    localDataSource = ds
                }
            } else {
                remoteDataSource ?: remoteFactory.createDataSource().also { ds ->
                    transferListeners.forEach(ds::addTransferListener)
                    remoteDataSource = ds
                }
            }
            activeDataSource = target
            return target.open(dataSpec)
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
    }
}
