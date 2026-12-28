package com.prathyushin.musicgallery.data

import android.database.sqlite.SQLiteDatabase
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.recommendation.ondevice.ListeningEventCollector
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.ui.screens.OpenMusicQuickFilter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DynamicExploreEngineTest {

    private lateinit var db: SQLiteDatabase
    private lateinit var dao: RecoDao
    private lateinit var engine: RecommendationEngine

    @Before
    fun setUp() {
        db = SQLiteDatabase.create(null)
        dao = RecoDao(db).also { it.ensureSchema() }
        engine = RecommendationEngine(dao, Scorer(now = { 1_700_000_000_000L }))
    }

    @After
    fun tearDown() {
        runCatching { db.close() }
    }

    @Test
    fun regionalColdStartOrdering_adaptsToIndianStateAndGlobalRegions() {
        val kerala = DynamicExploreEngine.orderQuickFilters(
            profile = RegionalProfile(countryCode = "IN", regionName = "Kerala", systemLanguage = "en"),
            dayEpoch = 20_000L
        )
        assertEquals(OpenMusicQuickFilter.TRENDING, kerala[0])
        assertEquals(OpenMusicQuickFilter.MALAYALAM, kerala[1])
        assertEquals(OpenMusicQuickFilter.TAMIL, kerala[2])

        val tamilNadu = DynamicExploreEngine.orderQuickFilters(
            profile = RegionalProfile(countryCode = "IN", regionName = "Tamil Nadu", systemLanguage = "en"),
            dayEpoch = 20_000L
        )
        assertEquals(OpenMusicQuickFilter.TAMIL, tamilNadu[1])

        val karnataka = DynamicExploreEngine.orderQuickFilters(
            profile = RegionalProfile(countryCode = "IN", regionName = "Karnataka", systemLanguage = "en"),
            dayEpoch = 20_000L
        )
        assertEquals(OpenMusicQuickFilter.KANNADA, karnataka[1])

        val delhi = DynamicExploreEngine.orderQuickFilters(
            profile = RegionalProfile(countryCode = "IN", regionName = "Delhi", systemLanguage = "en"),
            dayEpoch = 20_000L
        )
        assertEquals(OpenMusicQuickFilter.HINDI, delhi[1])
        assertEquals(OpenMusicQuickFilter.PUNJABI, delhi[2])

        val us = DynamicExploreEngine.orderQuickFilters(
            profile = RegionalProfile(countryCode = "US", regionName = "California", systemLanguage = "en"),
            dayEpoch = 20_000L
        )
        assertEquals(OpenMusicQuickFilter.TRENDING, us[0])
        assertEquals(OpenMusicQuickFilter.ENGLISH, us[1])
    }

    @Test
    fun recoDaoTasteTakeover_overridesRegionalPriorOnceListeningAccumulates() {
        // User physically in Kerala, but listens heavily to Hindi Bollywood tracks
        val hindiTracks = listOf(
            Track(id = 1L, title = "Kesariya", artist = "Arijit Singh", album = "Brahmastra Hindi", durationMs = 240_000L),
            Track(id = 2L, title = "Chaleya", artist = "Arijit Singh", album = "Jawan Bollywood", durationMs = 205_000L),
            Track(id = 3L, title = "Tum Hi Ho", artist = "Arijit Singh", album = "Aashiqui 2 Hindi", durationMs = 260_000L),
            Track(id = 4L, title = "Raataan Lambiyan", artist = "Jubin Nautiyal", album = "Shershaah Hindi", durationMs = 230_000L),
            Track(id = 5L, title = "Apna Bana Le", artist = "Arijit Singh", album = "Bhediya Hindi", durationMs = 215_000L),
            Track(id = 6L, title = "Heeriye", artist = "Arijit Singh", album = "Heeriye Hindi", durationMs = 195_000L)
        )
        hindiTracks.forEach { t ->
            ListeningEventCollector.record(
                track = t,
                playedMs = t.durationMs,
                durationMs = t.durationMs,
                isCompleted = true,
                isEarlySkip = false,
                recoDao = dao,
                nowMs = 1_700_000_000_000L
            )
        }

        val ordered = DynamicExploreEngine.orderQuickFilters(
            profile = RegionalProfile(countryCode = "IN", regionName = "Kerala", systemLanguage = "en"),
            recoDao = dao,
            dayEpoch = 20_000L
        )
        assertEquals(OpenMusicQuickFilter.TRENDING, ordered[0])
        assertEquals("Learned Hindi taste should take #1 over day-1 Kerala prior", OpenMusicQuickFilter.HINDI, ordered[1])
    }

    @Test
    fun pinnedChipsStayImmediatelyAfterTrending_andPlaceholderIsDynamic() {
        val ordered = DynamicExploreEngine.orderQuickFilters(
            profile = RegionalProfile(countryCode = "IN", regionName = "Delhi", systemLanguage = "en"),
            pinned = setOf(OpenMusicQuickFilter.JAZZ),
            dayEpoch = 20_000L
        )
        assertEquals(OpenMusicQuickFilter.TRENDING, ordered[0])
        assertEquals(OpenMusicQuickFilter.JAZZ, ordered[1])

        val placeholder = DynamicExploreEngine.buildSearchPlaceholder(ordered)
        assertTrue(placeholder.contains("Jazz"))
        assertTrue(placeholder.contains("Hindi"))
        assertTrue(!placeholder.contains("Malayalam"))
    }

    @Test
    fun chartRegionOrderingAndLabels_matchIndiaTodayAndGlobalVibe() {
        assertEquals("India Today", PublicChartRegion.INDIA.label)
        assertEquals("Global Vibe", PublicChartRegion.GLOBAL.label)

        val inOrder = DynamicExploreEngine.orderChartRegions("IN")
        assertEquals(PublicChartRegion.INDIA, inOrder[0])
        assertEquals(PublicChartRegion.GLOBAL, inOrder[1])
        assertEquals(PublicChartRegion.FULL_SONGS, inOrder[2])

        val deOrder = DynamicExploreEngine.orderChartRegions("DE")
        assertEquals(PublicChartRegion.GLOBAL, deOrder[0])
        assertEquals(PublicChartRegion.FULL_SONGS, deOrder[1])
    }

    @Test
    fun velocityBadges_labelNumberOneClimbersAndNewEntries() {
        val today = listOf(
            PublicChartEntry(rank = 1, title = "Song A", artist = "Artist 1"),
            PublicChartEntry(rank = 2, title = "Song B", artist = "Artist 2"),
            PublicChartEntry(rank = 3, title = "Song C", artist = "Artist 3")
        )
        val yesterday = mapOf(
            DynamicExploreEngine.chartEntryKey(today[0]) to 1,
            DynamicExploreEngine.chartEntryKey(today[1]) to 6
            // Song C was not on yesterday's chart
        )
        val badges = DynamicExploreEngine.computeVelocityFromSnapshots(today, yesterday)
        assertEquals("#1 Today", badges[DynamicExploreEngine.chartEntryKey(today[0])])
        assertEquals("▲ +4", badges[DynamicExploreEngine.chartEntryKey(today[1])])
        assertEquals("New", badges[DynamicExploreEngine.chartEntryKey(today[2])])
    }

    @Test
    fun predictiveChartRanking_promotesTrackMatchingUserTasteToTop() {
        // Teach RecoDao yesterday that the user loves Sushin Shyam (Malayalam) via other songs
        val priorHits = listOf(
            Track(id = 91L, title = "Armadham", artist = "Sushin Shyam", album = "Aavesham Malayalam", durationMs = 220_000L),
            Track(id = 92L, title = "Galatta", artist = "Sushin Shyam", album = "Aavesham Malayalam", durationMs = 205_000L),
            Track(id = 93L, title = "Jaada", artist = "Sushin Shyam", album = "Aavesham Malayalam", durationMs = 215_000L),
            Track(id = 94L, title = "Kuthanthram", artist = "Sushin Shyam", album = "Manjummel Boys Malayalam", durationMs = 210_000L),
            Track(id = 95L, title = "Nebulakal", artist = "Sushin Shyam", album = "Manjummel Boys Malayalam", durationMs = 230_000L),
            Track(id = 96L, title = "Romancham Title", artist = "Sushin Shyam", album = "Romancham Malayalam", durationMs = 198_000L)
        )
        val yesterdayMs = 1_700_000_000_000L - 86_400_000L
        priorHits.forEachIndexed { idx, t ->
            ListeningEventCollector.record(
                track = t,
                playedMs = t.durationMs,
                durationMs = t.durationMs,
                isCompleted = true,
                isEarlySkip = false,
                recoDao = dao,
                hourOfDay = 20,
                nowMs = yesterdayMs + (idx * 60_000L)
            )
        }

        val entries = listOf(
            PublicChartEntry(rank = 1, title = "Random Pop Hit", artist = "Unknown Global Pop", album = "Pop 2026", durationMs = 190_000L),
            PublicChartEntry(rank = 2, title = "Generic Club Track", artist = "DJ Nobody", album = "Club Mix", durationMs = 200_000L),
            PublicChartEntry(rank = 3, title = "Illuminati", artist = "Sushin Shyam", album = "Aavesham Malayalam", durationMs = 212_000L)
        )

        val enriched = DynamicExploreEngine.enrichAndPredictChart(
            entries = entries,
            recommendationEngine = engine,
            prioritizePersonalFit = true,
            hourOfDay = 20,
            dayEpoch = 20_000L
        )
        assertEquals(3, enriched.size)
        assertEquals("Sushin Shyam", enriched.first().entry.artist)
        assertTrue(enriched.first().isHighVibeMatch)
        assertNotNull(enriched.first().vibeMatchLabel)
    }
}
