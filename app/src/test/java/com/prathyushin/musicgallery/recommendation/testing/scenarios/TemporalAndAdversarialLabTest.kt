package com.prathyushin.musicgallery.recommendation.testing.scenarios

import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.Context
import com.prathyushin.musicgallery.recommendation.ondevice.Mood
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import com.prathyushin.musicgallery.recommendation.testing.evaluation.ChronologicalHoldoutEvaluator
import com.prathyushin.musicgallery.recommendation.testing.personas.PersonaFactory
import com.prathyushin.musicgallery.recommendation.testing.personas.PersonaRegistry
import com.prathyushin.musicgallery.recommendation.testing.simulation.CatalogGenerator
import com.prathyushin.musicgallery.recommendation.testing.simulation.ListeningSimulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phases 3 & 4 Synthetic Listener Laboratory suite:
 * - Chronological 60-day holdout evaluation across multiple fixed seeds (Section 10)
 * - Taste drift, decay via maintain(), and 4-phase recovery (Sections 7 & 15)
 * - Adversarial personas, stability, and edge-case property invariants (Sections 3.3, 8, 14)
 * - Controlled Algorithm A/B simulation & Golden JSON report export (Sections 9.5 & 13)
 * - Generalization across randomly generated unseen personas (Section 18)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TemporalAndAdversarialLabTest {

    @Test
    fun chronologicalSixtyDayHoldoutProducesLeakageFreeMetricsAndJsonReport() {
        val seeds = listOf(1002L, 2002L, 3002L)
        seeds.forEach { seed ->
            val persona = PersonaRegistry.malayalamFilmSongFan.copy(seed = seed)
            val catalog = CatalogGenerator.generate(size = 500, seed = seed)
            val result = ChronologicalHoldoutEvaluator.evaluateSixtyDayHoldout(persona, catalog)

            val w1 = result.window1Report
            val w2 = result.window2Report
            assertEquals(1..40, w1.historyWindowDays)
            assertEquals(41..50, w1.holdoutWindowDays)
            assertEquals(1..50, w2.historyWindowDays)
            assertEquals(51..60, w2.holdoutWindowDays)
            assertEquals(20, w1.topRecommendationIds.size)
            assertEquals(20, w2.topRecommendationIds.size)
            assertTrue(w1.metrics.artistDiversity >= 0.5)
            assertTrue(w2.metrics.offlineFallbackSuccess)
            assertEquals(0.0, w2.metrics.repetitionRate, 0.001)

            // Verify Golden JSON export contains required reproducibility metadata (Section 13)
            val json = w2.toJson()
            assertEquals(persona.id, json.getString("personaId"))
            assertEquals(seed, json.getLong("seed"))
            assertTrue(json.has("catalogVersion"))
            assertTrue(json.has("algorithmVersion"))
            assertEquals(20, json.getJSONArray("topRecommendationIds").length())
            assertEquals(20, json.getJSONArray("explanations").length())
        }
    }

    @Test
    fun tasteDriftClassicalToElectronicAdaptsWithMaintainDecay() {
        val persona = PersonaRegistry.tasteDrifterClassicalToElectronic
        val catalog = CatalogGenerator.generate(size = 300, seed = persona.seed)
        val baseEpochMs = 1_760_000_000_000L
        val dayMs = 86_400_000L
        val history = ListeningSimulator.generateHistory(persona, catalog, baseEpochMs)
        val phase1 = history.filter { it.dayIndex in 1..30 }
        val phase2 = history.filter { it.dayIndex in 31..60 }
        val cands = catalog.map { it.toCandidate() }

        var simNow = baseEpochMs + 30L * dayMs
        ListeningSimulator.withIsolatedLab(nowMs = { simNow }) { dao, engine ->
            ListeningSimulator.replayIntoDao(dao, persona, phase1)
            val beforeEnergy = engine.rank(cands, Context(hour = 18, dayEpoch = 30L), size = 10)
                .map { it.energy }.average()

            // Advance 35 days, run weekly maintain() decay, then replay electronic/workout phase
            simNow = baseEpochMs + 65L * dayMs
            dao.maintain(simNow)
            ListeningSimulator.replayIntoDao(dao, persona, phase2)

            val afterEnergy = engine.rank(cands, Context(hour = 18, mood = Mood.WORKOUT, dayEpoch = 65L), size = 10)
                .map { it.energy }.average()

            assertTrue(
                "Recommender must adapt upward in energy after 30 days of electronic/workout listening (before=$beforeEnergy, after=$afterEnergy)",
                afterEnergy > beforeEnergy + 0.15
            )
        }
    }

    @Test
    fun algorithmAbComparisonAndRecommendationStabilityAreDeterministic() {
        val persona = PersonaRegistry.multilingualMixer
        val catalog = CatalogGenerator.generate(size = 300, seed = persona.seed)

        val ab = ChronologicalHoldoutEvaluator.compareAlgorithms(
            persona = persona,
            catalog = catalog,
            versionA = "artistWindow-4",
            factoryA = { dao, clock -> RecommendationEngine(dao, Scorer(clock), artistWindow = 4) },
            versionB = "artistWindow-2",
            factoryB = { dao, clock -> RecommendationEngine(dao, Scorer(clock), artistWindow = 2) }
        )
        assertEquals(20, ab.variantA.topRecommendationIds.size)
        assertEquals(20, ab.variantB.topRecommendationIds.size)

        // Stability check (Section 8): repeated calls with identical state & dayEpoch return identical ordering
        val repeatRun = ChronologicalHoldoutEvaluator.evaluateSixtyDayHoldout(persona, catalog).window2Report
        assertEquals(ab.variantA.topRecommendationIds, repeatRun.topRecommendationIds)
    }

    @Test
    fun adversarialPersonasAndEdgeCaseInvariantsNeverCrashOrProduceDuplicates() {
        // 1. Empty library
        ListeningSimulator.withIsolatedLab { _, engine ->
            assertTrue(engine.rank(emptyList(), Context(hour = 12), size = 10).isEmpty())
        }

        // 2. Single-track library
        ListeningSimulator.withIsolatedLab { _, engine ->
            val single = listOf(Candidate("only_1", "Solo", language = null, energy = 0.5f, source = Source.LOCAL))
            val res = engine.rank(single, Context(hour = 12), size = 10)
            assertEquals(1, res.size)
            assertEquals("only_1", res.first().id)
        }

        // 3. Curated adversarial personas: tiny library (3), metadata-poor, one-hit, contradictory, disconnected
        val adversarial = listOf(
            PersonaRegistry.tinyLibraryListener,
            PersonaRegistry.metadataPoorListener,
            PersonaRegistry.oneHitListener,
            PersonaRegistry.contradictoryListener,
            PersonaRegistry.disconnectedListener
        )
        adversarial.forEach { persona ->
            ListeningSimulator.withIsolatedLab { dao, engine ->
                val catalog = CatalogGenerator.generate(
                    size = persona.catalogSize,
                    seed = persona.seed,
                    cachedRemoteCount = persona.connectivity.cachedRemoteCount,
                    metadataPoor = persona.metadataPoor
                )
                val history = ListeningSimulator.generateHistory(persona, catalog)
                ListeningSimulator.replayIntoDao(dao, persona, history)
                val cands = catalog.map { it.toCandidate() }
                val ranked = engine.rankWithExplanations(
                    cands = cands,
                    ctx = Context(hour = 18, dayEpoch = 61L),
                    size = 15,
                    offlineOnly = persona.connectivity.disconnectMidSession || persona.connectivity.offlineOnly
                )
                val ids = ranked.map { it.first.id }
                assertEquals("Duplicate IDs found for ${persona.id}", ids.size, ids.toSet().size)
                assertTrue("Non-finite score for ${persona.id}", ranked.all { it.second.totalScore.isFinite() })
                assertTrue("Queue must not be empty for ${persona.id}", ranked.isNotEmpty())
                assertTrue("Queue size must stay bounded", ranked.size <= 15)
            }
        }
    }

    @Test
    fun unseenGeneratedPersonasPassGeneralizationInvariants() {
        val unseenSeeds = listOf(9001L, 9002L, 9003L, 9004L, 9005L)
        unseenSeeds.forEach { seed ->
            val persona = PersonaFactory.generateRandomPersona(seed)
            val catalog = CatalogGenerator.generate(size = 250, seed = seed)
            ListeningSimulator.withIsolatedLab { dao, engine ->
                val history = ListeningSimulator.generateHistory(persona, catalog)
                ListeningSimulator.replayIntoDao(dao, persona, history)
                val ranked = engine.rankWithExplanations(
                    cands = catalog.map { it.toCandidate() },
                    ctx = Context(hour = persona.context.activeHours.first, weather = persona.context.weather, dayEpoch = 61L),
                    size = 20,
                    onlineMix = persona.connectivity.onlineMix,
                    offlineOnly = persona.connectivity.offlineOnly
                )
                val ids = ranked.map { it.first.id }
                assertEquals(ids.size, ids.toSet().size)
                assertTrue(ranked.isNotEmpty())
                assertTrue(ranked.all { it.second.totalScore.isFinite() })
                assertFalse(ranked.any { it.second.reason.isBlank() })
            }
        }
    }
}
