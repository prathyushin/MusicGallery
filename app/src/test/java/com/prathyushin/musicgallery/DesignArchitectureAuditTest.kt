package com.prathyushin.musicgallery

import androidx.compose.ui.text.font.FontFamily
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.DesignerPlaygroundEngine
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.ExtendedScrubberStyle
import com.prathyushin.musicgallery.data.GlassLabConfig
import com.prathyushin.musicgallery.data.ScrubberStyle
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.SurfaceThemeMode
import com.prathyushin.musicgallery.data.TactileDeckSkin
import com.prathyushin.musicgallery.data.TypographyAndLyricConfig
import com.prathyushin.musicgallery.data.TypographyTheme
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.data.UiProfilePreset
import com.prathyushin.musicgallery.navigation.FeatureRegistry
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.labelForDestination
import com.prathyushin.musicgallery.ui.components.resolveNavigationDestinations
import com.prathyushin.musicgallery.ui.typography.FontVariationPresets
import com.prathyushin.musicgallery.ui.typography.InterfaceWeightPreset
import com.prathyushin.musicgallery.ui.typography.TypographyConfig
import com.prathyushin.musicgallery.ui.typography.TypographyFamilyChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DesignArchitectureAuditTest {

    @Test
    fun displayWeightStepsPreserveDistinctHierarchy() {
        val config = TypographyConfig(displayWeight = 620)
        val normal = FontVariationPresets.resolvedDisplayWeight(config, stepOffset = -160)
        val medium = FontVariationPresets.resolvedDisplayWeight(config, stepOffset = -80)
        val semiBold = FontVariationPresets.resolvedDisplayWeight(config, stepOffset = 0)
        val bold = FontVariationPresets.resolvedDisplayWeight(config, stepOffset = 80)

        assertTrue(normal < medium)
        assertTrue(medium < semiBold)
        assertTrue(semiBold < bold)
        assertEquals(460, normal)
        assertEquals(540, medium)
        assertEquals(620, semiBold)
        assertEquals(700, bold)
    }

    @Test
    fun designLabTypographyNeverUsesCursiveAndMapsToUnifiedTypographyConfig() {
        TypographyTheme.entries.forEach { theme ->
            assertNotEquals(FontFamily.Cursive, theme.fontFamily())
        }

        val expressive = TypographyAndLyricConfig(
            theme = TypographyTheme.ROUNDED_EXPRESSIVE,
            weightScale = 1.1f
        ).toTypographyConfig()
        assertEquals(TypographyFamilyChoice.PLUS_JAKARTA_SANS, expressive.primaryFamily)
        assertTrue(expressive.tabularNumerals)

        val editorial = TypographyAndLyricConfig(
            theme = TypographyTheme.EDITORIAL_SERIF,
            weightScale = 0.95f
        ).toTypographyConfig()
        assertEquals(TypographyFamilyChoice.MANROPE, editorial.primaryFamily)
        assertTrue(editorial.editorialSerifEnabled)
    }

    @Test
    fun applyingUiProfileUpdatesLiveAppCustomization() {
        val base = AppCustomization(isLightMode = false, scrubberStyle = ScrubberStyle.WAVEFORM)
        val daylight = DesignerPlaygroundEngine.BUILT_IN_PROFILES.first { it.id == "daylight_dap" }
        val updated = daylight.applyToCustomization(base, hourOfDay = 12)

        assertTrue(updated.isLightMode)
        assertEquals(ScrubberStyle.SMOOTH_BAR, updated.scrubberStyle)
        assertEquals(TypographyFamilyChoice.ROBOTO_FLEX, updated.typographyConfig.primaryFamily)
        assertTrue(updated.glassIntensity in 0.25f..1.0f)
    }

    @Test
    fun customProfilesAndNavConfigPersistAcrossSessionStoreReloads() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = SessionStore(ctx)

        val custom = UiProfilePreset(
            id = "custom_audit_1",
            name = "Late Night Studio",
            deckSkin = TactileDeckSkin.IRIDESCENT_CD_MINIDISC,
            surfaceMode = SurfaceThemeMode.PITCH_BLACK_OLED,
            typography = TypographyAndLyricConfig(
                theme = TypographyTheme.EDITORIAL_SERIF,
                weightScale = 1.05f
            ),
            glassLab = GlassLabConfig(
                refractionStrength = 0.8f,
                backdropBlurDp = 26f,
                specularSheen = 0.6f,
                borderLuminance = 0.5f,
                motionSpeed = 0.9f
            ),
            scrubber = ExtendedScrubberStyle.WAVY
        )
        store.saveCustomProfiles(listOf(custom))
        store.saveActiveProfileId(custom.id)

        val customNav = BottomNavConfig(
            destinations = listOf(AppDestination.HOME, AppDestination.LIBRARY, AppDestination.STATS, AppDestination.SEARCH),
            iconOnly = true
        )
        store.saveCustomization(
            AppCustomization(
                typographyConfig = TypographyConfig(interfaceWeightOffset = InterfaceWeightPreset.STRONG.weightOffset),
                bottomNavConfig = customNav
            )
        )

        val reloadedStore = SessionStore(ctx)
        val loadedProfiles = reloadedStore.loadCustomProfiles()
        assertEquals(1, loadedProfiles.size)
        assertEquals("custom_audit_1", loadedProfiles.first().id)
        assertEquals("Late Night Studio", loadedProfiles.first().name)
        assertEquals(TypographyTheme.EDITORIAL_SERIF, loadedProfiles.first().typography.theme)
        assertEquals("custom_audit_1", reloadedStore.loadActiveProfileId())

        val loadedCustomization = reloadedStore.loadCustomization()
        assertEquals(InterfaceWeightPreset.STRONG.weightOffset, loadedCustomization.typographyConfig.interfaceWeightOffset)
        assertTrue(loadedCustomization.bottomNavConfig.iconOnly)
        assertEquals(customNav.destinations, loadedCustomization.bottomNavConfig.destinations)
    }

    @Test
    fun navigationPolicyRespectsPurePlayerAcrossAllDesignStyles() {
        val customFourTab = BottomNavConfig(
            destinations = listOf(
                AppDestination.HOME,
                AppDestination.LIBRARY,
                AppDestination.DISCOVER,
                AppDestination.STATS,
                AppDestination.SEARCH
            )
        )
        val pureResolved = resolveNavigationDestinations(ExperienceMode.PURE_PLAYER, customFourTab)
        assertEquals(
            listOf(AppDestination.HOME, AppDestination.LIBRARY, AppDestination.SEARCH),
            pureResolved
        )

        val audiophileResolved = resolveNavigationDestinations(ExperienceMode.AUDIOPHILE, customFourTab)
        assertFalse(AppDestination.DISCOVER in audiophileResolved)
        assertTrue(AppDestination.STATS in audiophileResolved)

        assertEquals("Browse", labelForDestination(AppDestination.DISCOVER, UiDesignStyle.MUSIC_UI))
        assertEquals("Explore", labelForDestination(AppDestination.DISCOVER, UiDesignStyle.LIQUID_GLASS))
    }

    @Test
    fun featureRegistryScopesByExperienceModeAndSupportsSearch() {
        val pureIds = FeatureRegistry.featuresForMode(ExperienceMode.PURE_PLAYER).map { it.id }
        assertTrue("now_playing" in pureIds)
        assertTrue("typography_studio" in pureIds)
        assertFalse("equalizer_autoeq" in pureIds)
        assertFalse("design_lab" in pureIds)

        val audiophileIds = FeatureRegistry.featuresForMode(ExperienceMode.AUDIOPHILE).map { it.id }
        assertTrue("equalizer_autoeq" in audiophileIds)
        assertTrue("bit_perfect_dac" in audiophileIds)
        assertFalse("podcast_studio" in audiophileIds)

        val dacMatches = FeatureRegistry.searchFeatures("usb dac", ExperienceMode.AUDIOPHILE)
        assertEquals(1, dacMatches.size)
        assertEquals("bit_perfect_dac", dacMatches.first().id)

        val hiddenInPure = FeatureRegistry.searchFeatures("usb dac", ExperienceMode.PURE_PLAYER)
        assertTrue(hiddenInPure.isEmpty())
    }
}
