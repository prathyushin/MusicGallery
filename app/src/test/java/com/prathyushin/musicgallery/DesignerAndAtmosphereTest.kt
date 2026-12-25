package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.DesignerPlaygroundEngine
import com.prathyushin.musicgallery.data.HomeOrderEngine
import com.prathyushin.musicgallery.data.HomeShelfId
import com.prathyushin.musicgallery.data.ModularNowPlayingConfig
import com.prathyushin.musicgallery.data.NowPlayingBlock
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.BreezeMote
import com.prathyushin.musicgallery.ui.components.CircadianPhase
import com.prathyushin.musicgallery.ui.components.FestivalAtmosphere
import com.prathyushin.musicgallery.ui.components.GlassDroplet
import com.prathyushin.musicgallery.ui.components.LivingAtmosphereEngine
import com.prathyushin.musicgallery.ui.components.WeatherPhysicsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignerAndAtmosphereTest {

    // ── Living Atmosphere Tests ──────────────────────────────────────────────

    @Test
    fun circadianPhaseAndDawnDewEvaporationAreAccurate() {
        assertEquals(CircadianPhase.DAWN_MIST, LivingAtmosphereEngine.resolveCircadianPhase(6, 0))
        assertEquals(CircadianPhase.DAYLIGHT, LivingAtmosphereEngine.resolveCircadianPhase(12, 30))
        assertEquals(CircadianPhase.GOLDEN_HOUR, LivingAtmosphereEngine.resolveCircadianPhase(17, 45))
        assertEquals(CircadianPhase.BLUE_HOUR_FIREFLIES, LivingAtmosphereEngine.resolveCircadianPhase(23, 15))

        val earlyDew = LivingAtmosphereEngine.computeDawnDewIntensity(5, 30)
        val lateDew = LivingAtmosphereEngine.computeDawnDewIntensity(7, 15)
        assertEquals(1.0f, earlyDew, 0.01f)
        assertTrue(lateDew in 0.05f..0.25f)
        assertEquals(0f, LivingAtmosphereEngine.computeDawnDewIntensity(10, 0), 0.001f)
    }

    @Test
    fun weatherPhysicsMapsConditionsMergesDropletsAndAppliesSwipeGust() {
        assertEquals(WeatherPhysicsMode.SHEET_LIGHTNING, LivingAtmosphereEngine.resolveWeatherPhysics(95, 28f, 10f))
        assertEquals(WeatherPhysicsMode.MONSOON_DROPLETS, LivingAtmosphereEngine.resolveWeatherPhysics(63, 25f, 12f))
        assertEquals(WeatherPhysicsMode.SUMMER_HEAT_HAZE, LivingAtmosphereEngine.resolveWeatherPhysics(0, 36f, 5f))
        assertEquals(WeatherPhysicsMode.BREEZY_MOTES, LivingAtmosphereEngine.resolveWeatherPhysics(1, 24f, 24f))

        // Two close droplets merge into a larger single droplet
        val closePair = listOf(
            GlassDroplet(id = 1, x = 0.50f, y = 0.40f, radius = 0.02f),
            GlassDroplet(id = 2, x = 0.51f, y = 0.40f, radius = 0.02f)
        )
        val stepped = LivingAtmosphereEngine.stepDroplets(closePair, gravityX = 0.2f, gravityY = 0.8f, dtSec = 0.05f)
        assertEquals(1, stepped.size)
        assertTrue(stepped.first().radius > 0.022f)

        // Swipe gust accelerates breezy motes
        val motes = listOf(BreezeMote(0.2f, 0.5f, vx = 0.1f, size = 3f, phase = 0f))
        val gusted = LivingAtmosphereEngine.applySwipeGust(motes, gustVelocityX = 1.0f)
        assertTrue(gusted.first().vx > motes.first().vx)
    }

    @Test
    fun lunarAstronomyAndRegionalFestivalsResolveProperly() {
        assertTrue(LivingAtmosphereEngine.isEclipseDate(2026, 8, 12))
        assertFalse(LivingAtmosphereEngine.isEclipseDate(2026, 6, 15))

        val lunar = LivingAtmosphereEngine.computeLunarPhase(1_786_500_000_000L)
        assertTrue(lunar.illumination in 0f..1f)

        assertEquals(FestivalAtmosphere.CHRISTMAS_FESTIVE_GLOW, LivingAtmosphereEngine.resolveFestivalAtmosphere(12, 25))
        assertEquals(FestivalAtmosphere.NYE_BOKEH_FIREWORKS, LivingAtmosphereEngine.resolveFestivalAtmosphere(12, 31))
        assertEquals(FestivalAtmosphere.HOLI_SPRING_BLOOM, LivingAtmosphereEngine.resolveFestivalAtmosphere(3, 18))
        assertEquals(FestivalAtmosphere.ONAM_POOKKALAM, LivingAtmosphereEngine.resolveFestivalAtmosphere(9, 2))
        assertEquals(FestivalAtmosphere.DIWALI_KARTHIKA_DEEPAM, LivingAtmosphereEngine.resolveFestivalAtmosphere(11, 1))
        assertEquals(
            FestivalAtmosphere.ANNIVERSARY_PRISMS,
            LivingAtmosphereEngine.resolveFestivalAtmosphere(6, 10, isAnniversaryOrMilestone = true)
        )
    }

    // ── Designer Playground Tests ────────────────────────────────────────────

    @Test
    fun modularNowPlayingReordersBlocksAndProtectsArtworkVisibility() {
        val base = ModularNowPlayingConfig()
        val moved = base.moveBlock(2, -1) // Move SCRUBBER above TRACK_INFO
        assertEquals(NowPlayingBlock.SCRUBBER, moved.blockOrder[1])

        val toggledArt = moved.toggleVisibility(NowPlayingBlock.ARTWORK)
        assertFalse(NowPlayingBlock.ARTWORK in toggledArt.hiddenBlocks)

        val toggledActions = moved.toggleVisibility(NowPlayingBlock.QUICK_ACTIONS)
        assertTrue(NowPlayingBlock.QUICK_ACTIONS in toggledActions.hiddenBlocks)
    }

    @Test
    fun adaptiveHomeShelvesReorderByRoutineAndRespectLockToggle() {
        val morning = HomeOrderEngine.resolveShelfOrder(hourOfDay = 8, locked = false)
        assertEquals(HomeShelfId.PODCAST_STUDIO, morning.first())

        val evening = HomeOrderEngine.resolveShelfOrder(hourOfDay = 18, locked = false)
        assertEquals(HomeShelfId.WORKOUT_MIXES, evening.first())

        val lateNight = HomeOrderEngine.resolveShelfOrder(hourOfDay = 23, locked = false)
        assertEquals(HomeShelfId.LATE_NIGHT_AMBIENT, lateNight.first())

        val locked = HomeOrderEngine.resolveShelfOrder(hourOfDay = 23, locked = true)
        assertEquals(HomeOrderEngine.DEFAULT_ORDER, locked)
    }

    @Test
    fun bottomNavEnforcesMinThreeAndUiProfilesAutoMatchBluetoothAndTime() {
        var nav = BottomNavConfig()
        nav = nav.toggleDestination(AppDestination.STATS)
        assertEquals(3, nav.destinations.size)
        // Cannot drop below 3 destinations
        nav = nav.toggleDestination(AppDestination.SEARCH)
        assertEquals(3, nav.destinations.size)

        val carProfile = DesignerPlaygroundEngine.resolveAutoProfile(
            hourOfDay = 14,
            connectedBluetoothDevice = "Honda Car Audio"
        )
        assertNotNull(carProfile)
        assertEquals("night_drive_oled", carProfile?.id)

        val json = DesignerPlaygroundEngine.serializeProfileJson(carProfile!!)
        assertTrue(json.contains("\"name\":\"Night Drive OLED\""))
        assertTrue(json.contains("\"surfaceMode\":\"PITCH_BLACK_OLED\""))
    }
}
