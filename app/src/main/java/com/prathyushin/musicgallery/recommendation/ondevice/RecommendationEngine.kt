package com.prathyushin.musicgallery.recommendation.ondevice

import androidx.media3.common.Player
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.tanh

enum class Source { LOCAL, LISTENBRAINZ, CC }
enum class Weather { CLEAR, RAIN, HOT, COLD }
enum class Mood(val energy: Float) { CALM(0.2f), FOCUS(0.45f), UPBEAT(0.7f), WORKOUT(0.9f) }

data class Candidate(
    val id: String,
    val artist: String,
    val album: String? = null,
    val language: String? = null,
    val tradition: String? = null,
    val energy: Float = 0.5f,
    val source: Source = Source.LOCAL
) {
    fun features(slot: String): List<String> = buildList {
        add("artist:${artist.lowercase()}")
        language?.let { add("lang:$it") }
        tradition?.let { add("trad:$it") }
        add("eb:${energyBucket(energy)}")
        add("slot:$slot|eb:${energyBucket(energy)}")
    }
}

/**
 * Bridge mapper from MusicGallery [Track] models onto recommendation [Candidate] items.
 * Defaults unknown energy to 0.5f per cold-start spec until RMS analysis runs post-cache/play.
 */
fun Track.toRecoCandidate(
    language: String? = null,
    tradition: String? = null,
    energy: Float = 0.5f
): Candidate {
    val mappedSource = when (val src = source) {
        is TrackSource.OpenCatalog -> when (src.providerId.uppercase()) {
            "LISTENBRAINZ" -> Source.LISTENBRAINZ
            else -> Source.CC
        }
        is TrackSource.PluginStream -> Source.CC
        is TrackSource.SelfHosted -> Source.LOCAL
        is TrackSource.LocalFile, is TrackSource.PodcastEpisodeSource, null -> Source.LOCAL
    }
    return Candidate(
        id = stableTrackKey.ifBlank { id.toString() },
        artist = artist,
        album = album.takeIf { it.isNotBlank() },
        language = language,
        tradition = tradition,
        energy = energy.coerceIn(0f, 1f),
        source = mappedSource
    )
}

data class Context(
    val hour: Int,
    val weather: Weather = Weather.CLEAR,
    val mood: Mood? = null,
    val lastTrackId: String? = null,
    val dayEpoch: Long = 0L
)

fun energyBucket(e: Float): Int = (e.coerceIn(0f, 0.999f) * 5).toInt()

fun slotOf(hour: Int): String = when (hour) {
    in 5..10 -> "morning"
    in 11..15 -> "midday"
    in 16..20 -> "evening"
    else -> "night"
}

class Scorer(private val now: () -> Long = System::currentTimeMillis) {

    fun reward(completion: Float, earlySkip: Boolean, replay: Boolean): Double =
        0.6 * completion - (if (earlySkip) 0.8 else 0.0) + (if (replay) 0.4 else 0.0)

    fun affinity(s: TrackSignal?): Double {
        if (s == null || s.plays == 0) return 0.0
        return (s.rewardSum / s.plays) * s.plays / (s.plays + 3.0)
    }

    fun targetEnergy(ctx: Context): Float {
        ctx.mood?.let { return it.energy }
        val base = when (slotOf(ctx.hour)) {
            "morning" -> 0.5f
            "midday" -> 0.65f
            "evening" -> 0.55f
            else -> 0.25f
        }
        val w = when (ctx.weather) {
            Weather.RAIN -> -0.15f
            Weather.HOT -> 0.1f
            Weather.COLD -> -0.05f
            else -> 0f
        }
        return (base + w).coerceIn(0f, 1f)
    }

    fun contextFit(c: Candidate, ctx: Context): Double = 1.0 - abs(c.energy - targetEnergy(ctx))

    fun taste(c: Candidate, ctx: Context, w: Map<String, Double>): Double {
        val f = c.features(slotOf(ctx.hour))
        val coef = listOf(1.0, 0.6, 0.6, 0.4, 0.5)
        var sum = 0.0
        var norm = 0.0
        f.forEachIndexed { i, k ->
            val cf = coef.getOrElse(i) { 0.4 }
            sum += cf * (w[k] ?: 0.0)
            norm += cf
        }
        return if (norm == 0.0) 0.0 else tanh(3.0 * sum / norm)
    }

    fun explore(id: String, day: Long): Double = ((id.hashCode() xor day.hashCode()) and 0xFF) / 255.0

    fun score(
        c: Candidate,
        ctx: Context,
        sig: TrackSignal?,
        tw: Map<String, Double>,
        cooc: Map<String, Int>,
        alpha: Double
    ): Double {
        val coocMax = cooc.values.maxOrNull()?.toDouble()?.coerceAtLeast(1.0) ?: 1.0
        val co = (cooc[c.id] ?: 0) / coocMax
        val personal = 0.30 * affinity(sig) + 0.25 * taste(c, ctx, tw) + 0.15 * co
        val repeatPen = sig?.let {
            val hrs = (now() - it.lastPlayed) / 3_600_000.0
            if (it.plays > 0 && hrs in 0.0..6.0) 0.4 * (1.0 - hrs / 6.0) else 0.0
        } ?: 0.0
        val prior = when (c.source) {
            Source.LOCAL -> 1.0
            Source.LISTENBRAINZ -> 0.9
            Source.CC -> 0.8
        }
        // Cold start: personal terms fade in with history; context + explore carry the rest.
        return (alpha * personal + (0.20 + 0.5 * (1.0 - alpha)) * contextFit(c, ctx) +
            0.10 * explore(c.id, ctx.dayEpoch) - repeatPen) * prior
    }
}

data class SessionState(
    val recent: List<Candidate> = emptyList(),
    val skipStreak: Int = 0,
    val skipped: List<Candidate> = emptyList()
)

class RecommendationEngine(
    private val dao: RecoDao,
    private val scorer: Scorer = Scorer(),
    private val artistWindow: Int = 4,
    private val maxLangRun: Int = 3
) {
    private fun alpha(): Double = min(1.0, dao.totalEvents() / 40.0)

    fun rank(
        cands: List<Candidate>,
        ctx: Context,
        session: SessionState = SessionState(),
        size: Int = 30
    ): List<Candidate> {
        if (cands.isEmpty()) return emptyList()
        val a = alpha()
        val sigs = dao.signals(cands.map { it.id })
        val tw = dao.taste(cands.flatMap { it.features(slotOf(ctx.hour)) })
        val cooc = ctx.lastTrackId?.let(dao::coocFrom).orEmpty()
        val base = cands.associateWith { scorer.score(it, ctx, sigs[it.id], tw, cooc, a) }
        return selectWithQuota(base, session, a, size)
    }

    /** Call when skipStreak >= 2 or mood/weather changed. Keeps [keep] head items intact. */
    fun rerankTail(
        upcoming: List<Candidate>,
        ctx: Context,
        session: SessionState,
        keep: Int = 1
    ): List<Candidate> {
        if (upcoming.size <= keep) return upcoming
        val head = upcoming.take(keep)
        val tail = upcoming.drop(keep)
        val ranked = rank(tail, ctx, session.copy(recent = session.recent + head), tail.size)
        return head + ranked
    }

    fun shouldRerank(session: SessionState, modeChanged: Boolean): Boolean =
        modeChanged || session.skipStreak >= 2

    private fun selectWithQuota(
        base: Map<Candidate, Double>,
        session: SessionState,
        alpha: Double,
        size: Int
    ): List<Candidate> {
        val remoteShare = 0.1 + 0.4 * (1.0 - alpha)
        val share = mapOf(
            Source.LOCAL to (1.0 - remoteShare),
            Source.LISTENBRAINZ to (remoteShare * 0.6),
            Source.CC to (remoteShare * 0.4)
        )
        val pools = base.keys.groupBy { it.source }.mapValues { it.value.toMutableList() }.toMutableMap()
        val taken = Source.entries.associateWith { 0 }.toMutableMap()
        val out = ArrayList<Candidate>()
        val history = ArrayList(session.recent)
        while (out.size < size && pools.values.any { it.isNotEmpty() }) {
            val src = pools.filter { it.value.isNotEmpty() }.keys
                .maxByOrNull { (share[it] ?: 0.0) * (out.size + 1) - taken.getValue(it) } ?: break
            val pick = pools.getValue(src)
                .maxByOrNull { adjusted(it, base.getValue(it), history, session) } ?: break
            pools.getValue(src).remove(pick)
            out += pick
            history += pick
            taken[src] = taken.getValue(src) + 1
        }
        return out
    }

    private fun adjusted(
        c: Candidate,
        s: Double,
        history: List<Candidate>,
        session: SessionState
    ): Double {
        var v = s
        val recent = history.takeLast(artistWindow)
        val lastMatchIndex = recent.indexOfLast { it.artist.equals(c.artist, ignoreCase = true) }
        if (lastMatchIndex >= 0) {
            val distance = recent.size - lastMatchIndex // 1 = immediately previous
            val decay = ((artistWindow - distance + 1).toDouble() / artistWindow.toDouble()).coerceIn(0.25, 1.0)
            v -= 1.0 * decay
        }
        var run = 0
        for (h in history.asReversed()) {
            if (h.language != null && h.language == c.language) run++ else break
        }
        if (run >= maxLangRun) v -= 0.3
        val k = 0.3 + 0.2 * min(session.skipStreak, 3)
        session.skipped.takeLast(5).forEach { sk ->
            if (sk.artist.equals(c.artist, ignoreCase = true)) v -= k * 2.0
            if (sk.language != null && sk.language == c.language) v -= k * 0.3
            if (energyBucket(sk.energy) == energyBucket(c.energy)) v -= k * 0.3
        }
        return v
    }
}

/**
 * Media3 queue hook: keeps the currently playing item and the immediate next item intact,
 * re-scores the upcoming tail off the main thread, and atomically replaces queue items on Main.
 */
suspend fun maybeRerank(
    player: Player,
    engine: RecommendationEngine,
    ctx: Context,
    session: SessionState,
    modeChanged: Boolean,
    lookup: (String) -> Candidate?
) = withContext(Dispatchers.Default) {
    if (!engine.shouldRerank(session, modeChanged)) return@withContext
    val snapshot = withContext(Dispatchers.Main) {
        val cur = player.currentMediaItemIndex
        val from = cur + 1
        if (from >= player.mediaItemCount) return@withContext null
        val items = (from until player.mediaItemCount).map { player.getMediaItemAt(it) }
        Triple(cur, from, items)
    } ?: return@withContext

    val (cur, from, items) = snapshot
    val cands = items.mapNotNull { lookup(it.mediaId) }
    val order = engine.rerankTail(cands, ctx, session, keep = 1).map { it.id }
    val byId = items.associateBy { it.mediaId }
    val newItems = order.mapNotNull(byId::get)

    withContext(Dispatchers.Main) {
        if (player.currentMediaItemIndex == cur && newItems.size == items.size) {
            player.replaceMediaItems(from, from + items.size, newItems)
        }
    }
}
