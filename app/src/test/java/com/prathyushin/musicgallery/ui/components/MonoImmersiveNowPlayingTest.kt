package com.prathyushin.musicgallery.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonoImmersiveNowPlayingTest {

    private fun sampleTrack(
        id: Long = 1L,
        title: String = "Track $id",
        artist: String = "Artist",
        album: String = "Midnight Horizons",
        albumId: Long = 42L,
        durationMs: Long = 180_000L,
        year: Int = 2024,
        folderName: String = "Music"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        albumId = albumId,
        year = year,
        folderName = folderName
    )

    @Test
    fun `resolveMonoContrastTokens keeps scrim dark even for very bright artwork`() {
        val brightPalette = ArtworkPalette(
            primaryGlow = Color(0xFFFFF8E1),
            secondaryGlow = Color(0xFFEEEEEE),
            accent = Color(0xFF101018)
        )
        val tokens = resolveMonoContrastTokens(brightPalette)
        assertTrue(
            "Scrim anchor should remain dark for crisp white typography",
            tokens.scrimAnchor.luminance() < 0.15f
        )
        assertTrue(
            "Very dark accent should be lifted for readability",
            tokens.accent.luminance() > 0.10f
        )
    }

    @Test
    fun `formatMonoMetadataFooter formats album count duration and year`() {
        val albumTracks = (1L..17L).map { sampleTrack(id = it, durationMs = 180_000L, year = 2024) }
        val footer = formatMonoMetadataFooter(
            track = albumTracks.first(),
            albumTracks = albumTracks,
            queueTracks = albumTracks
        )
        assertEquals("ALBUM  ·  17 SONGS  ·  51 MIN  ·  2024", footer)
    }

    @Test
    fun `formatMonoMetadataFooter formats hours when album exceeds 60 minutes`() {
        val albumTracks = (1L..20L).map { sampleTrack(id = it, durationMs = 240_000L, year = 0, folderName = "Synthwave") }
        val footer = formatMonoMetadataFooter(
            track = albumTracks.first(),
            albumTracks = albumTracks,
            queueTracks = albumTracks
        )
        assertEquals("ALBUM  ·  20 SONGS  ·  1 HR 20 MIN  ·  SYNTHWAVE", footer)
    }

    @Test
    fun `formatMonoMetadataFooter falls back to queue scope when album library empty`() {
        val single = sampleTrack(id = 99L, album = "", albumId = 0L, durationMs = 210_000L, year = 2026)
        val footer = formatMonoMetadataFooter(
            track = single,
            albumTracks = emptyList(),
            queueTracks = listOf(single)
        )
        assertEquals("QUEUE  ·  1 SONG  ·  3 MIN  ·  2026", footer)
    }

    @Test
    fun `formatMonoMetadataFooter detects live radio stream`() {
        val radio = sampleTrack(id = -5L, album = "Live Radio", durationMs = 0L)
        val footer = formatMonoMetadataFooter(
            track = radio,
            albumTracks = emptyList(),
            queueTracks = listOf(radio)
        )
        assertEquals("LIVE RADIO  ·  STREAMING", footer)
    }
}
