package com.prathyushin.musicgallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGreetingConductorTest {

    @Test
    fun resolvePoeticVibeHeadline_coversAllTimePeriodsWithoutGoodNight() {
        assertEquals("Early light", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 6))
        assertEquals("Morning light", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 10))
        assertEquals("Midday flow", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 13))
        assertEquals("Golden hour", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 17))
        assertEquals("Evening unwind", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 20))
        assertEquals("Late night", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 23))
        assertEquals("Late night", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 2))
    }

    @Test
    fun resolvePoeticVibeHeadline_reactsToAtmosphericWeatherOnly() {
        assertEquals("Rainy evening", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 18, weatherCode = 61))
        assertEquals("Rainy night", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 22, weatherCode = 65))
        assertEquals("Stormy skies", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 15, weatherCode = 95))
        assertEquals("Misty morning", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 7, weatherCode = 45))
        // Clear sky does NOT override poetic time-of-day cue
        assertEquals("Golden hour", HomeGreetingConductor.resolvePoeticVibeHeadline(hourOfDay = 17, weatherCode = 0))
    }

    @Test
    fun resolveState_showsWarmGreetingOnFirstOpenAndHidesOnRepeatOpens() {
        val firstOpen = HomeGreetingConductor.resolveState(
            hourOfDay = 22,
            weatherCode = 0,
            userName = "Prathyush",
            activeSeason = ActiveSeason.NONE,
            isFirstOpenToday = true
        )
        assertEquals("Late night", firstOpen.headline)
        assertEquals("Quiet night, Prathyush", firstOpen.firstOpenSubtext)
        assertTrue(firstOpen.isFirstOpenToday)
        assertFalse(firstOpen.firstOpenSubtext!!.contains("Good night", ignoreCase = true))

        val repeatOpen = HomeGreetingConductor.resolveState(
            hourOfDay = 22,
            weatherCode = 0,
            userName = "Prathyush",
            activeSeason = ActiveSeason.NONE,
            isFirstOpenToday = false
        )
        assertEquals("Late night", repeatOpen.headline)
        assertNull(repeatOpen.firstOpenSubtext)
        assertFalse(repeatOpen.isFirstOpenToday)
    }

    @Test
    fun resolveFirstOpenSubtext_usesNaturalFestivalCaseOnSpecialDays() {
        assertEquals(
            "Happy Onam, Prathyush",
            HomeGreetingConductor.resolveFirstOpenSubtext(
                hourOfDay = 9,
                userName = "Prathyush",
                activeSeason = ActiveSeason.ONAM
            )
        )
        assertEquals(
            "Merry Christmas",
            HomeGreetingConductor.resolveFirstOpenSubtext(
                hourOfDay = 10,
                userName = "",
                activeSeason = ActiveSeason.CHRISTMAS
            )
        )
    }
}
