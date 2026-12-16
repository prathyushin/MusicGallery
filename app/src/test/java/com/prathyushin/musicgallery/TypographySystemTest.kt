package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.ui.typography.TypographyConfig
import com.prathyushin.musicgallery.ui.typography.TypographyFamilyChoice
import com.prathyushin.musicgallery.ui.typography.buildMaterialTypography
import com.prathyushin.musicgallery.ui.typography.buildMusicGalleryTypeTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TypographySystemTest {

    @Test
    fun typographyTokens_enforceFourRolesAndTabularNumerals() {
        val config = TypographyConfig(
            primaryFamily = TypographyFamilyChoice.ROBOTO_FLEX,
            editorialSerifEnabled = true,
            displayWeight = 640,
            displayWidth = 108f,
            displayGrade = 15f,
            tabularNumerals = true
        )
        val tokens = buildMusicGalleryTypeTokens(config)
        assertEquals("tnum", tokens.timerDisplay.fontFeatureSettings)
        assertEquals("tnum", tokens.timerCompact.fontFeatureSettings)
        assertEquals("tnum", tokens.audioSpecValue.fontFeatureSettings)

        val noTnumTokens = buildMusicGalleryTypeTokens(config.copy(tabularNumerals = false))
        assertNull(noTnumTokens.timerDisplay.fontFeatureSettings)

        // Material typography builds cleanly for every family choice
        TypographyFamilyChoice.entries.forEach { family ->
            val matType = buildMaterialTypography(config.copy(primaryFamily = family))
            assertTrue(matType.displaySmall.fontSize.value >= 32f)
        }
    }

    @Test
    fun typographyConfig_clampsVariableAxesAndPersistsInSessionStore() {
        val raw = TypographyConfig(
            primaryFamily = TypographyFamilyChoice.PLUS_JAKARTA_SANS,
            editorialSerifEnabled = false,
            displayWeight = 999,
            displayWidth = 200f,
            displayGrade = -500f,
            tabularNumerals = true
        )
        assertEquals(800, raw.safeDisplayWeight)
        assertEquals(125f, raw.safeDisplayWidth, 0.01f)
        assertEquals(-100f, raw.safeDisplayGrade, 0.01f)

        val ctx = RuntimeEnvironment.getApplication()
        val store = SessionStore(ctx)
        val saved = AppCustomization(
            typographyConfig = TypographyConfig(
                primaryFamily = TypographyFamilyChoice.MANROPE,
                editorialSerifEnabled = true,
                displayWeight = 700,
                displayWidth = 110f,
                displayGrade = 20f,
                tabularNumerals = true
            )
        )
        store.saveCustomization(saved)
        val restored = store.loadCustomization()
        assertEquals(TypographyFamilyChoice.MANROPE, restored.typographyConfig.primaryFamily)
        assertEquals(700, restored.typographyConfig.displayWeight)
        assertEquals(110f, restored.typographyConfig.displayWidth, 0.01f)
        assertEquals(20f, restored.typographyConfig.displayGrade, 0.01f)
        assertTrue(restored.typographyConfig.editorialSerifEnabled)
        assertTrue(restored.typographyConfig.tabularNumerals)
    }
}
