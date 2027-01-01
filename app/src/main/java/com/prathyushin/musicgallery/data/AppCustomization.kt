package com.prathyushin.musicgallery.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.typography.TypographyConfig

enum class UiDesignStyle(val label: String, val subtitle: String) {
    LIQUID_GLASS(
        label = "Music Gallery Liquid",
        subtitle = "Music Gallery's signature spatial glass, vibrant mixes & tactile decks"
    ),
    GALLERY_STUDIO(
        label = "Music Gallery Studio",
        subtitle = "Warm charcoal, artwork-first player, live quality & output pills, quiet Listen Now"
    ),
    MUSIC_UI(
        label = "Music User Interface",
        subtitle = "Content-first two-layer hierarchy, quiet solid rows, concentric geometry & Liquid Glass strictly on floating controls"
    ),
    GLASS_PLAYER(
        label = "Glass_player",
        subtitle = "Pure OLED canvas, 4-blob album-art mesh player, hairline expanding scrubber, Speed Dial grid & gliding glass tab pill"
    )
}

enum class GlassShaderPreset(
    val label: String,
    val subtitle: String,
    val previewColors: List<Color>
) {
    LIQUID_AURA(
        label = "Liquid Aura",
        subtitle = "Classic artwork-tinted frosted glow",
        previewColors = listOf(Color(0xFF04141E), Color(0xFF3781FC), Color(0xFF64DBE8))
    ),
    AURORA_SILK(
        label = "Aurora Silk",
        subtitle = "Flowing iridescent silk waves",
        previewColors = listOf(Color(0xFF04141E), Color(0xFF22D3EE), Color(0xFF3781FC))
    ),
    PRISM_CAUSTICS(
        label = "Prism Caustics",
        subtitle = "Refractive underwater glass light",
        previewColors = listOf(Color(0xFF061B29), Color(0xFF64DBE8), Color(0xFF0EA5E9))
    ),
    NEBULA_MESH(
        label = "Nebula Mesh",
        subtitle = "Organic 4-point fluid mesh drift",
        previewColors = listOf(Color(0xFF081426), Color(0xFFA855F7), Color(0xFF3781FC))
    ),
    SONIC_RIPPLES(
        label = "Sonic Ripples",
        subtitle = "Audio-reactive liquid acoustic rings",
        previewColors = listOf(Color(0xFF04141E), Color(0xFF64DBE8), Color(0xFFFF6D04))
    ),
    OBSIDIAN_VELVET(
        label = "Obsidian Velvet",
        subtitle = "OLED-deep calm silk & subtle glass sheen",
        previewColors = listOf(Color(0xFF040A10), Color(0xFF102A3D), Color(0xFF3781FC))
    )
}

enum class ExperienceMode(val label: String, val shortLabel: String, val subtitle: String) {
    PURE_PLAYER(
        label = "Pure Player",
        shortLabel = "Pure",
        subtitle = "Clean, minimal music player — just your songs, albums & playlists"
    ),
    AUDIOPHILE(
        label = "Audiophile",
        shortLabel = "Audiophile",
        subtitle = "Sound tweaking, EQ, DSP, spatial audio & lossless library tools"
    ),
    FULL_STUDIO(
        label = "Full Studio",
        shortLabel = "Studio",
        subtitle = "All interactive features — Smart Mixes, Discover, Podcasts & Visual Labs"
    )
}

enum class AccentPreset(val label: String, val color: Color?) {
    DYNAMIC("Dynamic (From Artwork)", null),
    ELECTRIC_COBALT("Electric Cobalt", Color(0xFF3781FC)),
    TURQUOISE_SEA("Turquoise Sea", Color(0xFF64DBE8)),
    FLUSH_ORANGE("Flush Orange", Color(0xFFFF6D04)),
    SLATE_MIST("Slate Mist", Color(0xFF7394AC)),
    CRIMSON_ROSE("Crimson Rose", Color(0xFFFA2D48)),
    AURA_VIOLET("Aura Violet", Color(0xFFA855F7)),
    OCEAN_CYAN("Ocean Cyan", Color(0xFF22D3EE)),
    AMBER_GOLD("Amber Gold", Color(0xFFF6A623)),
    ELECTRIC_LIME("Electric Lime", Color(0xFFD7FF35))
}

enum class CornerStyle(val label: String, val cardRadius: Dp) {
    SHARP("Sharp", 14.dp),
    BALANCED("Balanced", 24.dp),
    PILL("Soft Pill", 32.dp)
}

enum class PlayerCoverStyle(val label: String) {
    COVER_FLOW("3D Cover-Flow"),
    SPATIAL_GLASS("Spatial Glass Carousel"),
    VINYL_DISC("Vinyl Spin"),
    CLASSIC("Classic Flat")
}

enum class ScrubberStyle(val label: String) {
    MATERIAL_3("Material 3"),
    WAVEFORM("Waveform"),
    WAVY("Expressive Wave"),
    SMOOTH_BAR("Smooth Bar")
}

enum class HomeSection(val label: String, val subtitle: String) {
    SMART_MIXES("Smart Mixes", "Curated daylists, weather & mood mixes"),
    TRENDING_ONLINE("Trending Online", "Popular full-length streaming picks with cover art"),
    QUICK_PICKS("Quick Picks", "Instant tracks ready to tap and play"),
    ALBUMS_RAIL("Albums Rail", "Horizontal showcase of your albums"),
    RECENTLY_ADDED("Recently Added", "Newest songs added to your library")
}

data class AppCustomization(
    val accentPreset: AccentPreset = AccentPreset.DYNAMIC,
    val cornerStyle: CornerStyle = CornerStyle.BALANCED,
    val playerCoverStyle: PlayerCoverStyle = PlayerCoverStyle.COVER_FLOW,
    val scrubberStyle: ScrubberStyle = ScrubberStyle.MATERIAL_3,
    val showQuickPicks: Boolean = true,
    val showSmartMixes: Boolean = true,
    val showAlbumsRail: Boolean = true,
    val showRecentlyAdded: Boolean = true,
    val showTrendingOnline: Boolean = true,
    val isLightMode: Boolean = false,
    val seasonalEffectsEnabled: Boolean = true,
    val experienceMode: ExperienceMode = ExperienceMode.FULL_STUDIO,
    val uiDesignStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
    val glassShaderPreset: GlassShaderPreset = GlassShaderPreset.AURORA_SILK,
    val glassIntensity: Float = 0.72f,
    val typographyConfig: TypographyConfig = TypographyConfig(),
    val bottomNavConfig: BottomNavConfig = BottomNavConfig(),
    val elasticOverscrollEnabled: Boolean = true,
    val showNeroBarcodeFooter: Boolean = true,
    val homeSectionOrder: List<HomeSection> = HomeSection.entries
) {
    fun normalizedHomeSectionOrder(): List<HomeSection> {
        val seen = LinkedHashSet<HomeSection>(HomeSection.entries.size)
        homeSectionOrder.forEach { seen.add(it) }
        HomeSection.entries.forEach { seen.add(it) }
        return seen.toList()
    }

    fun isSectionEnabled(section: HomeSection): Boolean = when (section) {
        HomeSection.SMART_MIXES -> showSmartMixes
        HomeSection.QUICK_PICKS -> showQuickPicks
        HomeSection.ALBUMS_RAIL -> showAlbumsRail
        HomeSection.TRENDING_ONLINE -> showTrendingOnline
        HomeSection.RECENTLY_ADDED -> showRecentlyAdded
    }

    fun withSectionEnabled(section: HomeSection, enabled: Boolean): AppCustomization = when (section) {
        HomeSection.SMART_MIXES -> copy(showSmartMixes = enabled)
        HomeSection.QUICK_PICKS -> copy(showQuickPicks = enabled)
        HomeSection.ALBUMS_RAIL -> copy(showAlbumsRail = enabled)
        HomeSection.TRENDING_ONLINE -> copy(showTrendingOnline = enabled)
        HomeSection.RECENTLY_ADDED -> copy(showRecentlyAdded = enabled)
    }

    fun moveHomeSection(fromIndex: Int, toIndex: Int): AppCustomization {
        val list = normalizedHomeSectionOrder().toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return this
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        return copy(homeSectionOrder = list)
    }
}
