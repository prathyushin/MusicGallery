package com.prathyushin.musicgallery.recommendation.testing.personas

import com.prathyushin.musicgallery.recommendation.ondevice.Mood
import com.prathyushin.musicgallery.recommendation.ondevice.Weather
import kotlin.random.Random

/**
 * Five-dimensional reusable synthetic listener persona model (Spec Section 4).
 * Composes musical identity, listening behaviour, context, temporal preference evolution,
 * and connectivity/availability without hardcoding one-off special cases.
 */
data class MusicalIdentity(
    val languageWeights: Map<String, Double> = mapOf("ml" to 0.4, "en" to 0.3, "hi" to 0.2, "ta" to 0.1),
    val preferredGenres: Set<String> = emptySet(),
    val preferredTraditions: Set<String> = emptySet(),
    val favoriteArtists: Set<String> = emptySet(),
    val targetEnergyRange: ClosedFloatingPointRange<Float> = 0.2f..0.8f,
    val preferredInstruments: Set<String> = emptySet()
)

data class ListeningBehaviour(
    val totalSimulatedPlays: Int = 80,
    val earlySkipRate: Double = 0.10,
    val replayRate: Double = 0.10,
    val meanCompletion: Float = 0.85f,
    val discoveryRate: Double = 0.20,
    val repeatPoolSize: Int? = null,
    val seededOnly: Boolean = false,
    val accidentalInterruptionRate: Double = 0.0,
    val contradictoryRate: Double = 0.0
)

data class ListeningContextProfile(
    val activeHours: IntRange = 8..22,
    val preferredMood: Mood? = null,
    val weather: Weather = Weather.CLEAR,
    val midSessionMoodSwitchTo: Mood? = null,
    val weekendEnergyBoost: Float = 0.0f
)

data class PreferenceEvolutionPhase(
    val startDay: Int,
    val endDay: Int,
    val languageWeights: Map<String, Double>? = null,
    val preferredGenres: Set<String>? = null,
    val preferredTraditions: Set<String>? = null,
    val targetEnergyRange: ClosedFloatingPointRange<Float>? = null,
    val mood: Mood? = null,
    val inactive: Boolean = false
)

data class PreferenceEvolution(
    val totalDays: Int = 60,
    val phases: List<PreferenceEvolutionPhase> = emptyList()
)

data class ConnectivityProfile(
    val offlineOnly: Boolean = false,
    val onlineMix: Double = 0.20,
    val unavailableCatalogs: Set<String> = emptySet(),
    val cachedRemoteCount: Int = 10,
    val disconnectMidSession: Boolean = false
)

enum class PersonaCategory {
    ORIGINAL_12,
    MUSICAL_IDENTITY,
    BEHAVIOURAL,
    ADVERSARIAL,
    GENERATED
}

data class PersonaDefinition(
    val id: String,
    val name: String,
    val category: PersonaCategory,
    val seed: Long,
    val identity: MusicalIdentity = MusicalIdentity(),
    val behaviour: ListeningBehaviour = ListeningBehaviour(),
    val context: ListeningContextProfile = ListeningContextProfile(),
    val evolution: PreferenceEvolution = PreferenceEvolution(),
    val connectivity: ConnectivityProfile = ConnectivityProfile(),
    val catalogSize: Int = 300,
    val metadataPoor: Boolean = false
)

/**
 * Curated registry of the 12 original personas plus expanded musical identity,
 * behavioural, and adversarial personas (Spec Sections 2 & 3).
 */
object PersonaRegistry {

    val coldStartNewcomer = PersonaDefinition(
        id = "cold_start_newcomer",
        name = "Cold-start newcomer",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1001L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 0)
    )

    val malayalamFilmSongFan = PersonaDefinition(
        id = "malayalam_film_fan",
        name = "Malayalam film-song fan",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1002L,
        identity = MusicalIdentity(
            languageWeights = mapOf("ml" to 0.90, "ta" to 0.05, "hi" to 0.05),
            preferredGenres = setOf("film", "melody", "indie"),
            targetEnergyRange = 0.35f..0.75f
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 80, earlySkipRate = 0.08, meanCompletion = 0.90f)
    )

    val carnaticHindustaniListener = PersonaDefinition(
        id = "carnatic_hindustani_listener",
        name = "Carnatic / Hindustani listener",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1003L,
        identity = MusicalIdentity(
            languageWeights = mapOf("ml" to 0.35, "ta" to 0.35, "hi" to 0.30),
            preferredGenres = setOf("classical", "instrumental"),
            preferredTraditions = setOf("carnatic", "hindustani"),
            targetEnergyRange = 0.10f..0.35f
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 70, earlySkipRate = 0.05, meanCompletion = 0.92f)
    )

    val nightOwl = PersonaDefinition(
        id = "night_owl",
        name = "Night owl",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1004L,
        identity = MusicalIdentity(
            languageWeights = mapOf("en" to 0.50, "ml" to 0.50),
            preferredGenres = setOf("ambient", "lofi", "acoustic"),
            targetEnergyRange = 0.10f..0.32f
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 65, meanCompletion = 0.88f),
        context = ListeningContextProfile(activeHours = 23..23)
    )

    val gymUser = PersonaDefinition(
        id = "gym_user",
        name = "Gym user",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1005L,
        identity = MusicalIdentity(
            languageWeights = mapOf("en" to 0.50, "hi" to 0.30, "ta" to 0.20),
            preferredGenres = setOf("electronic", "hiphop", "rock"),
            targetEnergyRange = 0.78f..0.98f
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 75, meanCompletion = 0.85f),
        context = ListeningContextProfile(activeHours = 6..8, preferredMood = Mood.WORKOUT)
    )

    val skipper = PersonaDefinition(
        id = "skipper",
        name = "Skipper",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1006L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 90, earlySkipRate = 0.70, meanCompletion = 0.30f)
    )

    val repeatLover = PersonaDefinition(
        id = "repeat_lover",
        name = "Repeat lover",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1007L,
        behaviour = ListeningBehaviour(
            totalSimulatedPlays = 60,
            earlySkipRate = 0.02,
            replayRate = 0.65,
            meanCompletion = 0.95f,
            repeatPoolSize = 5
        )
    )

    val multilingualMixer = PersonaDefinition(
        id = "multilingual_mixer",
        name = "Multilingual mixer",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1008L,
        identity = MusicalIdentity(
            languageWeights = mapOf("ml" to 0.25, "hi" to 0.25, "ta" to 0.25, "en" to 0.25),
            targetEnergyRange = 0.30f..0.75f
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 80, meanCompletion = 0.85f)
    )

    val rainMoodUser = PersonaDefinition(
        id = "rain_mood_user",
        name = "Rain-mood user",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1009L,
        identity = MusicalIdentity(
            languageWeights = mapOf("ml" to 0.60, "en" to 0.40),
            preferredGenres = setOf("acoustic", "ambient", "melody"),
            targetEnergyRange = 0.12f..0.38f
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 60, meanCompletion = 0.90f),
        context = ListeningContextProfile(activeHours = 16..20, weather = Weather.RAIN, preferredMood = Mood.CALM)
    )

    val importedPlaylistUser = PersonaDefinition(
        id = "imported_playlist_user",
        name = "Imported-playlist user",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1010L,
        identity = MusicalIdentity(
            languageWeights = mapOf("ml" to 0.80, "en" to 0.20),
            preferredGenres = setOf("indie", "film")
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 25, seededOnly = true)
    )

    val offlineOnly = PersonaDefinition(
        id = "offline_only",
        name = "Offline-only",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1011L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 50, meanCompletion = 0.85f),
        connectivity = ConnectivityProfile(offlineOnly = true, onlineMix = 0.0, cachedRemoteCount = 8)
    )

    val moodSwitcher = PersonaDefinition(
        id = "mood_switcher",
        name = "Mood switcher",
        category = PersonaCategory.ORIGINAL_12,
        seed = 1012L,
        identity = MusicalIdentity(targetEnergyRange = 0.15f..0.35f),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 50, meanCompletion = 0.88f),
        context = ListeningContextProfile(
            activeHours = 18..20,
            preferredMood = Mood.CALM,
            midSessionMoodSwitchTo = Mood.WORKOUT
        )
    )

    // Expanded & Adversarial Personas (Section 3)
    val tasteDrifterClassicalToElectronic = PersonaDefinition(
        id = "taste_drifter_classical_to_electronic",
        name = "Classical to Electronic Drifter",
        category = PersonaCategory.MUSICAL_IDENTITY,
        seed = 2001L,
        identity = MusicalIdentity(
            languageWeights = mapOf("en" to 0.5, "ml" to 0.5),
            preferredGenres = setOf("classical", "instrumental"),
            preferredTraditions = setOf("carnatic"),
            targetEnergyRange = 0.12f..0.35f
        ),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 120, meanCompletion = 0.90f),
        evolution = PreferenceEvolution(
            totalDays = 60,
            phases = listOf(
                PreferenceEvolutionPhase(
                    startDay = 1,
                    endDay = 30,
                    preferredGenres = setOf("classical", "instrumental"),
                    preferredTraditions = setOf("carnatic"),
                    targetEnergyRange = 0.12f..0.35f,
                    mood = Mood.CALM
                ),
                PreferenceEvolutionPhase(
                    startDay = 31,
                    endDay = 60,
                    preferredGenres = setOf("electronic", "upbeat"),
                    preferredTraditions = emptySet(),
                    targetEnergyRange = 0.75f..0.95f,
                    mood = Mood.WORKOUT
                )
            )
        )
    )

    val temporalFourPhaseListener = PersonaDefinition(
        id = "temporal_four_phase",
        name = "40-day Calm-Upbeat-Workout-Calm Listener",
        category = PersonaCategory.BEHAVIOURAL,
        seed = 2002L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 120, meanCompletion = 0.88f),
        evolution = PreferenceEvolution(
            totalDays = 40,
            phases = listOf(
                PreferenceEvolutionPhase(1, 10, preferredGenres = setOf("acoustic", "ambient"), targetEnergyRange = 0.15f..0.30f, mood = Mood.CALM),
                PreferenceEvolutionPhase(11, 20, preferredGenres = setOf("indie", "pop"), targetEnergyRange = 0.55f..0.75f, mood = Mood.UPBEAT),
                PreferenceEvolutionPhase(21, 30, preferredGenres = setOf("electronic", "rock"), targetEnergyRange = 0.80f..0.95f, mood = Mood.WORKOUT),
                PreferenceEvolutionPhase(31, 40, preferredGenres = setOf("acoustic", "ambient"), targetEnergyRange = 0.15f..0.30f, mood = Mood.CALM)
            )
        )
    )

    val comebackListener = PersonaDefinition(
        id = "comeback_listener",
        name = "Comeback listener (60 inactive days)",
        category = PersonaCategory.BEHAVIOURAL,
        seed = 2003L,
        identity = MusicalIdentity(languageWeights = mapOf("ml" to 0.85, "en" to 0.15)),
        behaviour = ListeningBehaviour(totalSimulatedPlays = 60, meanCompletion = 0.90f),
        evolution = PreferenceEvolution(
            totalDays = 90,
            phases = listOf(
                PreferenceEvolutionPhase(1, 25),
                PreferenceEvolutionPhase(26, 85, inactive = true),
                PreferenceEvolutionPhase(86, 90)
            )
        )
    )

    val oneHitListener = PersonaDefinition(
        id = "one_hit_listener",
        name = "One-hit listener",
        category = PersonaCategory.ADVERSARIAL,
        seed = 3001L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 40, replayRate = 0.95, repeatPoolSize = 1)
    )

    val tinyLibraryListener = PersonaDefinition(
        id = "tiny_library_listener",
        name = "Tiny-library listener (3 tracks)",
        category = PersonaCategory.ADVERSARIAL,
        seed = 3002L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 12, meanCompletion = 0.90f),
        catalogSize = 3
    )

    val metadataPoorListener = PersonaDefinition(
        id = "metadata_poor_listener",
        name = "Metadata-poor listener",
        category = PersonaCategory.ADVERSARIAL,
        seed = 3003L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 40, meanCompletion = 0.80f),
        metadataPoor = true
    )

    val contradictoryListener = PersonaDefinition(
        id = "contradictory_listener",
        name = "Contradictory listener",
        category = PersonaCategory.ADVERSARIAL,
        seed = 3004L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 70, contradictoryRate = 0.50)
    )

    val disconnectedListener = PersonaDefinition(
        id = "disconnected_listener",
        name = "Disconnected listener",
        category = PersonaCategory.ADVERSARIAL,
        seed = 3005L,
        behaviour = ListeningBehaviour(totalSimulatedPlays = 50, meanCompletion = 0.85f),
        connectivity = ConnectivityProfile(offlineOnly = false, disconnectMidSession = true, cachedRemoteCount = 6)
    )

    val originalTwelve: List<PersonaDefinition> = listOf(
        coldStartNewcomer,
        malayalamFilmSongFan,
        carnaticHindustaniListener,
        nightOwl,
        gymUser,
        skipper,
        repeatLover,
        multilingualMixer,
        rainMoodUser,
        importedPlaylistUser,
        offlineOnly,
        moodSwitcher
    )

    val allCurated: List<PersonaDefinition> = originalTwelve + listOf(
        tasteDrifterClassicalToElectronic,
        temporalFourPhaseListener,
        comebackListener,
        oneHitListener,
        tinyLibraryListener,
        metadataPoorListener,
        contradictoryListener,
        disconnectedListener
    )

    fun byId(id: String): PersonaDefinition? = allCurated.firstOrNull { it.id == id }
}

/**
 * Generates unseen synthetic personas for generalization testing (Spec Section 18).
 */
object PersonaFactory {
    private val languages = listOf("ml", "hi", "ta", "en", "te", "kn")
    private val genres = listOf("film", "indie", "classical", "electronic", "acoustic", "ambient", "jazz", "rock")
    private val traditions = listOf("carnatic", "hindustani", "folk", "western")

    fun generateRandomPersona(seed: Long): PersonaDefinition {
        val rng = Random(seed)
        val primaryLang = languages[rng.nextInt(languages.size)]
        val secondaryLang = languages[rng.nextInt(languages.size)]
        val langWeights = linkedMapOf(primaryLang to 0.70, secondaryLang to 0.30)
        val lowE = (rng.nextFloat() * 0.5f).coerceIn(0.05f, 0.55f)
        val highE = (lowE + 0.25f + rng.nextFloat() * 0.2f).coerceAtMost(0.98f)
        val genrePick = genres.shuffled(rng).take(2).toSet()
        val tradPick = if (rng.nextBoolean()) setOf(traditions[rng.nextInt(traditions.size)]) else emptySet()
        return PersonaDefinition(
            id = "gen_persona_$seed",
            name = "Generated Persona #$seed",
            category = PersonaCategory.GENERATED,
            seed = seed,
            identity = MusicalIdentity(
                languageWeights = langWeights,
                preferredGenres = genrePick,
                preferredTraditions = tradPick,
                targetEnergyRange = lowE..highE
            ),
            behaviour = ListeningBehaviour(
                totalSimulatedPlays = rng.nextInt(25, 110),
                earlySkipRate = rng.nextDouble(0.05, 0.45),
                replayRate = rng.nextDouble(0.05, 0.30),
                meanCompletion = rng.nextDouble(0.55, 0.95).toFloat()
            ),
            context = ListeningContextProfile(
                activeHours = rng.nextInt(6, 21)..23,
                weather = Weather.entries[rng.nextInt(Weather.entries.size)]
            ),
            connectivity = ConnectivityProfile(
                offlineOnly = rng.nextDouble() < 0.15,
                onlineMix = rng.nextDouble(0.10, 0.70)
            )
        )
    }
}
