package com.prathyushin.musicgallery.recommendation.evaluation

import com.prathyushin.musicgallery.radio.IndexedTrack
import com.prathyushin.musicgallery.recommendation.listener.StructuredListeningEvent
import kotlin.math.ln

data class EvaluationMetrics(
    val k: Int,
    val recallAtK: Double,
    val precisionAtK: Double,
    val ndcgAtK: Double,
    val catalogueCoverage: Double,
    val artistDiversity: Double,
    val noveltyRatio: Double
)

data class ChronologicalSplit(
    val trainEvents: List<StructuredListeningEvent>,
    val testEvents: List<StructuredListeningEvent>,
    val splitTimestampMs: Long
)

/**
 * Repeatable, leakage-free chronological evaluation harness (Spec Section 14).
 *
 * Computes Recall@K, Precision@K, NDCG@K, Catalogue Coverage, Artist Diversity, and Novelty
 * strictly using chronological train/test splits so future interactions never leak into training.
 */
object OfflineEvaluator {

    fun chronologicalSplit(
        events: List<StructuredListeningEvent>,
        trainRatio: Double = 0.80
    ): ChronologicalSplit {
        val sorted = events.sortedBy { it.timestampMs }
        if (sorted.size < 2) {
            return ChronologicalSplit(sorted, emptyList(), sorted.lastOrNull()?.timestampMs ?: 0L)
        }
        val splitIdx = (sorted.size * trainRatio).toInt().coerceIn(1, sorted.lastIndex)
        val splitTs = sorted[splitIdx].timestampMs
        // Strictly partition by timestamp to prevent same-timestamp leakage
        val train = sorted.filter { it.timestampMs < splitTs }
        val test = sorted.filter { it.timestampMs >= splitTs }
        return ChronologicalSplit(train, test, splitTs)
    }

    fun recallAtK(recommendedIds: List<Long>, relevantIds: Set<Long>, k: Int): Double {
        if (relevantIds.isEmpty() || k <= 0) return 0.0
        val hits = recommendedIds.take(k).count { it in relevantIds }
        return hits.toDouble() / relevantIds.size.toDouble()
    }

    fun precisionAtK(recommendedIds: List<Long>, relevantIds: Set<Long>, k: Int): Double {
        if (k <= 0) return 0.0
        val topK = recommendedIds.take(k)
        if (topK.isEmpty()) return 0.0
        val hits = topK.count { it in relevantIds }
        return hits.toDouble() / k.toDouble()
    }

    fun ndcgAtK(recommendedIds: List<Long>, relevantIds: Set<Long>, k: Int): Double {
        if (relevantIds.isEmpty() || k <= 0) return 0.0
        val topK = recommendedIds.take(k)
        var dcg = 0.0
        topK.forEachIndexed { idx, id ->
            if (id in relevantIds) {
                dcg += 1.0 / (ln((idx + 2).toDouble()) / ln(2.0))
            }
        }
        val idealHits = relevantIds.size.coerceAtMost(k)
        var idcg = 0.0
        for (i in 0 until idealHits) {
            idcg += 1.0 / (ln((i + 2).toDouble()) / ln(2.0))
        }
        return if (idcg > 0.0) (dcg / idcg).coerceIn(0.0, 1.0) else 0.0
    }

    fun evaluateRecommendations(
        recommendedTracks: List<IndexedTrack>,
        relevantTrackIds: Set<Long>,
        alreadyConsumedIds: Set<Long>,
        eligibleCatalogueSize: Int,
        k: Int = 10
    ): EvaluationMetrics {
        val topK = recommendedTracks.take(k)
        val recIds = topK.map { it.id }
        val uniqueArtists = topK.mapNotNull { it.artistNorm.takeIf(String::isNotBlank) }.toSet().size
        val artistDiv = if (topK.isEmpty()) 0.0 else uniqueArtists.toDouble() / topK.size.toDouble()
        val coverage = if (eligibleCatalogueSize <= 0) 0.0 else {
            recIds.toSet().size.toDouble() / eligibleCatalogueSize.toDouble()
        }
        val novelCount = recIds.count { it !in alreadyConsumedIds }
        val novelty = if (recIds.isEmpty()) 0.0 else novelCount.toDouble() / recIds.size.toDouble()

        return EvaluationMetrics(
            k = k,
            recallAtK = recallAtK(recIds, relevantTrackIds, k),
            precisionAtK = precisionAtK(recIds, relevantTrackIds, k),
            ndcgAtK = ndcgAtK(recIds, relevantTrackIds, k),
            catalogueCoverage = coverage,
            artistDiversity = artistDiv,
            noveltyRatio = novelty
        )
    }
}
