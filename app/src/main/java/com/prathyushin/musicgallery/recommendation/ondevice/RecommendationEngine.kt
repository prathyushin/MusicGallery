package com.prathyushin.musicgallery.recommendation.ondevice

import androidx.media3.common.Player
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

enum class Source { LOCAL, LISTENBRAINZ, CC, YOUTUBE_CLIENT }
enum class Weather { CLEAR, RAIN, HOT, COLD }
enum class Mood(val energy: Float) { CALM(0.2f), FOCUS(0.45f), UPBEAT(0.7f), WORKOUT(0.9f) }

data class Candidate(
    val id: String,
    val artist: String,
    val album: String? = null,
    val language: String? = null,
    val tradition: String? = null,
    val energy: Float = 0.5f,
    val source: Source = Source.LOCAL,
    val catalogId: String? = null,
    val isCached: Boolean = false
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
    energy: Float = 0.5f,
    isCached: Boolean = false
): Candidate {
    val mappedSource = when (val src = source) {
        is TrackSource.OpenCatalog -> when (src.providerId.uppercase()) {
            "LISTENBRAINZ" -> Source.LISTENBRAINZ
            "YT_CLIENT", "YOUTUBE_CLIENT", "YOUTUBE_MUSIC" -> Source.YOUTUBE_CLIENT
            else -> Source.CC
        }
        is TrackSource.PluginStream -> Source.CC
        is TrackSource.SelfHosted -> Source.LOCAL
        is TrackSource.LocalFile, is TrackSource.PodcastEpisodeSource, null -> {
            if (contentUri?.startsWith("yt-sandbox://", ignoreCase = true) == true ||
                stableTrackKey.startsWith("youtube_music:", ignoreCase = true) ||
                stableTrackKey.startsWith("yt:", ignoreCase = true)
            ) Source.YOUTUBE_CLIENT else Source.LOCAL
        }
    }
    val mappedCatalogId = when (val src = source) {
        is TrackSource.OpenCatalog -> src.providerId.lowercase()
        is TrackSource.SelfHosted -> src.protocol.lowercase()
        is TrackSource.PluginStream -> "plugin:${src.pluginId.lowercase()}"
        is TrackSource.PodcastEpisodeSource -> "podcast"
        is TrackSource.LocalFile, null -> "local"
    }
    return Candidate(
        id = stableTrackKey.ifBlank { id.toString() },
        artist = artist,
        album = album.takeIf { it.isNotBlank() },
        language = language,
        tradition = tradition,
        energy = energy.coerceIn(0f, 1f),
        source = mappedSource,
        catalogId = mappedCatalogId,
        isCached = isCached || mappedSource == Source.LOCAL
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
            Source.YOUTUBE_CLIENT -> 0.85
        }
        // Cold start: personal terms fade in with history; context + explore carry the rest.
        return (alpha * personal + (0.20 + 0.5 * (1.0 - alpha)) * contextFit(c, ctx) +
            0.10 * explore(c.id, ctx.dayEpoch) - repeatPen) * prior
    }

    fun explain(
        c: Candidate,
        ctx: Context,
        sig: TrackSignal?,
        tw: Map<String, Double>,
        cooc: Map<String, Int>,
        alpha: Double
    ): RecommendationExplanation {
        val coocMax = cooc.values.maxOrNull()?.toDouble()?.coerceAtLeast(1.0) ?: 1.0
        val co = (cooc[c.id] ?: 0) / coocMax
        val aff = affinity(sig)
        val t = taste(c, ctx, tw)
        val cf = contextFit(c, ctx)
        val exp = explore(c.id, ctx.dayEpoch)
        val repeatPen = sig?.let {
            val hrs = (now() - it.lastPlayed) / 3_600_000.0
            if (it.plays > 0 && hrs in 0.0..6.0) 0.4 * (1.0 - hrs / 6.0) else 0.0
        } ?: 0.0
        val prior = when (c.source) {
            Source.LOCAL -> 1.0
            Source.LISTENBRAINZ -> 0.9
            Source.CC -> 0.8
            Source.YOUTUBE_CLIENT -> 0.85
        }
        val personal = 0.30 * aff + 0.25 * t + 0.15 * co
        val total = (alpha * personal + (0.20 + 0.5 * (1.0 - alpha)) * cf + 0.10 * exp - repeatPen) * prior
        val reason = when {
            alpha < 0.25 -> "cold_start_context_explore"
            aff >= 0.35 && aff >= t -> "familiar_affinity"
            co >= 0.5 -> "session_continuity"
            t >= 0.25 -> "taste_match"
            cf >= 0.8 -> "context_fit"
            else -> "exploration"
        }
        return RecommendationExplanation(
            trackId = c.id,
            source = c.source,
            catalogId = c.catalogId,
            totalScore = total,
            affinityScore = aff,
            tasteScore = t,
            coocScore = co,
            contextFitScore = cf,
            exploreScore = exp,
            repeatPenalty = repeatPen,
            sourcePrior = prior,
            alpha = alpha,
            reason = reason
        )
    }

    companion object {
        const val REMOTE_PLAY_MIN_COMPLETION = 0.35f
        const val REMOTE_PLAY_MIN_LISTENED_MS = 30_000L

        /**
         * Counts a remote track as a real play only when the user listens past the threshold
         * so a quickly skipped stream never pollutes taste vectors.
         */
        fun countsAsRealPlay(
            isRemote: Boolean,
            completion: Float,
            listenedMs: Long = 0L,
            earlySkip: Boolean = false
        ): Boolean {
            if (!isRemote) return true
            if (earlySkip) return false
            return completion >= REMOTE_PLAY_MIN_COMPLETION || listenedMs >= REMOTE_PLAY_MIN_LISTENED_MS
        }
    }
}

/**
 * Inspectable debug/test explanation for why a recommendation was scored and selected.
 * Intended for debug laboratory and offline evaluation reports; never log raw user history in production.
 */
data class RecommendationExplanation(
    val trackId: String,
    val source: Source,
    val catalogId: String?,
    val totalScore: Double,
    val affinityScore: Double,
    val tasteScore: Double,
    val coocScore: Double,
    val contextFitScore: Double,
    val exploreScore: Double,
    val repeatPenalty: Double,
    val sourcePrior: Double,
    val alpha: Double,
    val reason: String
)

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
        size: Int = 30,
        onlineMix: Double = 0.0,
        offlineOnly: Boolean = false,
        maxPerCatalogShare: Double = DEFAULT_MAX_PER_CATALOG_SHARE
    ): List<Candidate> {
        if (cands.isEmpty()) return emptyList()
        val eligible = if (offlineOnly) {
            cands.filter { it.source == Source.LOCAL || it.isCached }
        } else {
            cands
        }
        if (eligible.isEmpty()) return emptyList()
        val a = alpha()
        val sigs = dao.signals(eligible.map { it.id })
        val tw = dao.taste(eligible.flatMap { it.features(slotOf(ctx.hour)) })
        val cooc = ctx.lastTrackId?.let(dao::coocFrom).orEmpty()
        val base = eligible.associateWith { scorer.score(it, ctx, sigs[it.id], tw, cooc, a) }
        return selectWithQuota(
            base = base,
            session = session,
            alpha = a,
            size = size,
            onlineMix = onlineMix,
            offlineOnly = offlineOnly,
            maxPerCatalogShare = maxPerCatalogShare
        )
    }

    /**
     * Ranks candidates and returns paired debug/test [RecommendationExplanation] breakdowns
     * using the exact production scoring and quota selection path.
     */
    fun rankWithExplanations(
        cands: List<Candidate>,
        ctx: Context,
        session: SessionState = SessionState(),
        size: Int = 30,
        onlineMix: Double = 0.0,
        offlineOnly: Boolean = false,
        maxPerCatalogShare: Double = DEFAULT_MAX_PER_CATALOG_SHARE
    ): List<Pair<Candidate, RecommendationExplanation>> {
        if (cands.isEmpty()) return emptyList()
        val eligible = if (offlineOnly) {
            cands.filter { it.source == Source.LOCAL || it.isCached }
        } else {
            cands
        }
        if (eligible.isEmpty()) return emptyList()
        val a = alpha()
        val sigs = dao.signals(eligible.map { it.id })
        val tw = dao.taste(eligible.flatMap { it.features(slotOf(ctx.hour)) })
        val cooc = ctx.lastTrackId?.let(dao::coocFrom).orEmpty()
        val explanations = eligible.associateWith { scorer.explain(it, ctx, sigs[it.id], tw, cooc, a) }
        val base = explanations.mapValues { it.value.totalScore }
        val ranked = selectWithQuota(
            base = base,
            session = session,
            alpha = a,
            size = size,
            onlineMix = onlineMix,
            offlineOnly = offlineOnly,
            maxPerCatalogShare = maxPerCatalogShare
        )
        return ranked.map { cand -> cand to explanations.getValue(cand) }
    }

    /** Call when skipStreak >= 2 or mood/weather changed. Keeps [keep] head items intact. */
    fun rerankTail(
        upcoming: List<Candidate>,
        ctx: Context,
        session: SessionState,
        keep: Int = 1,
        onlineMix: Double = 0.0,
        offlineOnly: Boolean = false
    ): List<Candidate> {
        if (upcoming.size <= keep) return upcoming
        val head = upcoming.take(keep)
        val tail = upcoming.drop(keep)
        val ranked = rank(
            cands = tail,
            ctx = ctx,
            session = session.copy(recent = session.recent + head),
            size = tail.size,
            onlineMix = onlineMix,
            offlineOnly = offlineOnly
        )
        return head + ranked
    }

    fun shouldRerank(session: SessionState, modeChanged: Boolean): Boolean =
        modeChanged || session.skipStreak >= 2

    /**
     * Production track-level ranking bridge: maps MusicGallery [Track] items into [Candidate]s,
     * scores and sequences them via [rank] using live [RecoDao] taste/co-occurrence/signal state,
     * and returns the ordered [Track] list without dropping unmapped items.
     */
    fun rankTracksForQueue(
        tracks: List<Track>,
        ctx: Context,
        session: SessionState = SessionState(),
        size: Int = tracks.size,
        onlineMix: Double = 0.65,
        offlineOnly: Boolean = false,
        languageDetector: (Track) -> String? = { null },
        energyEstimator: (Track) -> Float = { 0.5f }
    ): List<Track> {
        if (tracks.isEmpty() || size <= 0) return emptyList()
        val byKey = LinkedHashMap<String, Track>(tracks.size)
        val candidates = ArrayList<Candidate>(tracks.size)
        for (t in tracks) {
            val key = t.resolvedStableKey()
            if (byKey.putIfAbsent(key, t) == null) {
                candidates += t.toRecoCandidate(
                    language = languageDetector(t),
                    energy = energyEstimator(t)
                ).copy(id = key)
            }
        }
        val ranked = rank(
            cands = candidates,
            ctx = ctx,
            session = session,
            size = size.coerceAtMost(candidates.size),
            onlineMix = onlineMix,
            offlineOnly = offlineOnly
        )
        return ranked.mapNotNull { byKey[it.id] }
    }

    private fun selectWithQuota(
        base: Map<Candidate, Double>,
        session: SessionState,
        alpha: Double,
        size: Int,
        onlineMix: Double = 0.0,
        offlineOnly: Boolean = false,
        maxPerCatalogShare: Double = DEFAULT_MAX_PER_CATALOG_SHARE
    ): List<Candidate> {
        val coldStartRemote = 0.1 + 0.4 * (1.0 - alpha)
        val remoteShare = if (offlineOnly) {
            0.0
        } else {
            max(coldStartRemote, onlineMix.coerceIn(0.0, 1.0)).coerceIn(0.0, 1.0)
        }
        val pools = base.keys.groupBy { it.source }.mapValues { it.value.toMutableList() }.toMutableMap()
        val hasYt = pools[Source.YOUTUBE_CLIENT]?.isNotEmpty() == true
        val share = if (hasYt) {
            mapOf(
                Source.LOCAL to (1.0 - remoteShare),
                Source.LISTENBRAINZ to (remoteShare * 0.35),
                Source.CC to (remoteShare * 0.30),
                Source.YOUTUBE_CLIENT to (remoteShare * 0.35)
            )
        } else {
            mapOf(
                Source.LOCAL to (1.0 - remoteShare),
                Source.LISTENBRAINZ to (remoteShare * 0.6),
                Source.CC to (remoteShare * 0.4)
            )
        }
        val taken = Source.entries.associateWith { 0 }.toMutableMap()
        val takenByCatalog = HashMap<String, Int>()
        val targetRemoteSlots = max(1, ceil(size * remoteShare).toInt())
        val perCatalogCap = max(2, ceil(targetRemoteSlots * maxPerCatalogShare.coerceIn(0.15, 1.0)).toInt())
        val out = ArrayList<Candidate>()
        val history = ArrayList(session.recent)
        while (out.size < size && pools.values.any { it.isNotEmpty() }) {
            val availableSources = pools.filter { it.value.isNotEmpty() }.keys
            val src = availableSources
                .maxByOrNull { (share[it] ?: 0.0) * (out.size + 1) - taken.getValue(it) } ?: break
            val pool = pools.getValue(src)
            val eligibleInPool = if (src != Source.LOCAL) {
                val underCap = pool.filter { cand ->
                    val cat = cand.catalogId?.lowercase()
                    cat == null || (takenByCatalog[cat] ?: 0) < perCatalogCap
                }
                if (underCap.isNotEmpty()) underCap else pool
            } else {
                pool
            }
            val pick = eligibleInPool
                .maxByOrNull { adjusted(it, base.getValue(it), history, session) } ?: break
            pool.remove(pick)
            out += pick
            history += pick
            taken[src] = taken.getValue(src) + 1
            if (src != Source.LOCAL) {
                pick.catalogId?.lowercase()?.let { cat ->
                    takenByCatalog[cat] = (takenByCatalog[cat] ?: 0) + 1
                }
            }
        }
        return out
    }

    companion object {
        const val DEFAULT_MAX_PER_CATALOG_SHARE = 0.40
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
