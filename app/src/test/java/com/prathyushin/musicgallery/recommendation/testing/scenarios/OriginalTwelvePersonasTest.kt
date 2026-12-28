package com.prathyushin.musicgallery.recommendation.testing.scenarios

import com.prathyushin.musicgallery.recommendation.ondevice.Context
import com.prathyushin.musicgallery.recommendation.ondevice.Mood
import com.prathyushin.musicgallery.recommendation.ondevice.SessionState
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import com.prathyushin.musicgallery.recommendation.ondevice.Weather
import com.prathyushin.musicgallery.recommendation.testing.personas.PersonaRegistry
import com.prathyushin.musicgallery.recommendation.testing.simulation.CatalogGenerator
import com.prathyushin.musicgallery.recommendation.testing.simulation.ListeningSimulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 1 & 2 Synthetic Listener Laboratory test suite covering all 12 Original Personas
 * and core behavioural invariants (Spec Sections 2 & 6.1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OriginalTwelvePersonasTest {

    private fun <T> withPersonaLab(
        persona: com.prathyushin.musicgallery.recommendation.testing.personas.PersonaDefinition,
        ctxOverride: Context? = null,
        size: Int = 20,
        verify: (
            com.prathyushin.musicgallery.recommendation.ondevice.RecoDao,
            com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine,
            List<Pair<com.prathyushin.musicgallery.recommendation.ondevice.Candidate, com.prathyushin.musicgallery.recommendation.ondevice.RecommendationExplanation>>
        ) -> T
    ): T = ListeningSimulator.withIsolatedLab { dao, engine ->
        val catalog = CatalogGenerator.generate(
            size = persona.catalogSize,
            seed = persona.seed,
            cachedRemoteCount = persona.connectivity.cachedRemoteCount,
            unavailableCatalogs = persona.connectivity.unavailableCatalogs,
            metadataPoor = persona.metadataPoor
        )
        val history = ListeningSimulator.generateHistory(persona, catalog)
        ListeningSimulator.replayIntoDao(dao, persona, history)
        val eligible = catalog.filter { it.isAvailable }.map { it.toCandidate() }
        val ctx = ctxOverride ?: Context(
            hour = persona.context.activeHours.first,
            weather = persona.context.weather,
            mood = persona.context.preferredMood,
            lastTrackId = history.lastOrNull { !it.event.earlySkip }?.track?.id,
            dayEpoch = 61L
        )
        val ranked = engine.rankWithExplanations(
            cands = eligible,
            ctx = ctx,
            size = size,
            onlineMix = persona.connectivity.onlineMix,
            offlineOnly = persona.connectivity.offlineOnly
        )
        val ids = ranked.map { it.first.id }
        assertEquals("No duplicate track IDs allowed", ids.size, ids.toSet().size)
        assertTrue("All scores must be finite", ranked.all { it.second.totalScore.isFinite() })
        if (eligible.isNotEmpty()) {
            assertTrue("Queue must not be empty when eligible candidates exist", ranked.isNotEmpty())
        }
        verify(dao, engine, ranked)
    }

    private fun runPersona(
        persona: com.prathyushin.musicgallery.recommendation.testing.personas.PersonaDefinition,
        ctxOverride: Context? = null,
        size: Int = 20
    ) = ListeningSimulator.withIsolatedLab { dao, engine ->
        val catalog = CatalogGenerator.generate(
            size = persona.catalogSize,
            seed = persona.seed,
            cachedRemoteCount = persona.connectivity.cachedRemoteCount,
            unavailableCatalogs = persona.connectivity.unavailableCatalogs,
            metadataPoor = persona.metadataPoor
        )
        val history = ListeningSimulator.generateHistory(persona, catalog)
        ListeningSimulator.replayIntoDao(dao, persona, history)
        val eligible = catalog.filter { it.isAvailable }.map { it.toCandidate() }
        val ctx = ctxOverride ?: Context(
            hour = persona.context.activeHours.first,
            weather = persona.context.weather,
            mood = persona.context.preferredMood,
            lastTrackId = history.lastOrNull { !it.event.earlySkip }?.track?.id,
            dayEpoch = 61L
        )
        val ranked = engine.rankWithExplanations(
            cands = eligible,
            ctx = ctx,
            size = size,
            onlineMix = persona.connectivity.onlineMix,
            offlineOnly = persona.connectivity.offlineOnly
        )
        // Universal invariants (Section 6.1)
        val ids = ranked.map { it.first.id }
        assertEquals("No duplicate track IDs allowed", ids.size, ids.toSet().size)
        assertTrue("All scores must be finite", ranked.all { it.second.totalScore.isFinite() })
        if (eligible.isNotEmpty()) {
            assertTrue("Queue must not be empty when eligible candidates exist", ranked.isNotEmpty())
        }
        Triple(dao, engine, ranked)
    }

    @Test
    fun persona01_coldStartNewcomer_blendsLocalListenBrainzAndCcNearTarget() {
        withPersonaLab(PersonaRegistry.coldStartNewcomer, size = 20) { dao, _, ranked ->
            assertEquals(0, dao.totalEvents())
            val cands = ranked.map { it.first }
            val remoteCount = cands.count { it.source != Source.LOCAL }
            assertTrue("Cold-start remote share should be >= 30% (got $remoteCount/20)", remoteCount >= 6)
            assertTrue(cands.any { it.source == Source.LOCAL })
            assertTrue(cands.any { it.source == Source.LISTENBRAINZ })
            assertTrue(cands.any { it.source == Source.CC })
        }
    }

    @Test
    fun persona02_malayalamFilmFan_retainsMalayalamDominanceWithArtistDiversity() {
        val (_, _, ranked) = runPersona(PersonaRegistry.malayalamFilmSongFan, size = 15)
        val top10 = ranked.take(10).map { it.first }
        val mlCount = top10.count { it.language == "ml" }
        assertTrue("Malayalam should remain prominent in top 10 (got $mlCount)", mlCount >= 4)
        top10.windowed(2).forEach { (a, b) ->
            assertNotEquals("No consecutive artist repeat expected", a.artist, b.artist)
        }
    }

    @Test
    fun persona03_carnaticHindustaniListener_respectsTraditionAndLowEnergy() {
        val (_, _, ranked) = runPersona(PersonaRegistry.carnaticHindustaniListener, size = 15)
        val top10 = ranked.take(10).map { it.first }
        val avgEnergy = top10.map { it.energy }.average()
        assertTrue("Classical listener should not suffer high-energy pop bias (avgEnergy=$avgEnergy)", avgEnergy < 0.65)
        assertTrue("Tradition-tagged tracks should surface in top 10", top10.any { it.tradition != null })
    }

    @Test
    fun persona04_nightOwl_learnsLowEnergyLateNightSlot() {
        val (_, _, ranked) = runPersona(
            PersonaRegistry.nightOwl,
            ctxOverride = Context(hour = 23, dayEpoch = 61L),
            size = 10
        )
        val avgEnergy = ranked.map { it.first.energy }.average()
        assertTrue("Night owl recommendations at 23:00 should stay calm (avgEnergy=$avgEnergy)", avgEnergy < 0.55)
    }

    @Test
    fun persona05_gymUser_workoutMoodOverridesTimeOfDay() {
        // Even at 23:00 (normally low energy 0.25), Mood.WORKOUT must push high-energy tracks
        val (_, _, ranked) = runPersona(
            PersonaRegistry.gymUser,
            ctxOverride = Context(hour = 23, mood = Mood.WORKOUT, dayEpoch = 61L),
            size = 10
        )
        val avgEnergy = ranked.map { it.first.energy }.average()
        assertTrue("WORKOUT mood must override night-time energy target (avgEnergy=$avgEnergy)", avgEnergy >= 0.60)
    }

    @Test
    fun persona06_skipper_skipPenaltiesInfluenceRankingWithoutEmptyingQueue() {
        withPersonaLab(PersonaRegistry.skipper, size = 15) { _, engine, ranked ->
            assertEquals(15, ranked.size)
            val cands = ranked.map { it.first }
            val skippedArtist = cands.first().artist
            val session = SessionState(
                skipStreak = 2,
                skipped = listOf(cands.first(), cands.first())
            )
            val reranked = engine.rerankTail(cands, Context(hour = 18), session, keep = 0)
            assertFalse(
                "After two skips of $skippedArtist, it should drop out of the immediate next positions",
                reranked.take(3).any { it.artist.equals(skippedArtist, ignoreCase = true) }
            )
        }
    }

    @Test
    fun persona07_repeatLover_penaltiesAndExplorePreventLoopingQueue() {
        val (_, _, ranked) = runPersona(PersonaRegistry.repeatLover, size = 15)
        val uniqueArtists = ranked.map { it.first.artist }.toSet().size
        assertTrue("Repeat lover should still receive diverse queue (uniqueArtists=$uniqueArtists)", uniqueArtists >= 6)
    }

    @Test
    fun persona08_multilingualMixer_respectsLanguageRunCapWithoutDominantLanguage() {
        val (_, _, ranked) = runPersona(PersonaRegistry.multilingualMixer, size = 16)
        val langs = ranked.mapNotNull { it.first.language }.toSet()
        assertTrue("Multilingual mixer should see multiple languages (got $langs)", langs.size >= 3)
    }

    @Test
    fun persona09_rainMoodUser_appliesWeatherContextFit() {
        val (_, _, ranked) = runPersona(
            PersonaRegistry.rainMoodUser,
            ctxOverride = Context(hour = 18, weather = Weather.RAIN, mood = null, dayEpoch = 61L),
            size = 10
        )
        val avgEnergy = ranked.map { it.first.energy }.average()
        assertTrue("Rain weather context should bias toward calmer tracks (avgEnergy=$avgEnergy)", avgEnergy < 0.60)
    }

    @Test
    fun persona10_importedPlaylistUser_seedTasteDoesNotBypassColdStart() {
        withPersonaLab(PersonaRegistry.importedPlaylistUser, size = 20) { dao, _, ranked ->
            assertEquals("seedTaste must not fabricate play_events rows", 0, dao.totalEvents())
            val firstAlpha = ranked.first().second.alpha
            assertEquals("Cold-start alpha must remain 0.0 after seedTaste-only", 0.0, firstAlpha, 0.001)
            val remoteCount = ranked.count { it.first.source != Source.LOCAL }
            assertTrue("Cold-start remote blend must stay active (got $remoteCount/20)", remoteCount >= 6)
        }
    }

    @Test
    fun persona11_offlineOnly_returnsLocalAndCachedWithoutCrashOrEmptyQueue() {
        val (_, _, ranked) = runPersona(PersonaRegistry.offlineOnly, size = 20)
        assertTrue(ranked.isNotEmpty())
        assertTrue(
            "Offline-only queue must contain only local or cached tracks",
            ranked.all { it.first.source == Source.LOCAL || it.first.isCached }
        )
    }

    @Test
    fun persona12_moodSwitcher_rerankTailPreservesCurrentTrackAndAdaptsToWorkout() {
        withPersonaLab(PersonaRegistry.moodSwitcher, size = 15) { _, engine, ranked ->
            val catalog = CatalogGenerator.generate(size = 200, seed = PersonaRegistry.moodSwitcher.seed)
            val currentPlaying = ranked.first().first
            val upcoming = listOf(currentPlaying) + catalog.map { it.toCandidate() }.filter { it.id != currentPlaying.id }.take(24)

            val reranked = engine.rerankTail(
                upcoming = upcoming,
                ctx = Context(hour = 19, mood = Mood.WORKOUT, dayEpoch = 61L),
                session = SessionState(recent = listOf(currentPlaying)),
                keep = 1
            )
            assertEquals("Currently playing head track must stay intact", currentPlaying.id, reranked.first().id)
            val tailEnergy = reranked.drop(1).take(6).map { it.energy }.average()
            assertTrue("Reranked tail after switching to WORKOUT should shift to higher energy ($tailEnergy)", tailEnergy >= 0.55)
        }
    }
}
