package com.prathyushin.musicgallery.ui.screens

import androidx.compose.ui.graphics.Color
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicUiThemeTest {

    private fun sampleTrack(
        id: Long,
        filePath: String = "/music/song.mp3",
        year: Int = 2024
    ) = Track(
        id = id,
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        durationMs = 210_000L,
        filePath = filePath,
        year = year
    )

    @Test
    fun resolveTokensProducesDistinctCalmDarkAndLightPalettes() {
        val artwork = ArtworkPalette(
            primaryGlow = Color(0xFF4A90E2),
            secondaryGlow = Color(0xFF1E3A5F),
            accent = Color(0xFF64DBE8)
        )
        val dark = MusicUserInterfaceTheme.resolveTokens(artwork, Color(0xFF3781FC), isLightMode = false)
        val light = MusicUserInterfaceTheme.resolveTokens(artwork, Color(0xFF3781FC), isLightMode = true)

        assertNotEquals(dark.canvasColor, light.canvasColor)
        assertNotEquals(dark.topGradientColor, dark.canvasColor)
        assertNotEquals(light.topGradientColor, light.canvasColor)
    }

    @Test
    fun qualityBadgeAndReleaseYearReflectActualTrackMetadata() {
        val flacTracks = listOf(
            sampleTrack(1, filePath = "/storage/Music/01.flac", year = 2023),
            sampleTrack(2, filePath = "/storage/Music/02.flac", year = 2023)
        )
        assertEquals("LOSSLESS", MusicUserInterfaceTheme.resolveCollectionQualityBadge(flacTracks))
        assertEquals(2023, MusicUserInterfaceTheme.resolveReleaseYear(flacTracks))

        val wavTracks = listOf(sampleTrack(3, filePath = "/storage/Music/master.wav", year = 2025))
        assertEquals("HI-RES LOSSLESS", MusicUserInterfaceTheme.resolveCollectionQualityBadge(wavTracks))
        assertEquals(2025, MusicUserInterfaceTheme.resolveReleaseYear(wavTracks))
    }

    @Test
    fun barcodeWeightsAreDeterministicAndWithinExpectedBounds() {
        val a = MusicUserInterfaceTheme.generateBarcodeWeights("Album A|Artist|10", barCount = 44)
        val b = MusicUserInterfaceTheme.generateBarcodeWeights("Album A|Artist|10", barCount = 44)
        val c = MusicUserInterfaceTheme.generateBarcodeWeights("Album B|Artist|10", barCount = 44)

        assertEquals(44, a.size)
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertTrue(a.all { it in 1..4 })
    }
}
