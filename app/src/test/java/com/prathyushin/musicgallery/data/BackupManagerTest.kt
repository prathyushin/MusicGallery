package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    @Test
    fun roundTripSerializationPreservesAllFieldsAndSpecialChars() {
        val original = BackupSnapshot(
            version = 1,
            exportedAtMs = 1_760_000_000_000L,
            userName = "Prathyush \"P\"",
            userRegion = UserRegion.INDIA_KERALA.name,
            seasonPreference = "MONSOON",
            liveWeatherEnabled = true,
            weatherCityId = "kochi",
            customization = AppCustomization(
                accentPreset = AccentPreset.SOLAR_AMBER,
                cornerStyle = CornerStyle.PILL,
                playerCoverStyle = PlayerCoverStyle.SPATIAL_GLASS,
                scrubberStyle = ScrubberStyle.MINIMAL_LINE,
                showQuickPicks = false,
                showSmartMixes = true,
                showAlbumsRail = true,
                showRecentlyAdded = false
            ),
            podcastFeeds = listOf("https://example.com/feed.xml"),
            favorites = listOf(FavoriteBackup(trackId = 101L, addedAt = 1_750_000_000_000L)),
            playlists = listOf(
                PlaylistBackup(
                    name = "Rainy Drive\nMix",
                    createdAt = 1_751_000_000_000L,
                    trackIds = listOf(101L, 202L, 303L)
                )
            ),
            trackOverrides = listOf(
                TrackOverrideBackup(
                    trackId = 101L,
                    title = "Malare (Acoustic)",
                    artist = "Vijay Yesudas",
                    album = "Premam",
                    year = 2015
                )
            ),
            playEvents = listOf(
                PlayEventBackup(
                    trackId = 101L,
                    artist = "Vijay Yesudas",
                    durationMs = 245_000L,
                    playedAt = 1_759_000_000_000L
                )
            )
        )

        val json = BackupManager.serializeToJson(original)
        val parsed = BackupManager.parseFromJson(json)

        assertEquals(original.userName, parsed.userName)
        assertEquals(original.userRegion, parsed.userRegion)
        assertEquals(original.seasonPreference, parsed.seasonPreference)
        assertTrue(parsed.liveWeatherEnabled)
        assertEquals(original.weatherCityId, parsed.weatherCityId)
        assertEquals(original.customization, parsed.customization)
        assertEquals(original.podcastFeeds, parsed.podcastFeeds)
        assertEquals(original.favorites, parsed.favorites)
        assertEquals(original.playlists, parsed.playlists)
        assertEquals(original.trackOverrides, parsed.trackOverrides)
        assertEquals(original.playEvents, parsed.playEvents)
    }
}
