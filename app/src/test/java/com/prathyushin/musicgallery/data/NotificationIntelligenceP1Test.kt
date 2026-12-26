package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.recommendation.ondevice.TrackSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class NotificationIntelligenceP1Test {

    private val utc = TimeZone.getTimeZone("UTC")
    private val dayMs = 24L * 3600L * 1000L

    private fun weekdayMiddayUtc(): Long = Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, 16, 14, 0, 0) // Wednesday
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun sundayEveningUtc(): Long = Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, 20, 19, 0, 0) // Sunday 19:00
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun sampleLibrary(size: Int = 8): List<LocalPlayableTrackInfo> {
        return (1..size).map { idx ->
            LocalPlayableTrackInfo(
                trackId = idx.toLong(),
                stableKey = "local:$idx",
                title = if (idx == 1) "Malare" else "Track $idx",
                artist = if (idx == 1) "Vijay Yesudas" else "Artist $idx",
                isPlayableLocally = true
            )
        }
    }

    @Test
    fun coldStartNewcomer_receivesNoNotification() {
        val candidate = NotificationCandidateGenerator.selectBestP1Candidate(
            playableTracks = sampleLibrary(),
            favoriteTrackIds = emptySet(),
            trackSignals = emptyMap(),
            playEvents = emptyList(),
            nowMs = weekdayMiddayUtc(),
            timeZone = utc
        )
        assertNull(candidate)
    }

    @Test
    fun malayalamFilmSongFan_surfacesHighConfidenceRediscoveryFavourite() {
        val now = weekdayMiddayUtc()
        val fortyFiveDaysAgo = now - 45L * dayMs
        val signals = mapOf(
            "local:1" to TrackSignal(
                trackId = "local:1",
                plays = 9,
                rewardSum = 8.2,
                earlySkips = 0,
                replays = 3,
                lastPlayed = fortyFiveDaysAgo
            )
        )

        val candidate = NotificationCandidateGenerator.selectBestP1Candidate(
            playableTracks = sampleLibrary(),
            favoriteTrackIds = setOf(1L),
            trackSignals = signals,
            playEvents = emptyList(),
            nowMs = now,
            timeZone = utc
        )

        assertNotNull(candidate)
        assertEquals(NotificationCategory.REDISCOVERY, candidate!!.category)
        assertEquals("rediscovery:local:1", candidate.candidateKey)
        assertTrue(candidate.confidenceScore >= NotificationCoordinator.MIN_NOTIFICATION_SCORE)
        assertTrue(candidate.message.contains("Malare"))
        assertTrue(candidate.message.contains("Vijay Yesudas"))
        assertEquals(NotificationActionPayload.OpenTrack("local:1"), candidate.actionPayload)
    }

    @Test
    fun skipperOfflineOnlyTinyLibraryAndMetadataPoor_allReturnNull() {
        val now = weekdayMiddayUtc()
        val sixtyDaysAgo = now - 60L * dayMs

        // 1. Skipper (high early skips)
        val skippedSignals = mapOf(
            "local:1" to TrackSignal(
                trackId = "local:1",
                plays = 4,
                rewardSum = -2.0,
                earlySkips = 4,
                replays = 0,
                lastPlayed = sixtyDaysAgo
            )
        )
        assertNull(
            NotificationCandidateGenerator.selectBestP1Candidate(
                playableTracks = sampleLibrary(),
                favoriteTrackIds = emptySet(),
                trackSignals = skippedSignals,
                playEvents = emptyList(),
                nowMs = now,
                timeZone = utc
            )
        )

        // 2. Offline-only: favourite track is NOT locally playable
        val goodSignals = mapOf(
            "local:1" to TrackSignal("local:1", plays = 8, rewardSum = 7.5, earlySkips = 0, replays = 2, lastPlayed = sixtyDaysAgo)
        )
        val unplayableLib = sampleLibrary().map {
            if (it.trackId == 1L) it.copy(isPlayableLocally = false) else it
        }
        assertNull(
            NotificationCandidateGenerator.selectBestP1Candidate(
                playableTracks = unplayableLib,
                favoriteTrackIds = setOf(1L),
                trackSignals = goodSignals,
                playEvents = emptyList(),
                nowMs = now,
                timeZone = utc
            )
        )

        // 3. Tiny library (< 5 playable tracks)
        assertNull(
            NotificationCandidateGenerator.selectBestP1Candidate(
                playableTracks = sampleLibrary(size = 3),
                favoriteTrackIds = setOf(1L),
                trackSignals = goodSignals,
                playEvents = emptyList(),
                nowMs = now,
                timeZone = utc
            )
        )

        // 4. Metadata-poor track (<unknown> title)
        val poorMetaLib = sampleLibrary().map {
            if (it.trackId == 1L) it.copy(title = "<unknown>") else it
        }
        assertNull(
            NotificationCandidateGenerator.selectBestP1Candidate(
                playableTracks = poorMetaLib,
                favoriteTrackIds = setOf(1L),
                trackSignals = goodSignals,
                playEvents = emptyList(),
                nowMs = now,
                timeZone = utc
            )
        )
    }

    @Test
    fun weeklyRecap_firesOnlyWhenSubstantialListeningExistsOnSundayEvening() {
        val sunday = sundayEveningUtc()

        // Substantial: 60 minutes across 5 distinct tracks in past 7 days
        val richEvents = (1..15).map { i ->
            MusicGalleryDatabase.PlayEventRow(
                trackId = (i % 5 + 1).toLong(),
                artist = "Artist ${i % 5 + 1}",
                durationMs = 4L * 60_000L, // 4 min each -> 60 min total
                playedAt = sunday - (i.toLong() * 3600_000L)
            )
        }
        val recap = NotificationCandidateGenerator.selectBestP1Candidate(
            playableTracks = sampleLibrary(),
            favoriteTrackIds = emptySet(),
            trackSignals = emptyMap(),
            playEvents = richEvents,
            nowMs = sunday,
            timeZone = utc
        )
        assertNotNull(recap)
        assertEquals(NotificationCategory.LISTENING_INSIGHTS, recap!!.category)
        assertTrue(recap.candidateKey.startsWith("weekly_recap:"))
        assertTrue(recap.message.contains("60 minutes"))
        assertTrue(recap.confidenceScore >= NotificationCoordinator.MIN_NOTIFICATION_SCORE)

        // Thin listening: only 12 minutes across 1 track -> null
        val thinEvents = listOf(
            MusicGalleryDatabase.PlayEventRow(trackId = 1L, artist = "Artist 1", durationMs = 12L * 60_000L, playedAt = sunday - 3600_000L)
        )
        assertNull(
            NotificationCandidateGenerator.selectBestP1Candidate(
                playableTracks = sampleLibrary(),
                favoriteTrackIds = emptySet(),
                trackSignals = emptyMap(),
                playEvents = thinEvents,
                nowMs = sunday,
                timeZone = utc
            )
        )
    }
}
