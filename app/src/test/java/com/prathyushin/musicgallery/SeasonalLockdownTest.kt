package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.UserRegion
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import com.prathyushin.musicgallery.ui.components.SeasonPreference
import com.prathyushin.musicgallery.ui.components.resolveActiveSeason
import org.junit.Assert.assertEquals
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
}
