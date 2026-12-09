package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.IndexedTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Calendar

class RecapEngineTest {

    private fun ts(year: Int, month: Int, day: Int, hour: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun track(id: Long, title: String, artist: String, album: String) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 180_000L
    )

    @Test
    fun buildsMonthlyRecapWithTopTracksArtistsAndActiveDays() {
        val t1 = track(1L, "Song One", "Artist A", "Album X")
        val t2 = track(2L, "Song Two", "Artist B", "Album Y")
        val tracksById = mapOf(1L to t1, 2L to t2)

        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 180_000L, ts(2026, 12, 1, 22)),
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 180_000L, ts(2026, 12, 2, 22)),
            MusicGalleryDatabase.PlayEventRow(2L, "Artist B", 120_000L, ts(2026, 12, 2, 23))
        )

        val recap = RecapEngine.buildMonthlyRecap(2026, 12, events, tracksById)
        assertEquals(8L, recap.minutesPlayed)
        assertEquals(3, recap.tracksPlayed)
        assertEquals(2, recap.uniqueArtists)
        assertEquals(2, recap.activeDays)
        assertEquals("Song One", recap.topTracks.first().track.title)
        assertEquals("Artist A", recap.topArtists.first().artist)
        assertEquals("Album X", recap.topAlbums.first().album)
    }

    @Test
    fun buildsYearlyWrapWithStreakPeakMonthAndAcousticProfile() {
        val t1 = track(1L, "Midnight Drive", "Artist A", "Night Album")
        val t2 = track(2L, "Morning Sun", "Artist B", "Day Album")
        val tracksById = mapOf(1L to t1, 2L to t2)
        val indexed = listOf(
            IndexedTrack(10L, "k1", 1L, 180_000L, "artist a", "night album", -11f, 0.72f, 1000L),
            IndexedTrack(11L, "k2", 2L, 180_000L, "artist b", "day album", -15f, 0.40f, 1000L)
        )

        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 240_000L, ts(2026, 11, 5, 23)),
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 240_000L, ts(2026, 12, 1, 23)),
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 240_000L, ts(2026, 12, 2, 23)),
            MusicGalleryDatabase.PlayEventRow(2L, "Artist B", 180_000L, ts(2026, 12, 3, 9))
        )

        val wrap = RecapEngine.buildYearlyWrap(2026, "Pratyush", events, tracksById, indexed)
        assertEquals(15L, wrap.minutesPlayed)
        assertEquals(3, wrap.longestStreakDays)
        assertEquals("11 PM – 12 AM", wrap.peakHourLabel)
        assertNotNull(wrap.avgEnergyProxy)
        assertNotNull(wrap.avgRmsDb)
        assertEquals(12, wrap.monthlyMinutes.size)
        assertEquals("Artist A", wrap.topArtists.first().artist)
    }
}
