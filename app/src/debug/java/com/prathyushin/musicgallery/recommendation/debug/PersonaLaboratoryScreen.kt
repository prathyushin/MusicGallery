package com.prathyushin.musicgallery.recommendation.debug

import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.Context
import com.prathyushin.musicgallery.recommendation.ondevice.Mood
import com.prathyushin.musicgallery.recommendation.ondevice.PlayEvent
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationExplanation
import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import com.prathyushin.musicgallery.recommendation.ondevice.Weather
import com.prathyushin.musicgallery.recommendation.ondevice.slotOf
import kotlin.random.Random

/**
 * Debug-only Synthetic Listener Laboratory (Spec Section 12).
 *
 * Lives strictly under `app/src/debug/java/` so it is completely excluded from public release APKs.
 * Runs every persona inside an isolated in-memory `SQLiteDatabase.create(null)` and never touches
 * real user listening history, cache, or analytics.
 */
data class DebugPersonaPreset(
    val id: String,
    val label: String,
    val primaryLang: String,
    val energyCenter: Float,
    val defaultMood: Mood? = null,
    val defaultWeather: Weather = Weather.CLEAR,
    val offlineOnly: Boolean = false,
    val initialPlays: Int = 40
)

private val DEBUG_PRESETS = listOf(
    DebugPersonaPreset("cold_start", "Cold-start", "ml", 0.50f, initialPlays = 0),
    DebugPersonaPreset("malayalam_fan", "Malayalam Fan", "ml", 0.55f, initialPlays = 60),
    DebugPersonaPreset("classical", "Carnatic / Classical", "ta", 0.22f, defaultMood = Mood.CALM, initialPlays = 50),
    DebugPersonaPreset("gym", "Gym Workout", "en", 0.88f, defaultMood = Mood.WORKOUT, initialPlays = 50),
    DebugPersonaPreset("rain", "Rain Mood", "ml", 0.25f, defaultMood = Mood.CALM, defaultWeather = Weather.RAIN, initialPlays = 45),
    DebugPersonaPreset("offline", "Offline Only", "ml", 0.50f, offlineOnly = true, initialPlays = 35)
)

@Composable
fun PersonaLaboratoryScreen(
    onBack: () -> Unit = {}
) {
    var selectedPreset by remember { mutableStateOf(DEBUG_PRESETS.first()) }
    var seed by remember { mutableIntStateOf(42) }
    var simulatedDay by remember { mutableIntStateOf(1) }
    var selectedMood by remember { mutableStateOf<Mood?>(null) }
    var selectedWeather by remember { mutableStateOf(Weather.CLEAR) }
    var offlineOnly by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    // Isolated throwaway in-memory database — never touches real user state
    val labDb = remember(selectedPreset, seed) {
        SQLiteDatabase.create(null)
    }
    DisposableEffect(labDb) {
        onDispose { runCatching { labDb.close() } }
    }

    val dao = remember(labDb) { RecoDao(labDb).also { it.ensureSchema() } }
    val scorer = remember { Scorer() }
    val engine = remember(dao, scorer) { RecommendationEngine(dao, scorer) }

    val catalog = remember(seed) { buildDebugSyntheticCatalog(size = 120, seed = seed.toLong()) }

    // Replay initial history once per preset/seed into isolated DB
    remember(selectedPreset, seed) {
        selectedMood = selectedPreset.defaultMood
        selectedWeather = selectedPreset.defaultWeather
        offlineOnly = selectedPreset.offlineOnly
        simulatedDay = 1
        seedDebugHistory(dao, scorer, catalog, selectedPreset, seed.toLong())
        refreshTick++
    }

    val ranked: List<Pair<Candidate, RecommendationExplanation>> = remember(
        refreshTick, selectedMood, selectedWeather, offlineOnly, simulatedDay
    ) {
        engine.rankWithExplanations(
            cands = catalog,
            ctx = Context(
                hour = 18,
                weather = selectedWeather,
                mood = selectedMood,
                dayEpoch = simulatedDay.toLong()
            ),
            size = 20,
            onlineMix = if (offlineOnly) 0.0 else 0.25,
            offlineOnly = offlineOnly
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1015))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Persona Laboratory (Debug)",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Isolated in-memory DB · Events: ${dao.totalEvents()} · Day $simulatedDay · Seed $seed",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9EA6B8)
                )
            }
            OutlinedButton(onClick = onBack) {
                Text("Close")
            }
        }

        // Persona selector
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DEBUG_PRESETS.forEach { preset ->
                val active = preset.id == selectedPreset.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color(0xFF3A7AFE) else Color(0xFF15181F))
                        .clickable { selectedPreset = preset }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        // Mood & Offline controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf<Mood?>(null, Mood.CALM, Mood.FOCUS, Mood.UPBEAT, Mood.WORKOUT).forEach { m ->
                    val active = selectedMood == m
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) Color(0xFF2E9E6B) else Color(0xFF15181F))
                            .clickable { selectedMood = m }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(m?.name ?: "AUTO", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
            Text("Offline", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9EA6B8))
            Switch(checked = offlineOnly, onCheckedChange = { offlineOnly = it })
        }

        // Event injection & timeline controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    ranked.firstOrNull()?.first?.let { top ->
                        val slot = slotOf(18)
                        dao.record(
                            PlayEvent(
                                trackId = top.id,
                                ts = System.currentTimeMillis(),
                                completion = 1.0f,
                                earlySkip = false,
                                replay = true,
                                slot = slot,
                                features = top.features(slot),
                                prevTrackId = null,
                                isRemote = top.source != Source.LOCAL,
                                listenedMs = 180_000L
                            ),
                            scorer.reward(1.0f, earlySkip = false, replay = true)
                        )
                        refreshTick++
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Play #1")
            }
            OutlinedButton(
                onClick = {
                    ranked.firstOrNull()?.first?.let { top ->
                        val slot = slotOf(18)
                        dao.record(
                            PlayEvent(
                                trackId = top.id,
                                ts = System.currentTimeMillis(),
                                completion = 0.08f,
                                earlySkip = true,
                                replay = false,
                                slot = slot,
                                features = top.features(slot),
                                prevTrackId = null,
                                isRemote = top.source != Source.LOCAL,
                                listenedMs = 10_000L
                            ),
                            scorer.reward(0.08f, earlySkip = true, replay = false)
                        )
                        refreshTick++
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Skip #1")
            }
            OutlinedButton(
                onClick = {
                    simulatedDay += 7
                    dao.maintain(System.currentTimeMillis() + simulatedDay * 86_400_000L)
                    refreshTick++
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("+7 Days")
            }
        }

        Spacer(Modifier.height(2.dp))

        // Ranked recommendations with inspectable score explanations
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(ranked) { idx, (cand, exp) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF15181F))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${idx + 1}. ${cand.artist} · ${cand.id}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${"%.3f".format(exp.totalScore)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF6DA8FF)
                        )
                    }
                    Text(
                        text = "${cand.source.name} (${cand.catalogId ?: "local"}) · lang=${cand.language ?: "-"} · E=${"%.2f".format(cand.energy)} · ${exp.reason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9EA6B8)
                    )
                    Text(
                        text = "aff=${"%.2f".format(exp.affinityScore)} taste=${"%.2f".format(exp.tasteScore)} ctx=${"%.2f".format(exp.contextFitScore)} exp=${"%.2f".format(exp.exploreScore)} repPen=${"%.2f".format(exp.repeatPenalty)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF7B8599)
                    )
                }
            }
        }
    }
}

private fun buildDebugSyntheticCatalog(size: Int, seed: Long): List<Candidate> {
    val rng = Random(seed)
    val langs = listOf("ml", "hi", "ta", "en")
    val cats = listOf("audius", "jamendo", "archive", "ccmixter")
    return (0 until size).map { i ->
        val lang = langs[i % langs.size]
        val src = when {
            i % 10 < 6 -> Source.LOCAL
            i % 10 < 8 -> Source.LISTENBRAINZ
            else -> Source.CC
        }
        val cat = when (src) {
            Source.LOCAL -> "local"
            Source.LISTENBRAINZ -> "listenbrainz"
            Source.CC -> cats[i % cats.size]
            Source.YOUTUBE_CLIENT -> "youtube_music"
        }
        Candidate(
            id = "lab_${cat}_$i",
            artist = "Artist_${lang}_${i % 25}",
            language = lang,
            tradition = if (i % 6 == 0) "carnatic" else null,
            energy = (0.10f + rng.nextFloat() * 0.85f).coerceIn(0.05f, 0.98f),
            source = src,
            catalogId = cat,
            isCached = src == Source.LOCAL || i % 15 == 0
        )
    }
}

private fun seedDebugHistory(
    dao: RecoDao,
    scorer: Scorer,
    catalog: List<Candidate>,
    preset: DebugPersonaPreset,
    seed: Long
) {
    if (preset.initialPlays <= 0) return
    val rng = Random(seed)
    val matching = catalog.filter { it.language == preset.primaryLang }.ifEmpty { catalog }
    val slot = slotOf(18)
    val now = System.currentTimeMillis()
    repeat(preset.initialPlays) { idx ->
        val c = matching[rng.nextInt(matching.size)]
        val ts = now - (preset.initialPlays - idx) * 3_600_000L
        dao.record(
            PlayEvent(
                trackId = c.id,
                ts = ts,
                completion = 0.90f,
                earlySkip = false,
                replay = idx % 5 == 0,
                slot = slot,
                features = c.features(slot),
                prevTrackId = null,
                isRemote = c.source != Source.LOCAL,
                listenedMs = 180_000L
            ),
            scorer.reward(0.90f, earlySkip = false, replay = idx % 5 == 0)
        )
    }
}
