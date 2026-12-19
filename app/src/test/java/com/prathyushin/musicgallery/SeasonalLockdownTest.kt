package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.UserRegion
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import com.prathyushin.musicgallery.ui.components.SeasonPreference
import com.prathyushin.musicgallery.ui.components.buildSeasonalGreeting
import com.prathyushin.musicgallery.ui.components.isDaytimeHour
import com.prathyushin.musicgallery.ui.components.resolveActiveSeason
import com.prathyushin.musicgallery.ui.components.resolveTimeOfDayGreeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonalLockdownTest {

    @Test
    fun manualSeasonOverridesAreBlockedAndAlwaysMatchAuto() {
        val autoGlobal = resolveActiveSeason(
            preference = SeasonPreference.AUTO,
            region = UserRegion.GLOBAL,
            liveWeatherSeason = ActiveSeason.WINTER
        )
        assertEquals(ActiveSeason.WINTER, autoGlobal)

        val blockedOverrides = listOf(
            SeasonPreference.CHRISTMAS,
            SeasonPreference.SUMMER,
            SeasonPreference.SPRING,
            SeasonPreference.AUTUMN,
            SeasonPreference.MONSOON,
            SeasonPreference.ONAM,
            SeasonPreference.VISHU,
            SeasonPreference.FESTIVE
        )
        blockedOverrides.forEach { manual ->
            assertEquals(
                "Manual override $manual must be locked to live/auto season",
                autoGlobal,
                resolveActiveSeason(manual, UserRegion.GLOBAL, ActiveSeason.WINTER)
            )
        }
    }

    @Test
    fun offPreferenceTurnsAtmosphereOff() {
        assertEquals(
            ActiveSeason.NONE,
            resolveActiveSeason(
                preference = SeasonPreference.OFF,
                region = UserRegion.INDIA_KERALA,
                liveWeatherSeason = ActiveSeason.SUMMER
            )
        )
    }

    @Test
    fun daytimeSunOnlyVisibleDuringDayAndHiddenAtNight() {
        assertTrue(isDaytimeHour(6))
        assertTrue(isDaytimeHour(12))
        assertTrue(isDaytimeHour(18))

        assertFalse(isDaytimeHour(19))
        assertFalse("Sun must be gone at 9:00 PM", isDaytimeHour(21))
        assertFalse(isDaytimeHour(0))
        assertFalse(isDaytimeHour(5))
    }

    @Test
    fun greetingCoversMorningAfternoonEveningAndGoodNight() {
        assertEquals("GOOD MORNING", resolveTimeOfDayGreeting(5))
        assertEquals("GOOD MORNING", resolveTimeOfDayGreeting(11))
        assertEquals("GOOD AFTERNOON", resolveTimeOfDayGreeting(12))
        assertEquals("GOOD AFTERNOON", resolveTimeOfDayGreeting(16))
        assertEquals("GOOD EVENING", resolveTimeOfDayGreeting(17))
        assertEquals("GOOD EVENING", resolveTimeOfDayGreeting(20))
        assertEquals("GOOD NIGHT", resolveTimeOfDayGreeting(21))
        assertEquals("GOOD NIGHT", resolveTimeOfDayGreeting(0))
        assertEquals("GOOD NIGHT", resolveTimeOfDayGreeting(4))

        assertEquals(
            "GOOD NIGHT · SUMMER",
            buildSeasonalGreeting(ActiveSeason.SUMMER, userName = "", hourOfDay = 21)
        )
    }
}
