package com.prathyushin.musicgallery

import androidx.compose.ui.graphics.Color
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.labelForDestination
import com.prathyushin.musicgallery.ui.components.resolveNavigationDestinations
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlassPlayerDesignTest {

    @Test
    fun glassPlayerStylePersistsInSessionStore() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = SessionStore(ctx)
        store.saveCustomization(AppCustomization(uiDesignStyle = UiDesignStyle.GLASS_PLAYER))

        val reloaded = SessionStore(ctx).loadCustomization()
        assertEquals(UiDesignStyle.GLASS_PLAYER, reloaded.uiDesignStyle)
        assertEquals("Glass_player", UiDesignStyle.GLASS_PLAYER.label)
    }

    @Test
    fun glassPlayerMeshPaletteProducesFourDistinctLuminousBlobs() {
        val palette = ArtworkPalette(
            primaryGlow = Color(0xFF3A1C71),
            secondaryGlow = Color(0xFF2B5876),
            accent = Color(0xFFFA2D48)
        )
        val mesh = GlassPlayerTokens.meshColorsFor(palette)
        assertEquals(4, mesh.size)
        assertTrue(mesh.all { it.alpha > 0.8f })
    }

    @Test
    fun glassPlayerNavigationRespectsPurePlayerAndAccessibleLabels() {
        val pureTabs = resolveNavigationDestinations(
            experienceMode = ExperienceMode.PURE_PLAYER,
            bottomNavConfig = BottomNavConfig(isCustomized = true)
        )
        assertEquals(
            listOf(AppDestination.HOME, AppDestination.LIBRARY, AppDestination.SEARCH),
            pureTabs
        )
        assertEquals("Explore", labelForDestination(AppDestination.DISCOVER, UiDesignStyle.GLASS_PLAYER))
        assertEquals("Home", labelForDestination(AppDestination.HOME, UiDesignStyle.GLASS_PLAYER))
    }
}
