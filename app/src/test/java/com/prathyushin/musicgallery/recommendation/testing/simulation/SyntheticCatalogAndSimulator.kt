package com.prathyushin.musicgallery.recommendation.testing.simulation

import android.database.sqlite.SQLiteDatabase
import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.Context
import com.prathyushin.musicgallery.recommendation.ondevice.PlayEvent
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import com.prathyushin.musicgallery.recommendation.ondevice.slotOf
import com.prathyushin.musicgallery.recommendation.testing.personas.PersonaDefinition
import com.prathyushin.musicgallery.recommendation.testing.personas.PreferenceEvolutionPhase
import kotlin.random.Random

/**
 * Rich synthetic track fixture with full metadata (Spec Section 5.1).
 * Uses purely synthetic fixtures — zero real network calls or external services.
 */
data class SyntheticTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val language: String?,
    val secondaryLanguage: String? = null,
    val genre: String,
    val subgenre: String = "",
    val tradition: String? = null,
    val era: String = "2020s",
    val releaseYear: Int = 2022,
    val energy: Float,
    val valence: Float = 0.5f,
    val acousticness: Float = 0.5f,
    val tempoBpm: Int = 110,
    val durationMs: Long = 210_000L,
    val instrumentation: Set<String> = emptySet(),
    val moodTags: Set<String> = emptySet(),
    val source: Source = Source.LOCAL,
    val catalogId: String = "local",
    val isCached: Boolean = source == Source.LOCAL,
    val isAvailable: Boolean = true
) {
    fun toCandidate(): Candidate = Candidate(
        id = id,
        artist = artist,
        album = album,
        language = language,
        tradition = tradition,
        energy = energy,
        source = source,
        catalogId = catalogId,
        isCached = isCached
    )
}

data class SimulatedHistoryEvent(
    val dayIndex: Int,
    val timestampMs: Long,
    val track: SyntheticTrack,
    val event: PlayEvent,
    val reward: Double
)

/**
 * Deterministic synthetic music universe generator (Spec Section 5).
 */
object CatalogGenerator {
    const val CATALOG_VERSION = "synth-catalog-v1"

    private val languages = listOf("ml", "hi", "ta", "en")
    private val genres = listOf("film", "melody", "indie", "classical", "instrumental", "ambient", "lofi", "acoustic", "electronic", "rock", "hiphop", "jazz")
    private val ccCatalogs = listOf("audius", "jamendo", "archive", "ccmixter", "openverse")
    private val indicTitles = listOf("മഴത്തുള്ളി", "கடல் அலை", "बरसात की शाम", "Monsoon Drift", "Nilavinte Neela")

    fun generate(
        size: Int = 300,
        seed: Long = 42L,
        cachedRemoteCount: Int = 10,
        unavailableCatalogs: Set<String> = emptySet(),
        metadataPoor: Boolean = false
    ): List<SyntheticTrack> {
        if (size <= 0) return emptyList()
        val rng = Random(seed)
        val out = ArrayList<SyntheticTrack>(size)
        var cachedAssigned = 0

        for (i in 0 until size) {
            val lang = if (metadataPoor && i % 3 == 0) null else languages[i % languages.size]
            val genre = genres[i % genres.size]
            val tradition = when {
                metadataPoor && i % 2 == 0 -> null
                genre == "classical" && (lang == "ml" || lang == "ta") -> "carnatic"
                genre == "classical" && lang == "hi" -> "hindustani"
                genre == "instrumental" && i % 2 == 0 -> "carnatic"
                else -> null
            }
            val energy = when (genre) {
                "classical", "ambient", "lofi", "acoustic", "instrumental" -> 0.12f + rng.nextFloat() * 0.25f
                "electronic", "rock", "hiphop" -> 0.75f + rng.nextFloat() * 0.22f
                else -> 0.35f + rng.nextFloat() * 0.40f
            }.coerceIn(0.05f, 0.98f)

            val (src, catId) = when {
                size <= 5 -> Source.LOCAL to "local"
                i % 10 < 6 -> Source.LOCAL to "local"
                i % 10 < 8 -> Source.LISTENBRAINZ to "listenbrainz"
                else -> Source.CC to ccCatalogs[i % ccCatalogs.size]
            }
            val cached = src == Source.LOCAL || (cachedAssigned < cachedRemoteCount && src != Source.LOCAL).also {
                if (it) cachedAssigned++
            }
            val available = catId !in unavailableCatalogs
            val artistBucket = (i / 3) % 45
            val artist = if (metadataPoor && i % 4 == 0) "" else "Artist_${lang ?: "unk"}_$artistBucket"
            val title = if (i % 7 == 0) "${indicTitles[i % indicTitles.size]} #$i" else "Track_$genre#$i"
            val durationMs = if (tradition != null) 420_000L + rng.nextLong(180_000L) else 180_000L + rng.nextLong(90_000L)

            out += SyntheticTrack(
                id = "synth_${catId}_$i",
                title = title,
                artist = artist,
                album = if (metadataPoor && i % 3 == 0) null else "Album_${artistBucket % 15}",
                language = lang,
                genre = genre,
                tradition = tradition,
                energy = energy,
                durationMs = durationMs,
                source = src,
                catalogId = catId,
                isCached = cached,
                isAvailable = available
            )
        }
        return out
    }
}

/**
 * Generates deterministic chronological listening histories for any [PersonaDefinition]
 * and replays them through the real production [RecoDao.record] and [Scorer.reward] path.
 */
object ListeningSimulator {
    private const val DAY_MS = 86_400_000L

    fun generateHistory(
        persona: PersonaDefinition,
        catalog: List<SyntheticTrack>,
        baseEpochMs: Long = 1_760_000_000_000L
    ): List<SimulatedHistoryEvent> {
        val eligible = catalog.filter { it.isAvailable && (!persona.connectivity.offlineOnly || it.source == Source.LOCAL || it.isCached) }
        if (eligible.isEmpty() || persona.behaviour.totalSimulatedPlays <= 0) return emptyList()

        val rng = Random(persona.seed)
        val totalDays = persona.evolution.totalDays.coerceAtLeast(1)
        val totalPlays = persona.behaviour.totalSimulatedPlays
        val scorer = Scorer { baseEpochMs + totalDays * DAY_MS }

        val repeatPool = persona.behaviour.repeatPoolSize?.let { poolSize ->
            eligible.shuffled(rng).take(poolSize.coerceAtLeast(1))
        }

        val events = ArrayList<SimulatedHistoryEvent>(totalPlays)
        var prevTrackId: String? = null

        for (step in 0 until totalPlays) {
            val day = ((step.toDouble() / totalPlays) * totalDays).toInt().coerceIn(0, totalDays - 1) + 1
            val activePhase = persona.evolution.phases.firstOrNull { day in it.startDay..it.endDay }
            if (activePhase?.inactive == true) continue

            val track = pickTrackForPersona(persona, activePhase, repeatPool ?: eligible, rng)
            val hourRange = persona.context.activeHours
            val hour = if (hourRange.first >= hourRange.last) hourRange.first else rng.nextInt(hourRange.first, hourRange.last + 1)
            val ts = baseEpochMs + (day - 1) * DAY_MS + hour * 3_600_000L + (step % 60) * 60_000L

            val isContradictorySkip = rng.nextDouble() < persona.behaviour.contradictoryRate
            val isEarlySkip = isContradictorySkip || rng.nextDouble() < persona.behaviour.earlySkipRate
            val isReplay = !isEarlySkip && rng.nextDouble() < persona.behaviour.replayRate
            val completion = if (isEarlySkip) {
                (0.05f + rng.nextFloat() * 0.15f).coerceIn(0.02f, 0.25f)
            } else {
                (persona.behaviour.meanCompletion + (rng.nextFloat() - 0.5f) * 0.15f).coerceIn(0.45f, 1.0f)
            }
            val listenedMs = (track.durationMs * completion).toLong()
            val slot = slotOf(hour)
            val cand = track.toCandidate()
            val playEvent = PlayEvent(
                trackId = cand.id,
                ts = ts,
                completion = completion,
                earlySkip = isEarlySkip,
                replay = isReplay,
                slot = slot,
                features = cand.features(slot),
                prevTrackId = prevTrackId,
                isRemote = track.source != Source.LOCAL,
                listenedMs = listenedMs
            )
            val reward = scorer.reward(completion, isEarlySkip, isReplay)
            events += SimulatedHistoryEvent(day, ts, track, playEvent, reward)
            if (!isEarlySkip) prevTrackId = cand.id
        }
        return events.sortedBy { it.timestampMs }
    }

    /**
     * Replays simulated events strictly through production [RecoDao.record] (or [RecoDao.seedTaste]
     * for imported-playlist cold-start personas). Never manufactures DB rows directly.
     */
    fun replayIntoDao(
        dao: RecoDao,
        persona: PersonaDefinition,
        events: List<SimulatedHistoryEvent>
    ) {
        if (persona.behaviour.seededOnly) {
            val allFeatures = events.flatMap { it.event.features }
            dao.seedTaste(allFeatures, weakReward = 0.25, ts = events.lastOrNull()?.timestampMs ?: System.currentTimeMillis())
            return
        }
        events.forEach { ev ->
            dao.record(ev.event, ev.reward)
        }
    }

    /**
     * Executes a full isolated simulation in a throwaway in-memory SQLite database
     * and guarantees database cleanup so synthetic histories never leak.
     */
    fun <T> withIsolatedLab(
        nowMs: () -> Long = System::currentTimeMillis,
        block: (RecoDao, RecommendationEngine) -> T
    ): T {
        val db = SQLiteDatabase.create(null)
        return try {
            val dao = RecoDao(db).also { it.ensureSchema() }
            val engine = RecommendationEngine(dao, Scorer(nowMs))
            block(dao, engine)
        } finally {
            db.close()
        }
    }

    private fun pickTrackForPersona(
        persona: PersonaDefinition,
        phase: PreferenceEvolutionPhase?,
        pool: List<SyntheticTrack>,
        rng: Random
    ): SyntheticTrack {
        val langWeights = phase?.languageWeights ?: persona.identity.languageWeights
        val prefGenres = phase?.preferredGenres ?: persona.identity.preferredGenres
        val prefTrads = phase?.preferredTraditions ?: persona.identity.preferredTraditions
        val energyRange = phase?.targetEnergyRange ?: persona.identity.targetEnergyRange

        // Allow realistic noise / one-off exploration
        if (rng.nextDouble() < persona.behaviour.discoveryRate * 0.35) {
            return pool[rng.nextInt(pool.size)]
        }

        val targetLang = sampleWeighted(langWeights, rng)
        val scored = pool.filter { t ->
            val langOk = targetLang == null || t.language == targetLang
            val genreOk = prefGenres.isEmpty() || t.genre in prefGenres
            val tradOk = prefTrads.isEmpty() || (t.tradition != null && t.tradition in prefTrads)
            val energyOk = t.energy in energyRange
            langOk && genreOk && tradOk && energyOk
        }
        if (scored.isNotEmpty()) return scored[rng.nextInt(scored.size)]

        val relaxed = pool.filter { t ->
            (targetLang == null || t.language == targetLang) && (prefGenres.isEmpty() || t.genre in prefGenres)
        }
        if (relaxed.isNotEmpty()) return relaxed[rng.nextInt(relaxed.size)]

        val langOnly = pool.filter { t -> targetLang == null || t.language == targetLang }
        return if (langOnly.isNotEmpty()) langOnly[rng.nextInt(langOnly.size)] else pool[rng.nextInt(pool.size)]
    }

    private fun sampleWeighted(weights: Map<String, Double>, rng: Random): String? {
        if (weights.isEmpty()) return null
        val total = weights.values.sum()
        if (total <= 0.0) return null
        var r = rng.nextDouble() * total
        for ((k, w) in weights) {
            r -= w
            if (r <= 0.0) return k
        }
        return weights.keys.last()
    }
}
