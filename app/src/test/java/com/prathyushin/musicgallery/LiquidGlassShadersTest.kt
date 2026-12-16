package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.GlassShaderPreset
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.ui.components.LiquidGlassShaderLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiquidGlassShadersTest {

    @Test
    fun allShaderPresets_provideValidAgslAndPreviewSwatches() {
        assertEquals(6, GlassShaderPreset.entries.size)
        assertNull(LiquidGlassShaderLibrary.agslSourceFor(GlassShaderPreset.LIQUID_AURA))

        GlassShaderPreset.entries.forEach { preset ->
            assertTrue(preset.label.isNotBlank())
            assertTrue(preset.subtitle.isNotBlank())
            assertTrue(preset.previewColors.size >= 3)
            if (preset != GlassShaderPreset.LIQUID_AURA) {
                val src = LiquidGlassShaderLibrary.agslSourceFor(preset)
                assertNotNull("AGSL source required for $preset", src)
                assertTrue(src!!.contains("uniform float2 resolution"))
                assertTrue(src.contains("uniform float time"))
                assertTrue(src.contains("uniform float energy"))
                assertTrue(src.contains("half4 main(float2 fragCoord)"))
            }
        }
    }

    @Test
    fun sessionStore_persistsSelectedGlassShaderPreset() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = SessionStore(ctx)
        val saved = AppCustomization(glassShaderPreset = GlassShaderPreset.PRISM_CAUSTICS)
        store.saveCustomization(saved)

        val restored = store.loadCustomization()
        assertEquals(GlassShaderPreset.PRISM_CAUSTICS, restored.glassShaderPreset)
    }

    @Test
    fun musicUserInterfaceStyleAndGlassIntensity_persistCleanly() {
        assertEquals("Music User Interface", UiDesignStyle.MUSIC_UI.label)
        val ctx = RuntimeEnvironment.getApplication()
        val store = SessionStore(ctx)
        store.saveCustomization(
            AppCustomization(
                uiDesignStyle = UiDesignStyle.MUSIC_UI,
                glassIntensity = 0.45f
            )
        )
        val restored = store.loadCustomization()
        assertEquals(UiDesignStyle.MUSIC_UI, restored.uiDesignStyle)
        assertEquals(0.45f, restored.glassIntensity, 0.01f)
    }
}