package com.prathyushin.musicgallery.recommendation.testing.evaluation

import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.Context
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationExplanation
import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import com.prathyushin.musicgallery.recommendation.testing.personas.PersonaDefinition
import com.prathyushin.musicgallery.recommendation.testing.simulation.CatalogGenerator
import com.prathyushin.musicgallery.recommendation.testing.simulation.ListeningSimulator
import com.prathyushin.musicgallery.recommendation.testing.simulation.SimulatedHistoryEvent
import com.prathyushin.musicgallery.recommendation.testing.simulation.SyntheticTrack
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ln

/**
 * All 12 separate recommendation quality metrics (Spec Section 6.2).
 * Kept visible individually so high relevance cannot hide poor diversity or weak novelty.
 */
data class LabEvaluationMetrics(
    val hitRateAt10: Double,
    val precisionAt10: Double,
    val recallAt10: Double,
    val ndcgAt10: Double,
    val artistDiversity: Double,
    val genreDiversity: Double,
    val languageConsistency: Double,
    val novelty: Double,
    val repetitionRate: Double,
    val skipPredictedRate: Double,
    val offlineFallbackSuccess: Boolean,
    val adaptationLatencyDays: Int?
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("hitRateAt10", hitRateAt10)
        put("precisionAt10", precisionAt10)
        put("recallAt10", recallAt10)
        put("ndcgAt10", ndcgAt10)
        put("artistDiversity", artistDiversity)
        put("genreDiversity", genreDiversity)
        put("languageConsistency", languageConsistency)
        put("novelty", novelty)
        put("repetitionRate", repetitionRate)
        put("skipPredictedRate", skipPredictedRate)
        put("offlineFallbackSuccess", offlineFallbackSuccess)
        put("adaptationLatencyDays", adaptationLatencyDays ?: JSONObject.NULL)
    }
}

data class EvaluationReport(
    val personaId: String,
    val seed: Long,
    val catalogVersion: String = CatalogGenerator.CATALOG_VERSION,
    val algorithmVersion: String = "v6.1-ondevice",
    val historyWindowDays: IntRange,
    val holdoutWindowDays: IntRange,
    val topRecommendationIds: List<String>,
    val explanations: List<RecommendationExplanation>,
    val metrics: LabEvaluationMetrics,
    val sourceDistribution: Map<String, Int>,
    val assertionFailures: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("personaId", personaId)
        put("seed", seed)
        put("catalogVersion", catalogVersion)
        put("algorithmVersion", algorithmVersion)
        put("historyWindowDays", "${historyWindowDays.first}..${historyWindowDays.last}")
        put("holdoutWindowDays", "${holdoutWindowDays.first}..${holdoutWindowDays.last}")
        put("topRecommendationIds", JSONArray(topRecommendationIds))
        put("metrics", metrics.toJson())
        put("sourceDistribution", JSONObject(sourceDistribution))
        put("assertionFailures", JSONArray(assertionFailures))
        put(
            "explanations",
            JSONArray().apply {
                explanations.forEach { e ->
                    put(
                        JSONObject().apply {
                            put("trackId", e.trackId)
                            put("source", e.source.name)
                            put("catalogId", e.catalogId ?: "")
                            put("totalScore", e.totalScore)
                            put("reason", e.reason)
                            put("alpha", e.alpha)
                        }
                    )
                }
            }
        )
    }
}

data class GoldenDiff(
    val addedIds: List<String>,
    val removedIds: List<String>,
    val rankChanges: Map<String, Pair<Int, Int>>,
    val ndcgDelta: Double,
    val diversityDelta: Double
)

data class HoldoutWindowResult(
    val window1Report: EvaluationReport,
    val window2Report: EvaluationReport
)

data class AbComparisonResult(
    val variantA: EvaluationReport,
    val variantB: EvaluationReport,
    val diff: GoldenDiff
)

object MetricsCalculator {

    fun compute(
        recommended: List<Candidate>,
        catalogById: Map<String, SyntheticTrack>,
        futurePositiveIds: Set<String>,
        futureSkippedIds: Set<String>,
        priorPlayedIds: Set<String>,
        preferredLanguages: Set<String>,
        offlineCandidatesAvailable: Boolean,
        adaptationLatencyDays: Int? = null
    ): LabEvaluationMetrics {
        val top10 = recommended.take(10)
        val top10Ids = top10.map { it.id }

        val hits = top10Ids.count { it in futurePositiveIds }
        val hitRate = if (hits > 0) 1.0 else 0.0
        val precision = if (top10.isEmpty()) 0.0 else hits.toDouble() / 10.0
        val recall = if (futurePositiveIds.isEmpty()) 0.0 else hits.toDouble() / futurePositiveIds.size.toDouble()

        var dcg = 0.0
        top10Ids.forEachIndexed { idx, id ->
            if (id in futurePositiveIds) {
                dcg += 1.0 / (ln((idx + 2).toDouble()) / ln(2.0))
            }
        }
        val idealHits = futurePositiveIds.size.coerceAtMost(10)
        var idcg = 0.0
        for (i in 0 until idealHits) {
            idcg += 1.0 / (ln((i + 2).toDouble()) / ln(2.0))
        }
        val ndcg = if (idcg > 0.0) (dcg / idcg).coerceIn(0.0, 1.0) else 0.0

        val uniqueArtists = top10.map { it.artist.lowercase() }.filter { it.isNotBlank() }.toSet().size
        val artistDiv = if (top10.isEmpty()) 0.0 else uniqueArtists.toDouble() / top10.size.toDouble()

        val uniqueGenres = top10.mapNotNull { catalogById[it.id]?.genre }.toSet().size
        val genreDiv = if (top10.isEmpty()) 0.0 else uniqueGenres.toDouble() / top10.size.toDouble()

        val langConsistency = if (top10.isEmpty() || preferredLanguages.isEmpty()) {
            1.0
        } else {
            top10.count { it.language != null && it.language in preferredLanguages }.toDouble() / top10.size.toDouble()
        }

        val novelCount = top10Ids.count { it !in priorPlayedIds }
        val novelty = if (top10.isEmpty()) 0.0 else novelCount.toDouble() / top10.size.toDouble()

        val uniqueTrackCount = recommended.map { it.id }.toSet().size
        val repetitionRate = if (recommended.isEmpty()) 0.0 else 1.0 - (uniqueTrackCount.toDouble() / recommended.size.toDouble())

        val skipHits = top10Ids.count { it in futureSkippedIds }
        val skipPredictedRate = if (top10.isEmpty()) 0.0 else skipHits.toDouble() / top10.size.toDouble()

        val offlineOk = !offlineCandidatesAvailable || recommended.isNotEmpty()

        return LabEvaluationMetrics(
            hitRateAt10 = hitRate,
            precisionAt10 = precision,
            recallAt10 = recall,
            ndcgAt10 = ndcg,
            artistDiversity = artistDiv,
            genreDiversity = genreDiv,
            languageConsistency = langConsistency,
            novelty = novelty,
            repetitionRate = repetitionRate,
            skipPredictedRate = skipPredictedRate,
            offlineFallbackSuccess = offlineOk,
            adaptationLatencyDays = adaptationLatencyDays
        )
    }

    fun diffGolden(baseline: EvaluationReport, candidate: EvaluationReport): GoldenDiff {
        val baseSet = baseline.topRecommendationIds.toSet()
        val candSet = candidate.topRecommendationIds.toSet()
        val basePos = baseline.topRecommendationIds.withIndex().associate { it.value to it.index }
        val candPos = candidate.topRecommendationIds.withIndex().associate { it.value to it.index }
        val changes = linkedMapOf<String, Pair<Int, Int>>()
        for ((id, oldIdx) in basePos) {
            val newIdx = candPos[id]
            if (newIdx != null && newIdx != oldIdx) {
                changes[id] = oldIdx to newIdx
            }
        }
        return GoldenDiff(
            addedIds = candidate.topRecommendationIds.filter { it !in baseSet },
            removedIds = baseline.topRecommendationIds.filter { it !in candSet },
            rankChanges = changes,
            ndcgDelta = candidate.metrics.ndcgAt10 - baseline.metrics.ndcgAt10,
            diversityDelta = candidate.metrics.artistDiversity - baseline.metrics.artistDiversity
        )
    }
}

/**
 * Leakage-free chronological holdout evaluator (Spec Section 10):
 * 1. Replay Days 1..40 -> Evaluate against hidden Days 41..50
 * 2. Reveal & replay Days 41..50 -> Evaluate against hidden Days 51..60
 */
object ChronologicalHoldoutEvaluator {

    fun evaluateSixtyDayHoldout(
        persona: PersonaDefinition,
        catalog: List<SyntheticTrack>,
        algorithmVersion: String = "v6.1-ondevice",
        engineFactory: (com.prathyushin.musicgallery.recommendation.ondevice.RecoDao, () -> Long) -> RecommendationEngine =
            { dao, clock -> RecommendationEngine(dao, Scorer(clock)) }
    ): HoldoutWindowResult {
        val baseEpochMs = 1_760_000_000_000L
        val dayMs = 86_400_000L
        val history = ListeningSimulator.generateHistory(persona, catalog, baseEpochMs)
        val train1 = history.filter { it.dayIndex in 1..40 }
        val holdout1 = history.filter { it.dayIndex in 41..50 }
        val holdout2 = history.filter { it.dayIndex in 51..60 }

        val catalogById = catalog.associateBy { it.id }
        val eligibleCands = catalog.filter { it.isAvailable }.map { it.toCandidate() }
        val prefLangs = persona.identity.languageWeights.filterValues { it >= 0.20 }.keys

        var simulatedNow = baseEpochMs + 40L * dayMs
        return ListeningSimulator.withIsolatedLab(nowMs = { simulatedNow }) { dao, _ ->
            val engine = engineFactory(dao) { simulatedNow }

            // Window 1: train on Days 1..40, evaluate strictly against hidden Days 41..50
            ListeningSimulator.replayIntoDao(dao, persona, train1)
            val ctx1 = Context(
                hour = persona.context.activeHours.first,
                weather = persona.context.weather,
                mood = persona.context.preferredMood,
                lastTrackId = train1.lastOrNull { !it.event.earlySkip }?.track?.id,
                dayEpoch = 41L
            )
            val ranked1 = engine.rankWithExplanations(
                cands = eligibleCands,
                ctx = ctx1,
                size = 20,
                onlineMix = persona.connectivity.onlineMix,
                offlineOnly = persona.connectivity.offlineOnly
            )
            val report1 = buildReport(
                persona = persona,
                algorithmVersion = algorithmVersion,
                historyWindow = 1..40,
                holdoutWindow = 41..50,
                ranked = ranked1,
                catalogById = catalogById,
                priorEvents = train1,
                futureEvents = holdout1,
                prefLangs = prefLangs
            )

            // Window 2: reveal & replay Days 41..50, evaluate against hidden Days 51..60
            simulatedNow = baseEpochMs + 50L * dayMs
            ListeningSimulator.replayIntoDao(dao, persona, holdout1)
            val ctx2 = ctx1.copy(
                lastTrackId = holdout1.lastOrNull { !it.event.earlySkip }?.track?.id ?: ctx1.lastTrackId,
                dayEpoch = 51L
            )
            val ranked2 = engine.rankWithExplanations(
                cands = eligibleCands,
                ctx = ctx2,
                size = 20,
                onlineMix = persona.connectivity.onlineMix,
                offlineOnly = persona.connectivity.offlineOnly
            )
            val report2 = buildReport(
                persona = persona,
                algorithmVersion = algorithmVersion,
                historyWindow = 1..50,
                holdoutWindow = 51..60,
                ranked = ranked2,
                catalogById = catalogById,
                priorEvents = train1 + holdout1,
                futureEvents = holdout2,
                prefLangs = prefLangs
            )

            HoldoutWindowResult(report1, report2)
        }
    }

    /**
     * Controlled Algorithm A/B simulation (Spec Section 9.5) using identical persona, catalog,
     * event history, and fixed seed.
     */
    fun compareAlgorithms(
        persona: PersonaDefinition,
        catalog: List<SyntheticTrack>,
        versionA: String,
        factoryA: (com.prathyushin.musicgallery.recommendation.ondevice.RecoDao, () -> Long) -> RecommendationEngine,
        versionB: String,
        factoryB: (com.prathyushin.musicgallery.recommendation.ondevice.RecoDao, () -> Long) -> RecommendationEngine
    ): AbComparisonResult {
        val resA = evaluateSixtyDayHoldout(persona, catalog, versionA, factoryA).window2Report
        val resB = evaluateSixtyDayHoldout(persona, catalog, versionB, factoryB).window2Report
        return AbComparisonResult(resA, resB, MetricsCalculator.diffGolden(resA, resB))
    }

    private fun buildReport(
        persona: PersonaDefinition,
        algorithmVersion: String,
        historyWindow: IntRange,
        holdoutWindow: IntRange,
        ranked: List<Pair<Candidate, RecommendationExplanation>>,
        catalogById: Map<String, SyntheticTrack>,
        priorEvents: List<SimulatedHistoryEvent>,
        futureEvents: List<SimulatedHistoryEvent>,
        prefLangs: Set<String>
    ): EvaluationReport {
        val cands = ranked.map { it.first }
        val exps = ranked.map { it.second }
        val futurePos = futureEvents.filter { !it.event.earlySkip }.map { it.track.id }.toSet()
        val futureSkip = futureEvents.filter { it.event.earlySkip }.map { it.track.id }.toSet()
        val priorIds = priorEvents.map { it.track.id }.toSet()
        val metrics = MetricsCalculator.compute(
            recommended = cands,
            catalogById = catalogById,
            futurePositiveIds = futurePos,
            futureSkippedIds = futureSkip,
            priorPlayedIds = priorIds,
            preferredLanguages = prefLangs,
            offlineCandidatesAvailable = catalogById.values.any { it.source == Source.LOCAL || it.isCached }
        )
        val srcDist = cands.groupingBy { it.catalogId ?: it.source.name }.eachCount()
        return EvaluationReport(
            personaId = persona.id,
            seed = persona.seed,
            algorithmVersion = algorithmVersion,
            historyWindowDays = historyWindow,
            holdoutWindowDays = holdoutWindow,
            topRecommendationIds = cands.map { it.id },
            explanations = exps,
            metrics = metrics,
            sourceDistribution = srcDist
        )
    }
}
