package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.ScrubberStyle
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.ShuffleMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DaylistAndSmartFeaturesTest {

    private fun track(id: Long, artist: String, title: String = "Track $id") = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album $id",
        albumId = id,
        durationMs = 210_000L,
        contentUri = "content://media/external/audio/media/$id",
        artworkUri = null,
        trackNumber = 1,
        year = 2025,
        dateAdded = 1000L,
        folderName = "Music",
        folderPath = "/Music",
        filePath = "/Music/$id.mp3"
    )

    private fun indexed(id: Long, artist: String, energy: Float) = IndexedTrack(
        id = id,
        contentKey = "ck-$id",
        mediaStoreId = id,
        durationMs = 210_000L,
        artistNorm = artist.lowercase(),
        albumNorm = "album",
        energyProxy = energy,
        rmsDb = -12f,
        analyzedAt = 1000L,
        modelVersion = 1
    )

    @Test
    fun buildDaylistMixAdaptsTitleAndCountdownToTimeOfDay() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 11) // Friday
            set(Calendar.HOUR_OF_DAY, 22)  // Late Night
            set(Calendar.MINUTE, 0)
        }
        val tracks = listOf(
            track(1L, "Artist Calm", "Soft Rain"),
            track(2L, "Artist Loud", "Club Drop")
        )
        val idx = mapOf(
            1L to indexed(1L, "Artist Calm", 0.32f),
            2L to indexed(2L, "Artist Loud", 0.92f)
        )
        val events = listOf(
            MusicGalleryDatabase.PlayEventRow(1L, "Artist Calm", 210_000L, cal.timeInMillis)
        )

        val daylist = VibeRecommendationEngine.buildDaylistMix(
            tracks = tracks,
            playEvents = events,
            indexedByMediaId = idx,
            nowMs = cal.timeInMillis
        )

        assertTrue(daylist.title.contains("Friday"))
        assertTrue(daylist.title.contains("Late Night"))
        assertTrue(daylist.refreshCountdown.startsWith("Refreshes in "))
        assertEquals(1L, daylist.tracks.first().id)
    }

    @Test
    fun expressiveWaveScrubberAndThreeStateShuffleExist() {
        assertEquals(3, ScrubberStyle.entries.size)
        assertTrue(ScrubberStyle.WAVY in ScrubberStyle.entries)
        assertEquals(listOf(ShuffleMode.OFF, ShuffleMode.SHUFFLE, ShuffleMode.SMART_SHUFFLE), ShuffleMode.entries)
    }
}
