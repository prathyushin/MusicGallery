package com.prathyushin.musicgallery.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AccentPreset(val label: String, val color: Color?) {
    DYNAMIC("Dynamic (From Artwork)", null),
    ELECTRIC_LIME("Electric Lime", Color(0xFFD7FF35)),
    CRIMSON_ROSE("Crimson Rose", Color(0xFFDF3B4B)),
    AURA_VIOLET("Aura Violet", Color(0xFFB44CFF)),
    OCEAN_CYAN("Ocean Cyan", Color(0xFF22D3EE)),
    AMBER_GOLD("Amber Gold", Color(0xFFF6A623))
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
    val showRecentlyAdded: Boolean = true
)
