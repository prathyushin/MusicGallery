package com.prathyushin.musicgallery

import androidx.compose.ui.graphics.Color
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.BottomNavConfig
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.UiDesignStyle
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.labelForDestination
import com.prathyushin.musicgallery.ui.components.resolveNavigationDestinations
import com.prathyushin.musicgallery.ui.glassplayer.GlassPlayerTokens
import com.prathyushin.musicgallery.ui.glassplayer.deriveAlbumImmersionPalette
import com.prathyushin.musicgallery.ui.glassplayer.formatCollectionMetaLine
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

    @Test
    fun albumImmersionMetaLineFormatsMinutesAndHoursCleanly() {
        val shortAlbum = List(11) { i ->
            Track(
                id = i.toLong(),
                title = "Track $i",
                artist = "Artist",
                album = "Album",
                albumId = 1L,
                durationMs = 180_000L, // 3 min each -> 33 min
                contentUri = ""
            )
        }
        assertEquals("ALBUM · 11 SONGS · 33 MIN", formatCollectionMetaLine(shortAlbum))

        val longAlbum = List(31) { i ->
            Track(
                id = i.toLong(),
                title = "Live $i",
                artist = "Artist",
                album = "Live Album",
                albumId = 2L,
                durationMs = 180_000L, // 93 min -> 1 HR 33 MIN
                contentUri = ""
            )
        }
        assertEquals("ALBUM · 31 SONGS · 1 HR 33 MIN", formatCollectionMetaLine(longAlbum))
    }

    @Test
    fun albumImmersionPaletteAdaptsContrastForDarkAndLightCovers() {
        val darkCover = ArtworkPalette(
            primaryGlow = Color(0xFF1A1E24),
            secondaryGlow = Color(0xFF0E1014),
            accent = Color(0xFF6B8E78)
        )
        val darkTheme = deriveAlbumImmersionPalette(darkCover, Color(0xFFFA2D48))
        assertEquals(Color.White, darkTheme.primaryText)

        val brightPastelCover = ArtworkPalette(
            primaryGlow = Color(0xFFEAF2EC),
            secondaryGlow = Color(0xFFE6ECE7),
            accent = Color(0xFF5D7A68)
        )
        val brightTheme = deriveAlbumImmersionPalette(brightPastelCover, Color(0xFF5D7A68))
        assertTrue(brightTheme.canvasColor.alpha == 1f)
    }
}
