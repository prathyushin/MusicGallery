package com.prathyushin.musicgallery.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class UiDesignStyle(val label: String, val subtitle: String) {
    LIQUID_GLASS(
        label = "Liquid Glass",
        subtitle = "Music Gallery's signature spatial glass, vibrant mixes & tactile decks"
    ),
    BITCHORD_GLASS(
        label = "BitChord Glass",
        subtitle = "Apple Music-inspired warm charcoal, artwork-first player, live quality & output pills, quiet Listen Now"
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
    WAVEFORM("Waveform"),
    WAVY("Expressive Wave"),
    SMOOTH_BAR("Smooth Bar")
}

data class AppCustomization(
    val accentPreset: AccentPreset = AccentPreset.DYNAMIC,
    val cornerStyle: CornerStyle = CornerStyle.BALANCED,
    val playerCoverStyle: PlayerCoverStyle = PlayerCoverStyle.COVER_FLOW,
    val scrubberStyle: ScrubberStyle = ScrubberStyle.WAVEFORM,
    val showQuickPicks: Boolean = true,
    val showSmartMixes: Boolean = true,
    val showAlbumsRail: Boolean = true,
    val showRecentlyAdded: Boolean = true,
    val isLightMode: Boolean = false,
    val seasonalEffectsEnabled: Boolean = true,
    val experienceMode: ExperienceMode = ExperienceMode.FULL_STUDIO,
    val uiDesignStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS
)
