package com.prathyushin.musicgallery.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.CanonicalTrackMatcher
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnlinePlaybackCrashGuardTest {

    private class ThrowingDataSource(private val err: Throwable) : BaseDataSource(true) {
        override fun open(dataSpec: DataSpec): Long {
            throw err
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = -1
        override fun getUri(): Uri? = null
        override fun close() = Unit
    }

    private class FakeSuccessDataSource(private val bytesLen: Long) : BaseDataSource(true) {
        var openedUri: Uri? = null
        override fun open(dataSpec: DataSpec): Long {
            openedUri = dataSpec.uri
            return bytesLen
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = -1
        override fun getUri(): Uri? = openedUri
        override fun close() = Unit
    }

    @Test
    fun cachedRemoteFailureFallsBackToDirectStreamWithoutCrashing() {
        val directDs = FakeSuccessDataSource(4096L)
        val factory = LocalAndStreamDataSourceFactory(
            localFactory = DataSource.Factory { FakeSuccessDataSource(1L) },
            remoteFactory = DataSource.Factory {
                ThrowingDataSource(IllegalStateException("Another SimpleCache instance uses the folder"))
            },
            liveDirectFactory = DataSource.Factory { directDs }
        )

        val ds = factory.createDataSource()
        val uri = Uri.parse("https://archive.org/download/demo/song.mp3")
        val len = ds.open(DataSpec(uri))
        assertEquals(4096L, len)
        assertEquals(uri, directDs.openedUri)
        ds.close()
    }

    @Test
    fun unexpectedRuntimeErrorIsWrappedInIoExceptionForExoPlayer() {
        val factory = LocalAndStreamDataSourceFactory(
            localFactory = DataSource.Factory { FakeSuccessDataSource(1L) },
            remoteFactory = DataSource.Factory {
                ThrowingDataSource(IllegalStateException("Cache corrupted"))
            },
            liveDirectFactory = DataSource.Factory {
                ThrowingDataSource(SecurityException("Blocked by policy"))
            }
        )

        val ds = factory.createDataSource()
        try {
            ds.open(DataSpec(Uri.parse("https://archive.org/download/demo/song.mp3")))
            fail("Expected IOException")
        } catch (io: IOException) {
            assertTrue(io.message.orEmpty().contains("Direct stream open failed"))
        } finally {
            ds.close()
        }
    }

    @Test
    fun bracketStrippingAndIndicTextStaySafeOnOnlineTrackMetadata() {
        val track = Track(
            id = -99L,
            title = "പ്രണയം (Official Audio) [HD] {Remastered}",
            artist = "Vidyasagar",
            album = "Classic",
            albumId = -1L,
            durationMs = 240_000L,
            contentUri = "https://archive.org/download/demo/pranayam.mp3"
        )
        val key = HybridEndlessQueueEngine.canonicalCompositionKey(track)
        assertEquals("പ്രണയം", key)

        val identity = CanonicalTrackMatcher.extractIdentity("Midnight Rain (Official Audio) [HD] {Remastered}", "Taylor Swift")
        assertEquals("midnight rain", identity.cleanTitle)
    }
}
