package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.UserRegion
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import com.prathyushin.musicgallery.ui.components.HomeGreetingConductor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FestivalCalendarEngineTest {

    @Test
    fun resolveActiveFestival_detectsChristmasGloballyAndInIndia() {
        val globalXmas = FestivalCalendarEngine.resolveActiveFestivalForDate(
            year = 2026, month = 12, day = 25, includeIndianFestivals = false
        )
        assertNotNull(globalXmas)
        assertEquals("christmas", globalXmas!!.id)
        assertEquals("Merry Christmas", globalXmas.greeting)
        assertTrue(globalXmas.discoveryQueries.any { it.contains("Carol of the Bells", ignoreCase = true) })
    }

    @Test
    fun resolveActiveFestival_detectsMajorIndianAndKeralaFestivals() {
        assertEquals(
            "onam",
            FestivalCalendarEngine.resolveActiveFestivalForDate(2026, 8, 26, includeIndianFestivals = true)?.id
        )
        assertEquals(
            "vishu",
            FestivalCalendarEngine.resolveActiveFestivalForDate(2026, 4, 14, includeIndianFestivals = true)?.id
        )
        assertEquals(
            "holi",
            FestivalCalendarEngine.resolveActiveFestivalForDate(2026, 3, 4, includeIndianFestivals = true)?.id
        )
        assertEquals(
            "diwali",
            FestivalCalendarEngine.resolveActiveFestivalForDate(2026, 11, 8, includeIndianFestivals = true)?.id
        )
        assertEquals(
            "eid_ul_fitr",
            FestivalCalendarEngine.resolveActiveFestivalForDate(2026, 3, 20, includeIndianFestivals = true)?.id
        )
        assertEquals(
            "world_music_day",
            FestivalCalendarEngine.resolveActiveFestivalForDate(2026, 6, 21, includeIndianFestivals = false)?.id
        )
        assertNull(
            FestivalCalendarEngine.resolveActiveFestivalForDate(2026, 12, 28, includeIndianFestivals = true)
        )
    }

    @Test
    fun shouldIncludeIndianFestivals_autoDetectsViaTimezoneOrLocale() {
        assertTrue(
            FestivalCalendarEngine.shouldIncludeIndianFestivals(
                region = UserRegion.GLOBAL,
                localeCountry = "US",
                timeZoneId = "Asia/Kolkata"
            )
        )
        assertTrue(
            FestivalCalendarEngine.shouldIncludeIndianFestivals(
                region = UserRegion.GLOBAL,
                localeCountry = "IN",
                timeZoneId = "UTC"
            )
        )
    }

    @Test
    fun matchLocalFestivalTracks_findsChristmasAndOnamSongs() {
        val library = listOf(
            Track(id = 1L, title = "Carol of the Bells", artist = "Lindsey Stirling", album = "Warmer in the Winter", durationMs = 190_000L, contentUri = "content://media/1", albumId = 1L),
            Track(id = 2L, title = "Thiruvonappulari", artist = "K. J. Yesudas", album = "Onam Hits", durationMs = 240_000L, contentUri = "content://media/2", albumId = 2L),
            Track(id = 3L, title = "Random Synth Beat", artist = "DJ Test", album = "Club", durationMs = 200_000L, contentUri = "content://media/3", albumId = 3L)
        )

        val xmasMatches = FestivalCalendarEngine.matchLocalFestivalTracks(library, FestivalCalendarEngine.CHRISTMAS)
        assertEquals(listOf(1L), xmasMatches.map { it.id })

        val onamMatches = FestivalCalendarEngine.matchLocalFestivalTracks(library, FestivalCalendarEngine.ONAM)
        assertEquals(listOf(2L), onamMatches.map { it.id })
    }

    @Test
    fun homeGreetingConductor_surfacesFestivalHeadlineAndFirstOpenGreeting() {
        val xmasFirstOpen = HomeGreetingConductor.resolveState(
            hourOfDay = 10,
            weatherCode = 0,
            userName = "Prathyush",
            activeSeason = ActiveSeason.CHRISTMAS,
            isFirstOpenToday = true,
            activeFestival = FestivalCalendarEngine.CHRISTMAS
        )
        assertEquals("Christmas glow", xmasFirstOpen.headline)
        assertEquals("Merry Christmas, Prathyush", xmasFirstOpen.firstOpenSubtext)

        val xmasRepeatOpen = HomeGreetingConductor.resolveState(
            hourOfDay = 18,
            weatherCode = 0,
            userName = "Prathyush",
            activeSeason = ActiveSeason.CHRISTMAS,
            isFirstOpenToday = false,
            activeFestival = FestivalCalendarEngine.CHRISTMAS
        )
        assertEquals("Christmas glow", xmasRepeatOpen.headline)
        assertNull(xmasRepeatOpen.firstOpenSubtext)
    }
}
