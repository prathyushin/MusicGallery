package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class VibeRecommendationEngineTest {

    private fun track(id: Long, title: String, artist: String, album: String = "Album") = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 200_000L
    )

    private fun indexed(id: Long, energy: Float, rmsDb: Float) = IndexedTrack(
        id = id * 10,
        contentKey = "k_$id:1024",
        mediaStoreId = id,
        durationMs = 200_000L,
        artistNorm = "a_$id",
        albumNorm = "al_$id",
        rmsDb = rmsDb,
        energyProxy = energy,
        indexedAt = 1_000L
    )

    @Test
    fun moodMixSeparatesWorkoutFromChillUsingAcousticsAndKeywords() {
        val tChill = track(1L, "Midnight Lofi Breeze", "Artist A")
        val tWorkout = track(2L, "Gym Sprint Phonk", "Artist B")
        val indexedMap = mapOf(
            1L to indexed(1L, energy = 0.30f, rmsDb = -16f),
            2L to indexed(2L, energy = 0.90f, rmsDb = -7.5f)
        )

        val workoutMix = VibeRecommendationEngine.buildMoodMix(
            mood = MusicMood.WORKOUT,
            tracks = listOf(tChill, tWorkout),
            indexedByMediaId = indexedMap,
            radioEvents = emptyList(),
            favoriteIds = emptySet(),
            nowMs = 10_000_000L
        )
        assertEquals(tWorkout.id, workoutMix.tracks.first().id)

        val chillMix = VibeRecommendationEngine.buildMoodMix(
            mood = MusicMood.CHILL,
            tracks = listOf(tChill, tWorkout),
            indexedByMediaId = indexedMap,
            radioEvents = emptyList(),
            favoriteIds = emptySet(),
            nowMs = 10_000_000L
        )
        assertEquals(tChill.id, chillMix.tracks.first().id)
    }

    @Test
    fun weatherMixAdaptsToMonsoonVsSummer() {
        val tRain = track(1L, "Monsoon Rain Echo", "Artist A")
        val tSummer = track(2L, "Summer Sun Dance", "Artist B")
        val indexedMap = mapOf(
            1L to indexed(1L, energy = 0.30f, rmsDb = -16f),
            2L to indexed(2L, energy = 0.78f, rmsDb = -9.5f)
        )

        val monsoon = VibeRecommendationEngine.buildWeatherMix(
            season = ActiveSeason.MONSOON,
            tracks = listOf(tRain, tSummer),
            indexedByMediaId = indexedMap,
            favoriteIds = emptySet()
        )
        assertEquals(tRain.id, monsoon.tracks.first().id)

        val summer = VibeRecommendationEngine.buildWeatherMix(
            season = ActiveSeason.SUMMER,
            tracks = listOf(tRain, tSummer),
            indexedByMediaId = indexedMap,
            favoriteIds = emptySet()
        )
        assertEquals(tSummer.id, summer.tracks.first().id)
    }

    @Test
    fun timeOfDayHabitMixMatchesCurrentHourWindow() {
        val tMorning = track(1L, "Coffee Walk", "Artist A")
        val tNight = track(2L, "Night Drive", "Artist B")
        val morningTs = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 8) }.timeInMillis
        val nightTs = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23) }.timeInMillis

        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 200_000L, morningTs),
            MusicGalleryDatabase.PlayEventRow(2L, "Artist B", 200_000L, nightTs)
        )

        val nightMix = VibeRecommendationEngine.buildTimeOfDayHabitMix(
            currentHour24 = 23,
            tracks = listOf(tMorning, tNight),
            playEvents = events,
            indexedByMediaId = emptyMap()
        )
        assertEquals(listOf(tNight.id), nightMix.tracks.map { it.id })
    }

    @Test
    fun rediscoverMixFindsOlderRepeatsNotPlayedRecently() {
        val now = 100L * 86_400_000L
        val oldGem = track(1L, "Old Favorite", "Artist A")
        val playedToday = track(2L, "Recent Song", "Artist B")

        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 200_000L, now - 30L * 86_400_000L),
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 200_000L, now - 25L * 86_400_000L),
            MusicGalleryDatabase.PlayEventRow(2L, "Artist B", 200_000L, now - 1L * 86_400_000L)
        )

        val rediscover = VibeRecommendationEngine.buildRediscoverMix(
            tracks = listOf(oldGem, playedToday),
            playEvents = events,
            favoriteIds = emptySet(),
            nowMs = now
        )
        assertTrue(rediscover.tracks.any { it.id == oldGem.id })
        assertTrue(rediscover.tracks.none { it.id == playedToday.id })
    }
}
