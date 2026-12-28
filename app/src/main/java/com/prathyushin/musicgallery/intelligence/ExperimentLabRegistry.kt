package com.prathyushin.musicgallery.intelligence

import kotlin.math.ln

/**
 * Synthetic evaluation scenario fed into [ExperimentLabRegistry] (Blueprint §4 & Phase 6).
 */
data class LabEvaluationScenario(
    val personaId: String,
    val request: RecommendationRequest,
    val relevantTrackIds: Set<Long>,
    val evalK: Int = 5
)

data class PersonaMetricRow(
    val personaId: String,
    val precisionAtK: Double,
    val recallAtK: Double,
    val ndcgAtK: Double,
    val artistDiversity: Double
)

data class ExperimentReport(
    val modelVersion: String,
    val datasetVersion: String,
    val personaMetrics: List<PersonaMetricRow>,
    val avgPrecisionAtK: Double,
    val avgRecallAtK: Double,
    val avgNdcgAtK: Double,
    val avgArtistDiversity: Double,
    val catalogCoverage: Double,
    val evaluatedAtEpochMs: Long = System.currentTimeMillis()
)

data class ModelPromotionDecision(
    val baselineReport: ExperimentReport,
    val candidateReport: ExperimentReport,
    val approvedForRollout: Boolean,
    val rollbackModelVersion: String,
    val summaryReason: String
)

/**
 * Phase 6 Experiment Registry & Controlled A/B Model Comparison Gate (Blueprint §4, §8, §9).
 *
 * Ensures candidate recommendation models are promoted ONLY when offline metrics meet or
 * improve upon the baseline without regressing NDCG or artist diversity, and always records
 * an explicit rollback model version.
 */
object ExperimentLabRegistry {

    private val history = ArrayList<ModelPromotionDecision>()

    suspend fun evaluateModel(
        engine: UnifiedRecommendationEngine,
        modelVersion: String,
        datasetVersion: String,
        scenarios: List<LabEvaluationScenario>
    ): ExperimentReport {
        val rows = ArrayList<PersonaMetricRow>(scenarios.size)
        val recommendedUnion = HashSet<Long>()
        val catalogUnion = HashSet<Long>()

        for (scenario in scenarios) {
            scenario.request.candidatePool.forEach { catalogUnion += it.id }
            val result = engine.recommend(scenario.request.copy(modelVersion = modelVersion))
            val k = scenario.evalK.coerceAtLeast(1)
            val topK = result.candidates.take(k)
            topK.forEach { recommendedUnion += it.track.id }

            val hits = topK.count { it.track.id in scenario.relevantTrackIds }
            val precision = hits.toDouble() / k.toDouble()
            val recall = if (scenario.relevantTrackIds.isEmpty()) 1.0
                else hits.toDouble() / scenario.relevantTrackIds.size.toDouble()

            val dcg = topK.mapIndexed { idx, cand ->
                if (cand.track.id in scenario.relevantTrackIds) {
                    1.0 / (ln((idx + 2).toDouble()) / ln(2.0))
                } else 0.0
            }.sum()
            val idealHits = minOf(k, scenario.relevantTrackIds.size)
            val idcg = (0 until idealHits).sumOf { idx -> 1.0 / (ln((idx + 2).toDouble()) / ln(2.0)) }
            val ndcg = if (idcg > 0.0) dcg / idcg else 1.0

            val uniqueArtists = topK.map { it.track.artist.trim().lowercase() }.toSet().size
            val diversity = if (topK.isEmpty()) 0.0 else uniqueArtists.toDouble() / topK.size.toDouble()

            rows += PersonaMetricRow(
                personaId = scenario.personaId,
                precisionAtK = precision,
                recallAtK = recall,
                ndcgAtK = ndcg,
                artistDiversity = diversity
            )
        }

        val count = rows.size.coerceAtLeast(1).toDouble()
        val coverage = if (catalogUnion.isEmpty()) 0.0 else recommendedUnion.size.toDouble() / catalogUnion.size.toDouble()

        return ExperimentReport(
            modelVersion = modelVersion,
            datasetVersion = datasetVersion,
            personaMetrics = rows,
            avgPrecisionAtK = rows.sumOf { it.precisionAtK } / count,
            avgRecallAtK = rows.sumOf { it.recallAtK } / count,
            avgNdcgAtK = rows.sumOf { it.ndcgAtK } / count,
            avgArtistDiversity = rows.sumOf { it.artistDiversity } / count,
            catalogCoverage = coverage
        )
    }

    /**
     * Runs a controlled before/after evaluation and enforces promotion guardrails:
     * - Candidate NDCG@K must not regress by more than 0.02 below baseline.
     * - Candidate Artist Diversity must stay >= 0.50 (or >= baseline - 0.05).
     */
    suspend fun compareAndGatePromotion(
        baselineEngine: UnifiedRecommendationEngine,
        baselineVersion: String,
        candidateEngine: UnifiedRecommendationEngine,
        candidateVersion: String,
        datasetVersion: String,
        scenarios: List<LabEvaluationScenario>
    ): ModelPromotionDecision {
        val baseline = evaluateModel(baselineEngine, baselineVersion, datasetVersion, scenarios)
        val candidate = evaluateModel(candidateEngine, candidateVersion, datasetVersion, scenarios)

        val ndcgOk = candidate.avgNdcgAtK >= (baseline.avgNdcgAtK - 0.02)
        val diversityOk = candidate.avgArtistDiversity >= minOf(0.50, baseline.avgArtistDiversity - 0.05)
        val approved = ndcgOk && diversityOk

        val reason = when {
            approved -> "Approved: NDCG %.2f vs %.2f, Diversity %.2f vs %.2f".format(
                candidate.avgNdcgAtK, baseline.avgNdcgAtK,
                candidate.avgArtistDiversity, baseline.avgArtistDiversity
            )
            !ndcgOk -> "Rejected (NDCG regression): %.2f < baseline %.2f; keep rollback %s".format(
                candidate.avgNdcgAtK, baseline.avgNdcgAtK, baselineVersion
            )
            else -> "Rejected (diversity drop): %.2f < threshold; keep rollback %s".format(
                candidate.avgArtistDiversity, baselineVersion
            )
        }

        val decision = ModelPromotionDecision(
            baselineReport = baseline,
            candidateReport = candidate,
            approvedForRollout = approved,
            rollbackModelVersion = baselineVersion,
            summaryReason = reason
        )
        synchronized(history) {
            history += decision
            if (history.size > 20) history.removeAt(0)
        }
        return decision
    }

    @Synchronized
    fun recentDecisions(): List<ModelPromotionDecision> = history.toList()

    @Synchronized
    internal fun clearForTesting() {
        history.clear()
    }
}
