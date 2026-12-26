package com.prathyushin.musicgallery

import android.content.Context
import android.graphics.Bitmap
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.glassplayer.formatCollectionMetaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistCoverResolutionTest {

    @Test
    fun loadPlaylistCoverBitmap_returnsSavedCustomCoverAndClearsOnReset() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val playlistId = 424242L
        val targetFile = CoverArtFetcher.playlistCoverFile(context, playlistId)
        targetFile.parentFile?.mkdirs()

        try {
            val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            FileOutputStream(targetFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }

            val loaded = ArtworkRepository.loadPlaylistCoverBitmap(context, playlistId)
            assertNotNull("Expected custom playlist cover bitmap to load", loaded)
            assertTrue(loaded!!.width > 0 && loaded.height > 0)

            val versionBefore = ArtworkRepository.coverUpdateVersion.value
            CoverArtFetcher.clearCustomPlaylistCover(context, playlistId)
            ArtworkRepository.notifyPlaylistCoverUpdated(playlistId)

            assertTrue(
                "Expected coverUpdateVersion to increment",
                ArtworkRepository.coverUpdateVersion.value > versionBefore
            )
            val afterClear = ArtworkRepository.loadPlaylistCoverBitmap(context, playlistId)
            assertNull("Expected null after clearing custom playlist cover", afterClear)
        } finally {
            targetFile.delete()
        }
    }

    @Test
    fun formatCollectionMetaLine_supportsPlaylistKindLabel() {
        val tracks = listOf(
            Track(id = 1L, title = "A", artist = "X", album = "Alb", durationMs = 180_000L),
            Track(id = 2L, title = "B", artist = "Y", album = "Alb2", durationMs = 240_000L)
        )
        assertEquals(
            "PLAYLIST · 2 SONGS · 7 MIN",
            formatCollectionMetaLine(tracks, kindLabel = "PLAYLIST")
        )
    }
}
