package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LibraryHygieneAndStreaksTest {

    private fun track(
        id: Long,
        title: String,
        artist: String,
        durationMs: Long = 200_000L,
        filePath: String = "/Music/$id.mp3"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        albumId = 1L,
        durationMs = durationMs,
        contentUri = "content://media/external/audio/media/$id",
        artworkUri = null,
        trackNumber = 1,
        year = 2025,
        dateAdded = 1000L,
        folderName = "Music",
        folderPath = "/Music",
        filePath = filePath
    )

    @Test
    fun findDuplicateTracksGroupsMatchingTitleArtistAndDurationBucket() {
        val t1 = track(1L, "Midnight Rain", "Luna", 200_000L, "/Music/a.mp3")
        val t2 = track(2L, "  midnight rain ", "LUNA", 201_000L, "/Downloads/a.mp3")
        val t3 = track(3L, "Sunrise", "Luna", 180_000L, "/Music/b.mp3")

        val groups = LibraryHygiene.findDuplicateTracks(listOf(t1, t2, t3))
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().tracks.size)
        assertEquals("Midnight Rain", groups.first().title)
    }

    @Test
    fun formatM3u8OutputsValidExtendedPlaylist() {
        val t1 = track(1L, "Echoes", "Pink Floyd", 195_000L, "/Music/echoes.flac")
        val m3u = LibraryHygiene.formatM3u8("Favorites", listOf(t1))

        assertTrue(m3u.startsWith("#EXTM3U\n"))
        assertTrue(m3u.contains("#PLAYLIST:Favorites\n"))
        assertTrue(m3u.contains("#EXTINF:195,Pink Floyd - Echoes\n"))
        assertTrue(m3u.contains("/Music/echoes.flac\n"))
    }

    @Test
    fun computeStreaksAndBadgesTracksMultiDayStreaksAndMilestones() {
        val baseCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 9)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val day0 = baseCal.timeInMillis
        val day1 = day0 - 86_400_000L
        val day2 = day0 - 2 * 86_400_000L

        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Artist A", 180_000L, day2),
            MusicGalleryDatabase.PlayEventRow(2L, "Artist B", 180_000L, day1),
            MusicGalleryDatabase.PlayEventRow(3L, "Artist C", 180_000L, day0)
        )

        val result = RecapEngine.computeStreaksAndBadges(events, nowMs = day0)
        assertEquals(3, result.currentStreakDays)
        assertEquals(3, result.longestStreakDays)
        assertEquals(3, result.totalPlays)
        assertTrue(result.badges.first { it.id == "first_play" }.unlocked)
        assertTrue(result.badges.first { it.id == "streak_3" }.unlocked)
        assertFalse(result.badges.first { it.id == "century" }.unlocked)
    }
}
