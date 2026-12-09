package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgorithmConfigAndMixesTest {

    private fun indexed(
        id: Long,
        artist: String,
        album: String = "Album",
        energy: Float,
        rms: Float = -12f
    ) = IndexedTrack(
        id = id,
        contentKey = "ck-$id",
        mediaStoreId = id,
        durationMs = 200_000L,
        artistNorm = artist.lowercase(),
        albumNorm = album.lowercase(),
        energyProxy = energy,
        rmsDb = rms,
        analyzedAt = 1000L,
        modelVersion = 1
    )

    private fun track(id: Long, artist: String, title: String = "Song $id") = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album $id",
        albumId = id,
        durationMs = 200_000L,
        contentUri = "content://media/external/audio/media/$id",
        artworkUri = null,
        trackNumber = 1,
        year = 2024,
        dateAdded = 1000L,
        folderName = "Music",
        folderPath = "/Music",
        filePath = "/Music/$id.mp3"
    )

    @Test
    fun acousticTwinPrioritizesSoundalikeOverArtistDeepDive() {
        val seed = indexed(1L, "Artist A", energy = 0.80f)
        val sameArtistDifferentEnergy = indexed(2L, "Artist A", energy = 0.15f)
        val crossArtistTwin = indexed(3L, "Artist B", energy = 0.81f)

        val embeddings = mapOf(
            1L to floatArrayOf(1f, 0f, 0f),
            2L to floatArrayOf(0f, 1f, 0f),
            3L to floatArrayOf(0.99f, 0.05f, 0f)
        )

        val acousticRanked = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = listOf(sameArtistDifferentEnergy, crossArtistTwin),
            embeddings = embeddings,
            events = emptyList(),
            sessionPenalties = emptyMap(),
            nowMs = 10_000L,
            config = AlgorithmConfig(radioMode = RadioEngineMode.ACOUSTIC_TWIN, smoothEnergyTransitions = false)
        )
        assertEquals(3L, acousticRanked.first().id)

        val artistRanked = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = listOf(sameArtistDifferentEnergy, crossArtistTwin),
            embeddings = embeddings,
            events = emptyList(),
            sessionPenalties = emptyMap(),
            nowMs = 10_000L,
            config = AlgorithmConfig(
                radioMode = RadioEngineMode.ARTIST_DEEP_DIVE,
                artistDiversityWindow = 1,
                smoothEnergyTransitions = false
            )
        )
        assertEquals(2L, artistRanked.first().id)
    }

    @Test
    fun deepCutsSurfacesUnplayedTracksFromFavoriteArtists() {
        val t1 = track(1L, "Prateek Kuhad", "Played Hit")
        val t2 = track(2L, "Prateek Kuhad", "Unheard Deep Cut")
        val t3 = track(3L, "Random Artist", "Unrelated")

        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Prateek Kuhad", 200_000L, 1000L),
            MusicGalleryDatabase.PlayEventRow(1L, "Prateek Kuhad", 200_000L, 2000L)
        )

        val mix = VibeRecommendationEngine.buildDeepCutsMix(
            tracks = listOf(t1, t2, t3),
            playEvents = events,
            favoriteIds = setOf(1L),
            indexedByMediaId = emptyMap()
        )
        assertEquals(listOf(2L), mix.tracks.map { it.id })
    }

    @Test
    fun constellationMixExcludesTopArtistsAndSelectsCrossArtistTwins() {
        val anchor = track(1L, "Anchor Artist")
        val twin = track(2L, "Other Artist A")
        val distant = track(3L, "Other Artist B")

        val indexedMap = mapOf(
            1L to indexed(1L, "Anchor Artist", energy = 0.75f),
            2L to indexed(2L, "Other Artist A", energy = 0.74f),
            3L to indexed(3L, "Other Artist B", energy = 0.15f)
        )
        val embeddings = mapOf(
            1L to floatArrayOf(1f, 0f),
            2L to floatArrayOf(0.98f, 0.1f),
            3L to floatArrayOf(0f, 1f)
        )
        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Anchor Artist", 200_000L, 1000L)
        )

        val mix = VibeRecommendationEngine.buildArtistConstellationMix(
            tracks = listOf(anchor, twin, distant),
            playEvents = events,
            indexedByMediaId = indexedMap,
            embeddings = embeddings
        )
        assertFalse(mix.tracks.any { it.id == 1L })
        assertEquals(2L, mix.tracks.first().id)
    }

    @Test
    fun energyArcFlowOrdersTracksSmoothly() {
        val low = track(1L, "A")
        val mid = track(2L, "B")
        val high = track(3L, "C")
        val indexedMap = mapOf(
            1L to indexed(1L, "A", energy = 0.30f),
            2L to indexed(2L, "B", energy = 0.60f),
            3L to indexed(3L, "C", energy = 0.85f)
        )

        val mix = VibeRecommendationEngine.buildEnergyArcFlow(
            tracks = listOf(high, low, mid),
            indexedByMediaId = indexedMap
        )
        assertEquals(3, mix.tracks.size)
        assertTrue(mix.tracks.first().id == 1L)
    }
}
