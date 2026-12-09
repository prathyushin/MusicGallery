package com.prathyushin.musicgallery.radio

enum class RadioEngineMode(
    val label: String,
    val subtitle: String,
    val acousticWeight: Float,
    val metadataWeight: Float,
    val discoveryBoost: Float
) {
    BALANCED(
        label = "Balanced Blend",
        subtitle = "55% acoustic fingerprint · 45% artist, album & history",
        acousticWeight = 0.55f,
        metadataWeight = 0.45f,
        discoveryBoost = 0.05f
    ),
    ACOUSTIC_TWIN(
        label = "Sonic Twin",
        subtitle = "80% soundwave & energy match · cross-artist soundalikes",
        acousticWeight = 0.80f,
        metadataWeight = 0.20f,
        discoveryBoost = 0.10f
    ),
    ARTIST_DEEP_DIVE(
        label = "Artist & Era Focus",
        subtitle = "Prioritizes same artist, album & familiar favorites",
        acousticWeight = 0.30f,
        metadataWeight = 0.70f,
        discoveryBoost = 0.0f
    ),
    DISCOVERY_EXPLORER(
        label = "Deep Discovery",
        subtitle = "Surfaces unplayed & underplayed gems with matching vibe",
        acousticWeight = 0.55f,
        metadataWeight = 0.25f,
        discoveryBoost = 0.28f
    )
}

data class AlgorithmConfig(
    val radioMode: RadioEngineMode = RadioEngineMode.BALANCED,
    val artistDiversityWindow: Int = 5,
    val autoQueueSimilar: Boolean = true,
    val skipLearningEnabled: Boolean = true,
    val smoothEnergyTransitions: Boolean = true
)
