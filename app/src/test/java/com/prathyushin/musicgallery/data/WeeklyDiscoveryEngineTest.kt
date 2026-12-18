package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WeeklyDiscoveryEngineTest {

    private fun dayMillis(year: Int, month1Based: Int, day: Int, hour: Int = 10): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleTrack(id: Long, artist: String) = Track(
        id = id,
        title = "Track $id",
        artist = artist,
        album = "Album $id",
        durationMs = 210_000L,
        artworkUri = null,
        contentUri = "content://media/external/audio/media/$id",
        albumId = id,
        dateAdded = 1_700_000_000L
    )

    @Test
    fun `weekly discovery drop is deterministic per week and enforces artist diversity`() {
        val tracks = (1L..24L).map { id -> sampleTrack(id, artist = "Artist ${(id % 8) + 1}") }
        val monday = dayMillis(2026, 12, 14, 9)
        val wednesday = dayMillis(2026, 12, 16, 9)
        val sunday = dayMillis(2026, 12, 20, 9)

        val dropMon1 = WeeklyDiscoveryEngine.buildWeeklyDiscoveryDrop(tracks, emptyList(), emptySet(), nowMs = monday)
        val dropMon2 = WeeklyDiscoveryEngine.buildWeeklyDiscoveryDrop(tracks, emptyList(), emptySet(), nowMs = monday)
        val dropWed = WeeklyDiscoveryEngine.buildWeeklyDiscoveryDrop(tracks, emptyList(), emptySet(), nowMs = wednesday)
        val dropSun = WeeklyDiscoveryEngine.buildWeeklyDiscoveryDrop(tracks, emptyList(), emptySet(), nowMs = sunday)

        assertNotNull(dropMon1)
        assertNotNull(dropMon2)
        assertEquals("Fresh today", dropMon1!!.refreshCountdown)
        assertEquals("Refreshes in 5d", dropWed!!.refreshCountdown)
        assertEquals("Refreshes tomorrow", dropSun!!.refreshCountdown)
        assertEquals(dropMon1.tracks.map { it.id }, dropMon2!!.tracks.map { it.id })

        val maxPerArtist = dropMon1.tracks.groupingBy { it.artist }.eachCount().values.maxOrNull() ?: 0
        assertTrue(maxPerArtist <= 2)
    }
}
