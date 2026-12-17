package com.prathyushin.musicgallery.navigation

import com.prathyushin.musicgallery.data.ExperienceMode

enum class FeatureCategory(val label: String) {
    LISTENING("Listening"),
    LIBRARY("Your Library"),
    DISCOVERY("Discovery"),
    SOUND_STUDIO("Sound Studio"),
    PODCASTS("Podcasts"),
    NETWORK("Network & Multi-Room"),
    INSIGHTS("Insights"),
    PERSONALIZATION("Personalization")
}

data class FeatureDescriptor(
    val id: String,
    val category: FeatureCategory,
    val displayName: String,
    val description: String,
    val minExperienceMode: ExperienceMode,
    val keywords: List<String>,
    val accessibilityLabel: String
)

/**
 * Single-source-of-truth Feature Registry for Music Gallery.
 * Governs progressive disclosure across Pure Player, Audiophile, and Full Studio modes
 * and powers universal feature search across settings and hubs.
 */
object FeatureRegistry {

    val ALL_FEATURES: List<FeatureDescriptor> = listOf(
        FeatureDescriptor(
            id = "now_playing",
            category = FeatureCategory.LISTENING,
            displayName = "Now Playing",
            description = "Artwork, synced lyrics, queue, and playback controls",
            minExperienceMode = ExperienceMode.PURE_PLAYER,
            keywords = listOf("player", "lyrics", "queue", "play", "pause", "scrubber"),
            accessibilityLabel = "Open Now Playing screen"
        ),
        FeatureDescriptor(
            id = "local_library",
            category = FeatureCategory.LIBRARY,
            displayName = "Offline Library",
            description = "Tracks, albums, artists, folders, and playlists on your device",
            minExperienceMode = ExperienceMode.PURE_PLAYER,
            keywords = listOf("songs", "tracks", "albums", "artists", "playlists", "folders"),
            accessibilityLabel = "Browse offline music library"
        ),
        FeatureDescriptor(
            id = "universal_search",
            category = FeatureCategory.LIBRARY,
            displayName = "Multilingual Search",
            description = "Search tracks, albums, Indic script metadata, and app features",
            minExperienceMode = ExperienceMode.PURE_PLAYER,
            keywords = listOf("find", "search", "malayalam", "hindi", "tamil", "filter"),
            accessibilityLabel = "Open search"
        ),
        FeatureDescriptor(
            id = "equalizer_autoeq",
            category = FeatureCategory.SOUND_STUDIO,
            displayName = "Equalizer & AutoEq",
            description = "5-band EQ, per-headphone AutoEq curves, Bass Boost, and Crossfade",
            minExperienceMode = ExperienceMode.AUDIOPHILE,
            keywords = listOf("eq", "equalizer", "autoeq", "headphones", "iem", "bass", "crossfade"),
            accessibilityLabel = "Open Equalizer and AutoEq controls"
        ),
        FeatureDescriptor(
            id = "bit_perfect_dac",
            category = FeatureCategory.SOUND_STUDIO,
            displayName = "Bit-Perfect USB DAC",
            description = "Bypass Android resampler for connected USB-C DACs (Android 14+)",
            minExperienceMode = ExperienceMode.AUDIOPHILE,
            keywords = listOf("usb", "dac", "bit perfect", "lossless", "flac", "hi-res"),
            accessibilityLabel = "Configure Bit-Perfect USB DAC bypass"
        ),
        FeatureDescriptor(
            id = "spatial_haptics",
            category = FeatureCategory.SOUND_STUDIO,
            displayName = "Spatial Audio & Music Haptics",
            description = "Head-tracked spatial soundstage and Android 16 PWLE beat haptics",
            minExperienceMode = ExperienceMode.AUDIOPHILE,
            keywords = listOf("spatial", "head tracking", "haptics", "3d", "soundstage"),
            accessibilityLabel = "Open Spatial Audio and Music Haptics"
        ),
        FeatureDescriptor(
            id = "listening_stats",
            category = FeatureCategory.INSIGHTS,
            displayName = "Listening Insights & Wrap",
            description = "Listening time, top artists, acoustic moods, and yearly recap",
            minExperienceMode = ExperienceMode.AUDIOPHILE,
            keywords = listOf("stats", "statistics", "recap", "wrap", "history", "top"),
            accessibilityLabel = "View listening statistics and yearly wrap"
        ),
        FeatureDescriptor(
            id = "open_music",
            category = FeatureCategory.DISCOVERY,
            displayName = "Open Music & Cultural Archives",
            description = "Internet Archive, Jamendo, Radio Browser, National Jukebox, Wikipedia & IMSLP",
            minExperienceMode = ExperienceMode.FULL_STUDIO,
            keywords = listOf("discover", "radio", "archive", "jukebox", "imslp", "wikipedia", "open"),
            accessibilityLabel = "Explore Open Music and Cultural Archives"
        ),
        FeatureDescriptor(
            id = "podcast_studio",
            category = FeatureCategory.PODCASTS,
            displayName = "Podcast Studio",
            description = "RSS feeds, chapters, speed control, and offline episode progress",
            minExperienceMode = ExperienceMode.FULL_STUDIO,
            keywords = listOf("podcast", "rss", "episodes", "chapters", "audiobook"),
            accessibilityLabel = "Open Podcast Studio"
        ),
        FeatureDescriptor(
            id = "auracast_lan",
            category = FeatureCategory.NETWORK,
            displayName = "Auracast QR & LAN Mesh",
            description = "Bluetooth SIG BAU v1.0 QR sharing and local network multi-device sync",
            minExperienceMode = ExperienceMode.FULL_STUDIO,
            keywords = listOf("auracast", "qr", "broadcast", "lan", "mesh", "multi-room", "share"),
            accessibilityLabel = "Open Auracast and LAN Mesh sharing"
        ),
        FeatureDescriptor(
            id = "typography_studio",
            category = FeatureCategory.PERSONALIZATION,
            displayName = "Typography Studio",
            description = "Variable fonts (Roboto Flex, Manrope, Plus Jakarta Sans), Instrument Serif & tnum",
            minExperienceMode = ExperienceMode.PURE_PLAYER,
            keywords = listOf("font", "typography", "roboto flex", "manrope", "serif", "text"),
            accessibilityLabel = "Open Typography Studio"
        ),
        FeatureDescriptor(
            id = "design_lab",
            category = FeatureCategory.PERSONALIZATION,
            displayName = "Design Lab & UI Profiles",
            description = "Durable custom visual profiles, Liquid Glass shaders, and navigation layout",
            minExperienceMode = ExperienceMode.FULL_STUDIO,
            keywords = listOf("theme", "glass", "shader", "profile", "design lab", "layout", "navigation"),
            accessibilityLabel = "Open Design Lab and UI Profiles"
        )
    )

    private fun modeRank(mode: ExperienceMode): Int = when (mode) {
        ExperienceMode.PURE_PLAYER -> 0
        ExperienceMode.AUDIOPHILE -> 1
        ExperienceMode.FULL_STUDIO -> 2
    }

    fun featuresForMode(mode: ExperienceMode): List<FeatureDescriptor> {
        val rank = modeRank(mode)
        return ALL_FEATURES.filter { modeRank(it.minExperienceMode) <= rank }
    }

    fun searchFeatures(query: String, mode: ExperienceMode = ExperienceMode.FULL_STUDIO): List<FeatureDescriptor> {
        val q = query.trim().lowercase()
        val scoped = featuresForMode(mode)
        if (q.isBlank()) return scoped
        return scoped.filter { f ->
            f.displayName.lowercase().contains(q) ||
                f.description.lowercase().contains(q) ||
                f.category.label.lowercase().contains(q) ||
                f.keywords.any { it.contains(q) }
        }
    }
}
