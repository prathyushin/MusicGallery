package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.FreeMusicMegaAggregator
import com.prathyushin.musicgallery.data.FunkwhaleCatalogClient
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.recommendation.ondevice.Context as RecoContext
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.SessionState as RecoSessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Mood cluster taxonomy used to prevent energy/BPM whiplash (e.g., high-BPM hip-hop
 * abruptly dropping into a sad piano ballad).
 */
enum class MoodCluster(
    val baseEnergy: Double,
    val baseValence: Double,
    val baseBpm: Int
) {
    HIGH_ENERGY_HYPE(0.86, 0.35, 136),
    UPBEAT_GROOVE(0.68, 0.55, 114),
    CHILL_MELODIC(0.44, 0.18, 90),
    SAD_EMOTIONAL(0.22, -0.65, 68),
    AMBIENT_SLEEP(0.14, 0.05, 62)
}

data class TrackVibeProfile(
    val energy: Double,
    val valence: Double,
    val estimatedBpm: Int,
    val cluster: MoodCluster
)

data class ListenerTasteProfile(
    val preferredClusters: Set<MoodCluster>,
    val energyCenter: Double,
    val preferredLanguages: Set<String>,
    val topArtistsLower: Set<String>
)

/**
 * Endless hybrid queue engine for online/open-source playback.
 *
 * Designed to eliminate "enshittification" in streaming radio queues:
 *  1. Canonical composition fingerprinting strips derivative spam ("slowed + reverb", "8D",
 *     "bass boosted", "sped up", "ringtone", "DJ remix") so multiple knockoff versions of the
 *     same movie/viral song never flood the queue, preferring clean originals unless the user
 *     explicitly seeded a derivative style.
 *  2. 2D Energy x Valence Mood Engine + Hard Anti-Whiplash Guardrail prevents high-BPM hip-hop /
 *     hype tracks from abruptly colliding with sad/heartbreak ballads or sleep ambient tracks.
 *  3. Cluster-partitioned discovery seeds ensure endless refill queries stay locked to the active
 *     vibe & listener taste profile rather than pulling random mismatched genres.
 *  4. Live session momentum (completed plays vs. early skips), Indic/multilingual cultural affinity,
 *     circadian time-of-day shaping, and Maximal Marginal Relevance (MMR) DJ-flow sequencing.
 */
object HybridEndlessQueueEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "from", "feat", "ft", "official", "audio", "video",
        "music", "song", "track", "remix", "version", "mix", "edit", "live", "radio",
        "open", "audius", "stream", "cc", "by", "nc", "sa", "nd", "license", "unknown",
        "artist", "album", "free", "archive", "public", "domain", "original", "mp3", "hq", "hd"
    )

    private val DERIVATIVE_MODIFIERS = setOf(
        "slowed", "reverb", "sped", "speed", "nightcore", "8d", "3d", "16d", "bass", "boosted",
        "bassboost", "bassboosted", "lofi", "lo-fi", "remix", "flip", "mashup", "cover",
        "acoustic", "instrumental", "karaoke", "ringtone", "bgm", "whatsapp", "status",
        "edit", "mix", "bootleg", "dj", "extended", "radio", "official", "audio", "video",
        "full", "song", "hd", "hq", "4k", "lyrics", "lyric", "version", "ver", "clean",
        "explicit", "unplugged", "live", "reprise", "ost", "theme", "soundtrack", "score",
        "type", "beat", "beats", "shorts", "reel", "reels", "tiktok", "viral", "pitched"
    )

    private val SPAM_DERIVATIVE_MARKERS = setOf(
        "slowed", "reverb", "sped up", "speed up", "nightcore", "8d", "16d",
        "bass boosted", "bassboost", "ringtone", "whatsapp status", "dj remix", "tiktok"
    )

    private val HIGH_ENERGY_KEYWORDS = setOf(
        "hip", "hop", "hiphop", "rap", "trap", "drill", "phonk", "edm", "techno", "house",
        "rock", "metal", "punk", "mass", "kuthu", "bhangra", "party", "club", "gym",
        "workout", "banger", "hype", "bass", "rave", "dubstep", "dnb", "drum", "hardstyle",
        "dancehall", "reggaeton", "turbo", "fast", "rage", "gangsta", "freestyle", "cypher",
        "electro", "trance", "grime", "afrotrap", "energetic", "adrenaline", "beast"
    )

    private val UPBEAT_GROOVE_KEYWORDS = setOf(
        "pop", "funk", "disco", "dance", "groove", "afrobeats", "upbeat", "sunny", "summer",
        "synthpop", "retro", "happy", "swing", "boogie", "nu-disco", "tropical", "bright",
        "joy", "celebration", "festival", "vibe", "bounce", "synthwave"
    )

    private val SAD_EMOTIONAL_KEYWORDS = setOf(
        "sad", "heartbreak", "broken", "lonely", "cry", "crying", "tears", "pain", "melancholy",
        "somber", "emotional", "grief", "ballad", "hurt", "sorrow", "alone", "goodbye",
        "depressed", "gloom", "tragedy", "viraham", "dard", "bewafa", "sogam", "breakup",
        "missing", "regret", "mourn", "cryin", "heartache", "tearful", "blue", "melancholic"
    )

    private val AMBIENT_SLEEP_KEYWORDS = setOf(
        "ambient", "drone", "sleep", "rain", "meditation", "calm", "peaceful", "study",
        "lullaby", "binaural", "nature", "relax", "relaxing", "zen", "healing", "spa",
        "tranquil", "stillness", "soft piano", "deep sleep", "downtempo"
    )

    private val CHILL_MELODIC_KEYWORDS = setOf(
        "chill", "lofi", "soul", "rnb", "jazz", "acoustic", "melodic", "indie", "soft",
        "breeze", "romantic", "love", "evening", "dream", "chillwave", "bedroom", "mellow",
        "folk", "classical", "melody", "unplugged", "coffee", "sunset", "velvet"
    )

    // Cluster-partitioned discovery seeds so endless refill NEVER injects mismatched moods
    private val CLUSTER_DISCOVERY_SEEDS: Map<MoodCluster, List<String>> = mapOf(
        MoodCluster.HIGH_ENERGY_HYPE to listOf(
            "hip hop beats", "trap rap", "phonk bass", "electronic house", "melodic techno",
            "indie rock", "bhangra party", "drum and bass", "drill rap", "club dance"
        ),
        MoodCluster.UPBEAT_GROOVE to listOf(
            "indie pop", "retro funk", "nu disco groove", "synthwave", "deep house",
            "afrobeats groove", "pop vocal", "jazz groove", "electronic funk", "dance pop"
        ),
        MoodCluster.CHILL_MELODIC to listOf(
            "lofi chill", "soul rnb", "acoustic indie", "dream pop", "chillwave",
            "bedroom pop", "malayalam melody", "hindi acoustic", "jazz chill", "late night vibes"
        ),
        MoodCluster.SAD_EMOTIONAL to listOf(
            "sad acoustic", "emotional piano", "melancholy indie", "heartbreak ballad",
            "slow acoustic vocal", "somber strings", "emotional melody", "sad lofi"
        ),
        MoodCluster.AMBIENT_SLEEP to listOf(
            "ambient downtempo", "soft piano", "electronic ambient", "cinematic chill",
            "calm instrumental", "peaceful acoustic", "ambient soundscape", "study lofi"
        )
    )

    private val ROTATING_DISCOVERY_SEEDS = CLUSTER_DISCOVERY_SEEDS.values.flatten()

    // Real-time session feedback vectors (decayed in-memory momentum)
    private val sessionCompletedArtists = ConcurrentHashMap<String, Double>()
    private val sessionCompletedTokens = ConcurrentHashMap<String, Double>()
    private val sessionSkippedArtists = ConcurrentHashMap<String, Double>()
    private val sessionSkippedTokens = ConcurrentHashMap<String, Double>()

    internal fun computeRotatedOffset(pageIndex: Int, step: Int = 15, cycleWindow: Int = 240): Int {
        val safePage = pageIndex.coerceAtLeast(0)
        return (safePage * step) % cycleWindow
    }

    fun isOnlineTrack(track: Track): Boolean {
        if (track.id < 0L) return true
        val uri = track.contentUri.orEmpty()
        return uri.startsWith("http://", ignoreCase = true) ||
            uri.startsWith("https://", ignoreCase = true) ||
            uri.startsWith("mg-stream://", ignoreCase = true) ||
            uri.startsWith("mg://", ignoreCase = true)
    }

    fun isLiveRadioTrack(track: Track): Boolean {
        return track.album.equals("Live Radio", ignoreCase = true) ||
            track.folderName.equals("Live Radio", ignoreCase = true)
    }

    internal fun extractMeaningfulTokens(text: String): Set<String> {
        return text.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()
    }

    /**
     * Produces a canonical composition fingerprint by stripping parenthetical tags and derivative
     * edit modifiers ("slowed + reverb", "8D", "bass boosted", "DJ remix", "ringtone", etc.).
     * Two slightly altered uploads of the same film/viral song collapse to the exact same key.
     */
    fun canonicalCompositionKey(track: Track): String {
        val stripped = track.title
            .lowercase()
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^\\]]*\\]"), " ")
            .replace(Regex("\\{[^}]*\\}"), " ")
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
        val coreTokens = stripped
            .split(Regex("""\s+"""))
            .filter { it.length >= 2 && it !in DERIVATIVE_MODIFIERS && it !in STOP_WORDS }
        val normalizedCore = coreTokens.joinToString(" ").trim()
        if (normalizedCore.isNotBlank()) return normalizedCore
        return track.normalizedMatchKey()
    }

    /**
     * Detects whether two tracks are near-duplicate versions/remixes/edits of the same song
     * (e.g., original film song vs. slowed+reverb / 8D / bass-boosted / cover upload).
     */
    fun isNearDuplicateComposition(a: Track, b: Track): Boolean {
        val keyA = canonicalCompositionKey(a)
        val keyB = canonicalCompositionKey(b)
        if (keyA.isBlank() || keyB.isBlank()) return false
        if (keyA == keyB) return true
        val tokA = keyA.split(" ").filter { it.length >= 2 }.toSet()
        val tokB = keyB.split(" ").filter { it.length >= 2 }.toSet()
        if (tokA.isEmpty() || tokB.isEmpty()) return false
        val shared = tokA.count { it in tokB }
        if (shared == 0) return false
        val jaccard = shared.toDouble() / (tokA.size + tokB.size - shared).coerceAtLeast(1)
        val minOverlap = shared.toDouble() / minOf(tokA.size, tokB.size).coerceAtLeast(1)
        val eitherDerivative = isDerivativeEdit(a) || isDerivativeEdit(b)
        return jaccard >= 0.78 || (eitherDerivative && minOverlap >= 0.85 && minOf(tokA.size, tokB.size) >= 2)
    }

    /**
     * Returns true when the track title/album indicates a derivative/unofficial edit
     * (slowed + reverb, 8D audio, bass boosted, sped up, ringtone, DJ remix, etc.).
     */
    fun isDerivativeEdit(track: Track): Boolean {
        val lower = "${track.title} ${track.album}".lowercase()
        return SPAM_DERIVATIVE_MARKERS.any { lower.contains(it) }
    }

    /**
     * Classifies a track into a continuous 2D (Energy x Valence) mood profile and discrete
     * [MoodCluster] so high-BPM hype tracks never collide with sad/sleep ballads.
     */
    fun classifyTrackVibe(track: Track): TrackVibeProfile {
        val rawText = "${track.title} ${track.artist} ${track.album} ${track.folderName}".lowercase()
        val words = rawText
            .replace(Regex("""[^\p{L}\p{N}\s-]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            .toSet()

        val highScore = words.count { it in HIGH_ENERGY_KEYWORDS } +
            (if (rawText.contains("hip hop") || rawText.contains("hip-hop") || rawText.contains("drum and bass")) 2 else 0) +
            (if (rawText.contains("high bpm") || rawText.contains("fast")) 1 else 0)
        val upbeatScore = words.count { it in UPBEAT_GROOVE_KEYWORDS }
        val sadScore = words.count { it in SAD_EMOTIONAL_KEYWORDS } +
            (if (rawText.contains("sad song") || rawText.contains("heart break") || rawText.contains("slowed")) 1 else 0)
        val ambientScore = words.count { it in AMBIENT_SLEEP_KEYWORDS } +
            (if (rawText.contains("soft piano") || rawText.contains("white noise")) 2 else 0)
        val chillScore = words.count { it in CHILL_MELODIC_KEYWORDS }

        val cluster = when {
            sadScore > 0 && sadScore >= highScore && sadScore >= upbeatScore -> MoodCluster.SAD_EMOTIONAL
            ambientScore > 0 && ambientScore > highScore && ambientScore >= chillScore -> MoodCluster.AMBIENT_SLEEP
            highScore > 0 && highScore >= upbeatScore && highScore >= chillScore -> MoodCluster.HIGH_ENERGY_HYPE
            upbeatScore > 0 && upbeatScore >= chillScore -> MoodCluster.UPBEAT_GROOVE
            else -> MoodCluster.CHILL_MELODIC
        }

        var energy = cluster.baseEnergy
        var valence = cluster.baseValence
        var bpm = cluster.baseBpm

        // Refine energy/valence continuously with secondary cues
        if (highScore > 0 && cluster != MoodCluster.HIGH_ENERGY_HYPE) {
            energy = (energy + 0.12).coerceAtMost(1.0)
            bpm += 10
        }
        if (sadScore > 0 && cluster != MoodCluster.SAD_EMOTIONAL) {
            valence = (valence - 0.25).coerceAtLeast(-1.0)
            energy = (energy - 0.12).coerceAtLeast(0.05)
        }
        // Very long (>6 min) tracks skew slightly calmer; punchy (<3 min) tracks skew slightly higher energy
        if (track.durationMs > 360_000L) {
            energy = (energy - 0.06).coerceAtLeast(0.05)
        } else if (track.durationMs in 60_000L..175_000L && cluster == MoodCluster.HIGH_ENERGY_HYPE) {
            energy = (energy + 0.05).coerceAtMost(1.0)
        }

        return TrackVibeProfile(
            energy = energy.coerceIn(0.0, 1.0),
            valence = valence.coerceIn(-1.0, 1.0),
            estimatedBpm = bpm.coerceIn(55, 180),
            cluster = cluster
        )
    }

    /**
     * Hard anti-whiplash guardrail: returns true if transitioning from [seedCluster] to
     * [candidateCluster] would create jarring emotional or BPM whiplash (e.g., Hip-Hop -> Sad Ballad).
     */
    fun isHardMoodClash(seedCluster: MoodCluster, candidateCluster: MoodCluster): Boolean {
        return when (seedCluster) {
            MoodCluster.HIGH_ENERGY_HYPE ->
                candidateCluster == MoodCluster.SAD_EMOTIONAL || candidateCluster == MoodCluster.AMBIENT_SLEEP
            MoodCluster.UPBEAT_GROOVE ->
                candidateCluster == MoodCluster.SAD_EMOTIONAL || candidateCluster == MoodCluster.AMBIENT_SLEEP
            MoodCluster.SAD_EMOTIONAL ->
                candidateCluster == MoodCluster.HIGH_ENERGY_HYPE
            MoodCluster.AMBIENT_SLEEP ->
                candidateCluster == MoodCluster.HIGH_ENERGY_HYPE || candidateCluster == MoodCluster.UPBEAT_GROOVE
            MoodCluster.CHILL_MELODIC ->
                candidateCluster == MoodCluster.HIGH_ENERGY_HYPE
        }
    }

    /**
     * Builds a structured listener taste profile from favorites, top artists, and offline library.
     */
    fun buildTasteProfile(
        offlineLibrary: List<Track>,
        favoriteIds: Set<Long>,
        topArtistNames: List<String>
    ): ListenerTasteProfile {
        val topLower = topArtistNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val tasteSeeds = offlineLibrary.filter { it.id in favoriteIds || it.artist.trim().lowercase() in topLower }
            .ifEmpty { offlineLibrary.take(30) }
        if (tasteSeeds.isEmpty()) {
            return ListenerTasteProfile(
                preferredClusters = emptySet(),
                energyCenter = 0.55,
                preferredLanguages = emptySet(),
                topArtistsLower = topLower
            )
        }
        val vibes = tasteSeeds.map { classifyTrackVibe(it) }
        val clusterCounts = vibes.groupingBy { it.cluster }.eachCount()
        val preferredClusters = clusterCounts.entries
            .sortedByDescending { it.value }
            .take(2)
            .map { it.key }
            .toSet()
        val energyCenter = vibes.map { it.energy }.average()
        val langs = tasteSeeds.mapNotNull { detectLanguageFamily(it) }.toSet()
        return ListenerTasteProfile(
            preferredClusters = preferredClusters,
            energyCenter = energyCenter,
            preferredLanguages = langs,
            topArtistsLower = topLower
        )
    }

    fun recordCompletedTrack(track: Track) {
        decayMap(sessionCompletedArtists, 0.88)
        decayMap(sessionCompletedTokens, 0.88)
        val artist = track.artist.trim().lowercase()
        if (artist.isNotBlank()) {
            sessionCompletedArtists[artist] = ((sessionCompletedArtists[artist] ?: 0.0) + 1.0).coerceAtMost(3.0)
            sessionSkippedArtists.remove(artist)
        }
        extractMeaningfulTokens("${track.title} ${track.album}").forEach { tok ->
            sessionCompletedTokens[tok] = ((sessionCompletedTokens[tok] ?: 0.0) + 0.6).coerceAtMost(2.5)
        }
    }

    fun recordEarlySkip(track: Track) {
        decayMap(sessionSkippedArtists, 0.90)
        decayMap(sessionSkippedTokens, 0.90)
        val artist = track.artist.trim().lowercase()
        if (artist.isNotBlank()) {
            sessionSkippedArtists[artist] = ((sessionSkippedArtists[artist] ?: 0.0) + 1.0).coerceAtMost(3.0)
        }
        extractMeaningfulTokens("${track.title} ${track.album}").forEach { tok ->
            sessionSkippedTokens[tok] = ((sessionSkippedTokens[tok] ?: 0.0) + 0.5).coerceAtMost(2.5)
        }
    }

    fun resetSessionFeedback() {
        sessionCompletedArtists.clear()
        sessionCompletedTokens.clear()
        sessionSkippedArtists.clear()
        sessionSkippedTokens.clear()
    }

    private fun decayMap(map: ConcurrentHashMap<String, Double>, factor: Double) {
        val iter = map.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val next = e.value * factor
            if (next < 0.05) iter.remove() else e.setValue(next)
        }
    }

    /**
     * Detects Indic & regional language families from Unicode scripts and metadata keywords
     * so Malayalam/Hindi/Tamil/Telugu/Kannada/Punjabi sessions maintain strong cultural cohesion.
     */
    private val MALAYALAM_MARKERS = listOf(
        "malayalam", "mollywood", "kerala", "sushin shyam", "dabzee", "vedan", "vijay yesudas",
        "vineeth sreenivasan", "ks chithra", "k.s. chithra", "chithra", "yesudas", "job kurian",
        "sithara", "shaan rahman", "gopi sundar", "hesham abdul wahab", "vishnu vijay",
        "rex vijayan", "jakes bejoy", "deepak dev", "vidyasagar", "m jayachandran", "bijibal",
        "sooraj santhosh", "fejo", "thirumali", "neeraj madhav", "muhsin parari", "thaikkudam",
        "avial", "premam", "manjummel", "aavesham", "hridayam", "kumbalangi", "minnal murali",
        "romancham", "bangalore days", "ustad hotel", "drishyam", "empuraan", "malare",
        "aaradhike", "illuminati", "kuthanthram", "neela nilave", "darshana", "jimmiki",
        "entammede", "mazha", "pranayam", "kanmani", "nilave", "poove", "manassin", "raave",
        "kanna", "uyire", "muthuchippi", "pavizha", "pularikalo", "jeevamshamayi"
    )
    private val HINDI_MARKERS = listOf(
        "hindi", "bollywood", "hindustani", "arijit singh", "pritam", "vishal mishra",
        "atif aslam", "jubin nautiyal", "sonu nigam", "udit narayan", "alka yagnik",
        "mohit chauhan", "shankar ehsaan loy", "amit trivedi", "sachin jigar", "tanishk bagchi",
        "badshah", "honey singh", "neha kakkar", "sunidhi chauhan", "armaan malik",
        "darshan raval", "sachet", "parampara", "anuv jain", "prateek kuhad", "mitraz",
        "divine", "raftaar", "t-series", "zee music", "tum hi ho", "kesariya", "chaleya",
        "apna bana le", "raatan lambiyan", "kabira", "channa mereya", "aashiqui",
        "ishq", "pyaar", "mohabbat", "zindagi", "khwab", "yaad", "dilbar", "tere bina"
    )
    private val TAMIL_MARKERS = listOf(
        "tamil", "kollywood", "carnatic", "anirudh", "yuvan shankar", "harris jayaraj",
        "ilaiyaraaja", "ilayaraja", "santhosh narayanan", "gv prakash", "g.v. prakash",
        "sid sriram", "pradeep kumar", "d imman", "hiphop tamizha", "chinmayi", "vijay antony",
        "sai abhyankkar", "jailer", "vaaranam", "vinnaithaandi", "munbe vaa", "kolaveri",
        "kaathalae", "kadhal", "kannamma", "nenjukkul", "vaseegara", "kanave", "po nee po"
    )
    private val TELUGU_MARKERS = listOf(
        "telugu", "tollywood", "devi sri prasad", "thaman s", "keeravani", "mickey j meyer",
        "mani sharma", "anup rubens", "ram miriyala", "mangli", "pushpa", "baahubali",
        "arjun reddy", "butta bomma", "samajavaragamana", "inkem inkem", "srivalli", "naatu naatu"
    )
    private val KANNADA_MARKERS = listOf(
        "kannada", "sandalwood", "vijay prakash", "sanjith hegde", "raghu dixit", "charan raj",
        "ajaneesh loknath", "ravi basrur", "arjun janya", "kantara", "varaha roopam", "belageddu"
    )
    private val PUNJABI_MARKERS = listOf(
        "punjabi", "bhangra", "sidhu moose", "karan aujla", "ap dhillon", "shubh",
        "diljit dosanjh", "guru randhawa", "ammy virk", "parmish verma", "jass manak",
        "hardy sandhu", "tauba tauba", "sohneya", "gabru"
    )
    private val ENGLISH_ARTIST_MARKERS = listOf(
        "the weeknd", "taylor swift", "dua lipa", "sabrina carpenter", "billie eilish",
        "drake", "kendrick lamar", "travis scott", "coldplay", "ed sheeran", "bruno mars",
        "adele", "lana del rey", "arctic monkeys", "radiohead", "daft punk", "eminem",
        "post malone", "sza", "frank ocean", "ariana grande", "justin bieber", "shawn mendes",
        "imagine dragons", "linkin park", "pink floyd", "cigarettes after sex", "tame impala",
        "fred again", "calvin harris", "david guetta", "martin garrix", "alan walker",
        "avicii", "marshmello", "charlie puth", "harry styles", "olivia rodrigo", "chappell roan",
        "benson boone", "teddy swims", "hozier", "noah kahan", "gracie abrams", "english"
    )

    fun detectLanguageFamily(track: Track): String? {
        val text = "${track.title} ${track.artist} ${track.album} ${track.folderName}"
        for (ch in text) {
            when (ch.code) {
                in 0x0D00..0x0D7F -> return "malayalam"
                in 0x0900..0x097F -> return "hindi"
                in 0x0B80..0x0BFF -> return "tamil"
                in 0x0C00..0x0C7F -> return "telugu"
                in 0x0C80..0x0CFF -> return "kannada"
                in 0x0A00..0x0A7F -> return "punjabi"
            }
        }
        val lower = text.lowercase()
        fun hasAny(markers: List<String>): Boolean = markers.any { m ->
            if (m.contains(' ')) lower.contains(m)
            else Regex("\\b${Regex.escape(m)}\\b").containsMatchIn(lower)
        }
        return when {
            hasAny(MALAYALAM_MARKERS) -> "malayalam"
            hasAny(TAMIL_MARKERS) -> "tamil"
            hasAny(TELUGU_MARKERS) -> "telugu"
            hasAny(KANNADA_MARKERS) -> "kannada"
            hasAny(PUNJABI_MARKERS) -> "punjabi"
            hasAny(HINDI_MARKERS) -> "hindi"
            hasAny(ENGLISH_ARTIST_MARKERS) -> "english"
            else -> null
        }
    }

    /**
     * Circadian vibe shaping: subtly nudges candidates whose vibe matches the listener's
     * current time of day (Morning, Afternoon, Evening, Late Night).
     */
    fun circadianVibeBonus(tokens: Set<String>, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Double {
        if (tokens.isEmpty()) return 0.0
        val desired = when (hourOfDay) {
            in 5..10 -> setOf("acoustic", "morning", "indie", "folk", "classical", "piano", "sunrise", "fresh", "vocal")
            in 11..16 -> setOf("pop", "groove", "funk", "hip", "hop", "rock", "beats", "upbeat", "house", "focus")
            in 17..21 -> setOf("chill", "soul", "rnb", "melodic", "indie", "evening", "sunset", "bollywood", "malayalam", "synthwave")
            else -> setOf("lofi", "ambient", "downtempo", "night", "jazz", "piano", "dream", "sleep", "calm", "soft", "rain")
        }
        val hits = tokens.count { it in desired }
        return (hits * 0.09).coerceAtMost(0.24)
    }

    /**
     * Produces prioritized, vibe-locked online search queries for endless refill based on the
     * playing track's [MoodCluster], language family, the user's top listened artists,
     * [AlgorithmConfig], and current refill [pageIndex].
     */
    fun buildDiscoveryQueries(
        seed: Track,
        topArtistNames: List<String> = emptyList(),
        config: AlgorithmConfig = AlgorithmConfig(),
        pageIndex: Int = 0
    ): List<String> {
        val queries = LinkedHashSet<String>()
        val seedVibe = classifyTrackVibe(seed)
        val clusterSeeds = CLUSTER_DISCOVERY_SEEDS[seedVibe.cluster].orEmpty().ifEmpty { ROTATING_DISCOVERY_SEEDS }
        val seedLang = detectLanguageFamily(seed)

        val cleanArtist = InputSanitizer.sanitizeSearchQuery(seed.artist, 60)
            .takeUnless {
                it.isBlank() ||
                    it.equals("Open Music Artist", ignoreCase = true) ||
                    it.equals("Audius Artist", ignoreCase = true) ||
                    it.equals("Unknown Artist", ignoreCase = true)
            }
        val cleanAlbumGenre = InputSanitizer.sanitizeSearchQuery(
            seed.album
                .replace("Open Music", "", ignoreCase = true)
                .replace("Audius", "", ignoreCase = true)
                .replace("·", " "),
            40
        ).takeIf { it.length >= 3 && it.lowercase() !in STOP_WORDS }

        val titleKeywords = extractMeaningfulTokens(seed.title)
            .filterNot { it in DERIVATIVE_MODIFIERS }
            .take(2)
            .joinToString(" ")
        val topArtist = topArtistNames
            .asSequence()
            .map { InputSanitizer.sanitizeSearchQuery(it, 50) }
            .filter { it.length >= 3 && !it.equals("Unknown Artist", ignoreCase = true) }
            .drop(pageIndex % topArtistNames.size.coerceAtLeast(1))
            .firstOrNull()

        when (config.radioMode) {
            RadioEngineMode.ARTIST_DEEP_DIVE -> {
                if (cleanArtist != null) queries += cleanArtist
                if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                if (topArtist != null) queries += topArtist
                if (titleKeywords.isNotBlank()) queries += titleKeywords
            }
            RadioEngineMode.DISCOVERY_EXPLORER -> {
                if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                queries += clusterSeeds[pageIndex % clusterSeeds.size]
                if (seedLang != null) queries += "$seedLang ${clusterSeeds[pageIndex % clusterSeeds.size].substringBefore(" ")}"
                if (cleanArtist != null) queries += cleanArtist
            }
            RadioEngineMode.ACOUSTIC_TWIN -> {
                if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                queries += clusterSeeds[pageIndex % clusterSeeds.size]
                if (cleanArtist != null) queries += cleanArtist
                if (topArtist != null) queries += topArtist
            }
            RadioEngineMode.BALANCED -> {
                if (pageIndex % 2 == 0) {
                    if (cleanArtist != null) queries += cleanArtist
                    if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                    if (topArtist != null) queries += topArtist
                    if (titleKeywords.isNotBlank()) queries += titleKeywords
                } else {
                    if (cleanAlbumGenre != null) queries += cleanAlbumGenre
                    if (topArtist != null) queries += topArtist
                    if (seedLang != null) queries += seedLang
                    if (cleanArtist != null) queries += cleanArtist
                }
            }
        }

        // Always rotate strictly inside the seed's MoodCluster so high-energy hip-hop never fetches "soft piano"
        queries += clusterSeeds[(pageIndex + 1) % clusterSeeds.size]
        queries += "" // Audius trending fallback (still filtered by hard anti-whiplash gate!)
        return queries.toList()
    }

    /**
     * Computes how well a candidate track matches the seed track, 2D Energy x Valence vibe,
     * anti-whiplash guardrail, original-vs-derivative quality, taste profile, cultural/language
     * affinity, circadian time-of-day vibe, and live session momentum.
     */
    fun scoreCandidate(
        seed: Track,
        candidate: Track,
        topArtistNames: Set<String>,
        favoriteIds: Set<Long>,
        skippedArtists: Set<String>,
        config: AlgorithmConfig,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        tasteProfile: ListenerTasteProfile? = null
    ): Double {
        val seedTokens = extractMeaningfulTokens("${seed.title} ${seed.artist} ${seed.album}")
        val candTokens = extractMeaningfulTokens("${candidate.title} ${candidate.artist} ${candidate.album}")
        val candArtistNorm = candidate.artist.trim().lowercase()
        val seedArtistNorm = seed.artist.trim().lowercase()

        var score = 0.0

        // 0. Near-duplicate / derivative spam shield (blocks 5 knockoff edits of the same movie song)
        if (isNearDuplicateComposition(seed, candidate)) {
            score -= 2.50
        }
        val seedIsDerivative = isDerivativeEdit(seed)
        val candIsDerivative = isDerivativeEdit(candidate)
        if (!seedIsDerivative && candIsDerivative) {
            score -= 0.45 // Prefer clean originals over slowed/8D/ringtone/bass-boosted knockoffs
        } else if (seedIsDerivative && candIsDerivative) {
            score += 0.12 // Respect listener if they intentionally started on a slowed/lofi flip
        }

        // 1. 2D Energy x Valence Mood Match + Hard Anti-Whiplash Guardrail
        val seedVibe = classifyTrackVibe(seed)
        val candVibe = classifyTrackVibe(candidate)
        if (isHardMoodClash(seedVibe.cluster, candVibe.cluster)) {
            score -= 1.50 // Hard anti-whiplash: never drop sad ballad right after high-BPM hip-hop
        } else {
            val dEnergy = seedVibe.energy - candVibe.energy
            val dValence = (seedVibe.valence - candVibe.valence) * 0.6
            val moodDist = sqrt(dEnergy * dEnergy + dValence * dValence)
            score += when {
                seedVibe.cluster == candVibe.cluster -> 0.48
                moodDist <= 0.25 -> 0.30
                moodDist <= 0.45 -> 0.10
                else -> -0.55
            }
        }

        // 2. Artist match (scaled by metadata weight)
        val sameArtist = candArtistNorm.isNotBlank() && candArtistNorm == seedArtistNorm
        if (sameArtist) {
            score += 0.50 * (0.6 + config.radioMode.metadataWeight)
        } else if (candArtistNorm.isNotBlank() && seedArtistNorm.isNotBlank() &&
            (candArtistNorm.contains(seedArtistNorm) || seedArtistNorm.contains(candArtistNorm))
        ) {
            score += 0.32 * (0.6 + config.radioMode.metadataWeight)
        }

        // 3. Genre / album / title keyword overlap (vibe & language match)
        if (seedTokens.isNotEmpty() && candTokens.isNotEmpty()) {
            val shared = seedTokens.count { it in candTokens }
            if (shared > 0) {
                val jaccard = shared.toDouble() / (seedTokens.size + candTokens.size - shared).coerceAtLeast(1)
                score += jaccard * (0.85 + config.radioMode.acousticWeight * 0.4)
            }
        }

        // 4. Duration / pacing smoothness (when smoothEnergyTransitions is enabled)
        if (config.smoothEnergyTransitions && seed.durationMs > 30_000L && candidate.durationMs > 30_000L) {
            val diffSec = abs(seed.durationMs - candidate.durationMs) / 1000.0
            score += when {
                diffSec <= 25.0 -> 0.20
                diffSec <= 60.0 -> 0.10
                diffSec > 240.0 -> -0.10
                else -> 0.0
            }
        }

        // 5. Listening profile & taste-profile alignment (top artists + favorites + mood cluster)
        if (candArtistNorm in topArtistNames) {
            score += 0.32 * (0.5 + config.radioMode.metadataWeight)
        }
        if (candidate.id in favoriteIds) {
            score += 0.22
        }
        if (tasteProfile != null) {
            if (candVibe.cluster in tasteProfile.preferredClusters && !isHardMoodClash(seedVibe.cluster, candVibe.cluster)) {
                score += 0.18
            }
            val tasteEnergyDist = abs(candVibe.energy - tasteProfile.energyCenter)
            if (tasteEnergyDist <= 0.20) {
                score += 0.10
            }
        }

        // 6. Discovery boost for fresh non-same-artist tracks in discovery mode
        if (!sameArtist && isOnlineTrack(candidate)) {
            score += config.radioMode.discoveryBoost * 0.55
        }

        // 7. Skip learning penalty (historical + live session early skips)
        if (config.skipLearningEnabled) {
            if (candArtistNorm in skippedArtists) {
                score -= 0.45
            }
            val liveSkipArtist = sessionSkippedArtists[candArtistNorm] ?: 0.0
            if (liveSkipArtist > 0.0) {
                score -= (0.35 * liveSkipArtist).coerceAtMost(0.75)
            }
            val liveSkipTok = candTokens.sumOf { sessionSkippedTokens[it] ?: 0.0 }
            if (liveSkipTok > 0.0) {
                score -= (0.14 * liveSkipTok).coerceAtMost(0.35)
            }
        }

        // 8. Live session completion momentum (reinforces artists & vibes the listener finishes)
        val liveCompleteArtist = sessionCompletedArtists[candArtistNorm] ?: 0.0
        if (liveCompleteArtist > 0.0) {
            score += (0.22 * liveCompleteArtist).coerceAtMost(0.45)
        }
        val liveCompleteTok = candTokens.sumOf { sessionCompletedTokens[it] ?: 0.0 }
        if (liveCompleteTok > 0.0) {
            score += (0.10 * liveCompleteTok).coerceAtMost(0.28)
        }

        // 9. Language & cultural affinity preservation
        val seedLang = detectLanguageFamily(seed)
        val candLang = detectLanguageFamily(candidate)
        if (seedLang != null && candLang != null) {
            score += if (seedLang == candLang) 0.48 else -0.15
        }

        // 10. Circadian time-of-day vibe shaping
        score += circadianVibeBonus(candTokens, hourOfDay)

        return score
    }

    /**
     * Ranks and interleaves online open-source candidates with matching offline library tracks
     * while enforcing:
     *  - Hard anti-whiplash mood filtering (never injects sad/sleep ballads into high-BPM hype sets)
     *  - Canonical composition deduplication (blocks multiple slowed/8D/remix copies of one song)
     *  - Maximal Marginal Relevance (MMR) + consecutive energy-arc smoothness
     *  - [AlgorithmConfig.artistDiversityWindow]
     */
    fun blendOnlineAndOffline(
        seed: Track,
        onlineCandidates: List<Track>,
        offlineLibrary: List<Track>,
        excludedIds: Set<Long>,
        topArtistNames: List<String> = emptyList(),
        favoriteIds: Set<Long> = emptySet(),
        skippedArtists: Set<String> = emptySet(),
        config: AlgorithmConfig = AlgorithmConfig(),
        batchSize: Int = 10,
        recommendationEngine: RecommendationEngine? = null
    ): List<Track> {
        val topArtistSet = topArtistNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val skippedSet = skippedArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val blockedIds = excludedIds + seed.id
        val seedVibe = classifyTrackVibe(seed)
        val tasteProfile = buildTasteProfile(offlineLibrary, favoriteIds, topArtistNames)

        fun deduplicateAndRank(candidates: List<Track>, requireOnline: Boolean?): MutableList<Pair<Track, Double>> {
            val base = candidates
                .asSequence()
                .filter { cand ->
                    cand.id !in blockedIds &&
                        !isLiveRadioTrack(cand) &&
                        !isNearDuplicateComposition(seed, cand) &&
                        (requireOnline == null || isOnlineTrack(cand) == requireOnline)
                }
                .map { track ->
                    val score = scoreCandidate(
                        seed = seed,
                        candidate = track,
                        topArtistNames = topArtistSet,
                        favoriteIds = favoriteIds,
                        skippedArtists = skippedSet,
                        config = config,
                        tasteProfile = tasteProfile
                    )
                    track to score
                }
                .sortedByDescending { it.second }
                .toList()

            // Collapse near-duplicate remixes/edits of the same song, keeping the highest-scored (original) version
            val uniqueCompositions = ArrayList<Pair<Track, Double>>(base.size)
            for (pair in base) {
                val isDup = uniqueCompositions.any { existing -> isNearDuplicateComposition(existing.first, pair.first) }
                if (!isDup) {
                    uniqueCompositions.add(pair)
                }
            }

            // Hard anti-whiplash filter: keep only mood-compatible candidates whenever at least 1 exists
            val moodCompatible = uniqueCompositions.filterNot { (track, _) ->
                isHardMoodClash(seedVibe.cluster, classifyTrackVibe(track).cluster)
            }
            return (if (moodCompatible.isNotEmpty()) moodCompatible else uniqueCompositions).toMutableList()
        }

        val rankedOnline = deduplicateAndRank(onlineCandidates, requireOnline = null)
        val scoredOffline = deduplicateAndRank(offlineLibrary, requireOnline = false)
            .filter { it.second >= 0.25 }
            .toMutableList()

        val result = ArrayList<Track>(batchSize)
        val selectedTokensHistory = ArrayList<Set<String>>(batchSize)
        val recentArtists = ArrayDeque<String>()
        val diversityWindow = config.artistDiversityWindow.coerceIn(1, 8)
        val usedIds = HashSet<Long>(blockedIds)

        // Maximal Marginal Relevance (MMR) + smooth energy-arc & canonical dedup selector
        fun pickRespectingDiversity(pool: MutableList<Pair<Track, Double>>): Track? {
            if (pool.isEmpty()) return null
            val prevTrack = result.lastOrNull() ?: seed
            val prevVibe = classifyTrackVibe(prevTrack)
            var bestIdx = -1
            var bestMmr = Double.NEGATIVE_INFINITY
            val scanLimit = pool.size.coerceAtMost(28)

            for (pass in 0..1) {
                for (i in 0 until scanLimit) {
                    val (cand, relScore) = pool[i]
                    if (cand.id in usedIds) continue
                    if (result.any { isNearDuplicateComposition(it, cand) }) continue
                    val normArtist = cand.artist.trim().lowercase()
                    if (pass == 0 && normArtist.isNotBlank() && normArtist in recentArtists) continue

                    val candTok = extractMeaningfulTokens("${cand.title} ${cand.artist} ${cand.album}")
                    val maxRedundancy = if (selectedTokensHistory.isEmpty() || candTok.isEmpty()) {
                        0.0
                    } else {
                        selectedTokensHistory.maxOf { prevTok ->
                            val shared = candTok.count { it in prevTok }
                            val union = (candTok.size + prevTok.size - shared).coerceAtLeast(1)
                            shared.toDouble() / union.toDouble()
                        }
                    }

                    // Energy-arc continuity: keep step-to-step energy transitions smooth (Δenergy <= 0.25)
                    val candVibe = classifyTrackVibe(cand)
                    val energyStep = abs(prevVibe.energy - candVibe.energy)
                    val energyArcAdjustment = when {
                        energyStep <= 0.20 -> 0.12
                        energyStep > 0.42 -> -0.45
                        else -> 0.0
                    }

                    val mmr = 0.72 * relScore - 0.28 * maxRedundancy + energyArcAdjustment
                    if (mmr > bestMmr) {
                        bestMmr = mmr
                        bestIdx = i
                    }
                }
                if (bestIdx >= 0) break
            }

            if (bestIdx < 0) return null
            val chosen = pool.removeAt(bestIdx).first
            usedIds.add(chosen.id)
            selectedTokensHistory.add(extractMeaningfulTokens("${chosen.title} ${chosen.artist} ${chosen.album}"))
            val normArtist = chosen.artist.trim().lowercase()
            if (normArtist.isNotBlank()) {
                recentArtists.addLast(normArtist)
                while (recentArtists.size > diversityWindow) {
                    recentArtists.removeFirst()
                }
            }
            return chosen
        }

        if (config.radioMode != RadioEngineMode.ARTIST_DEEP_DIVE) {
            seed.artist.trim().lowercase().takeIf { it.isNotBlank() }?.let { recentArtists.addLast(it) }
        }

        var onlineStreak = 0
        while (result.size < batchSize && (rankedOnline.isNotEmpty() || scoredOffline.isNotEmpty())) {
            val shouldPickOffline = scoredOffline.isNotEmpty() &&
                (onlineStreak >= 2 || rankedOnline.isEmpty())
            val next = if (shouldPickOffline) {
                onlineStreak = 0
                pickRespectingDiversity(scoredOffline) ?: pickRespectingDiversity(rankedOnline)
            } else {
                onlineStreak++
                pickRespectingDiversity(rankedOnline) ?: pickRespectingDiversity(scoredOffline)
            }
            if (next == null) break
            result += next
        }

        if (recommendationEngine != null && result.size > 1) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val dayEpoch = System.currentTimeMillis() / 86_400_000L
            val recoCtx = RecoContext(
                hour = hour,
                lastTrackId = seed.resolvedStableKey(),
                dayEpoch = dayEpoch
            )
            val hasOnline = result.any { isOnlineTrack(it) }
            val recoRanked = runCatching {
                recommendationEngine.rankTracksForQueue(
                    tracks = result,
                    ctx = recoCtx,
                    session = RecoSessionState(),
                    size = batchSize.coerceAtMost(result.size),
                    onlineMix = if (hasOnline) 0.70 else 0.0,
                    offlineOnly = !hasOnline,
                    languageDetector = ::detectLanguageFamily,
                    energyEstimator = { t ->
                        when (classifyTrackVibe(t).cluster) {
                            MoodCluster.HIGH_ENERGY_HYPE -> 0.88f
                            MoodCluster.UPBEAT_GROOVE -> 0.72f
                            MoodCluster.CHILL_MELODIC -> 0.45f
                            MoodCluster.SAD_EMOTIONAL -> 0.28f
                            MoodCluster.AMBIENT_SLEEP -> 0.16f
                        }
                    }
                )
            }.getOrNull()
            if (!recoRanked.isNullOrEmpty()) {
                return recoRanked
            }
        }

        return result
    }

    /**
     * Fetches the next endless batch of vibe-locked, derivative-filtered, algorithm-matched
     * online open-source tracks blended with matching offline library tracks.
     */
    /**
     * Synchronously builds an immediate multi-track queue (0ms latency) starting with [seed],
     * followed by algorithm-ranked sibling catalog tracks and vibe-matched offline library tracks.
     * Guarantees Up Next / Next / Previous work immediately while async network recommendations load.
     */
    fun buildInstantSeedQueue(
        seed: Track,
        siblingTracks: List<Track> = emptyList(),
        offlineLibrary: List<Track> = emptyList(),
        topArtistNames: List<String> = emptyList(),
        favoriteIds: Set<Long> = emptySet(),
        config: AlgorithmConfig = AlgorithmConfig(),
        maxUpcoming: Int = 10,
        recommendationEngine: RecommendationEngine? = null
    ): List<Track> {
        if (isLiveRadioTrack(seed)) return listOf(seed)
        val cleanSiblings = siblingTracks
            .filter { it.id != seed.id && !isLiveRadioTrack(it) }
            .distinctBy { it.id }
        val blended = blendOnlineAndOffline(
            seed = seed,
            onlineCandidates = cleanSiblings,
            offlineLibrary = offlineLibrary,
            excludedIds = setOf(seed.id),
            topArtistNames = topArtistNames,
            favoriteIds = favoriteIds,
            config = config,
            batchSize = maxUpcoming,
            recommendationEngine = recommendationEngine
        )
        val upcoming = if (blended.isNotEmpty()) {
            blended
        } else {
            (cleanSiblings + offlineLibrary.filter { it.id != seed.id && !isOnlineTrack(it) }.shuffled())
                .distinctBy { it.id }
                .take(maxUpcoming)
        }
        return listOf(seed) + upcoming
    }

    suspend fun fetchNextEndlessBatch(
        seed: Track,
        offlineLibrary: List<Track>,
        excludedIds: Set<Long>,
        topArtistNames: List<String> = emptyList(),
        favoriteIds: Set<Long> = emptySet(),
        skippedArtists: Set<String> = emptySet(),
        config: AlgorithmConfig = AlgorithmConfig(),
        pageIndex: Int = 0,
        batchSize: Int = 10,
        recommendationEngine: RecommendationEngine? = null
    ): List<Track> = withContext(Dispatchers.IO) {
        if (isLiveRadioTrack(seed)) return@withContext emptyList()

        val queries = buildDiscoveryQueries(seed, topArtistNames, config, pageIndex)
        val collectedOnline = LinkedHashMap<Long, Track>()
        val offset = computeRotatedOffset(pageIndex)
        val recencyExcluded = if (excludedIds.size > 80) {
            excludedIds.toList().takeLast(80).toSet()
        } else {
            excludedIds
        }

        val primaryQuery = queries.firstOrNull().orEmpty()
        val secondaryQuery = queries.getOrNull(1).orEmpty().ifBlank { primaryQuery }
        val categories = OpenMusicCategory.entries
        val archiveCat = categories[pageIndex % categories.size]

        // Run open-source providers in parallel with bounded per-source timeouts so one slow host
        // can never stall Up Next / recommendation queue population.
        val parallelResults = coroutineScope {
            val megaJob = async {
                withTimeoutOrNull(4_500L) {
                    FreeMusicMegaAggregator.fetchUnifiedPage(
                        query = primaryQuery,
                        pageIndex = (pageIndex % 25) + 1,
                        limitPerSource = 12
                    ).getOrNull().orEmpty().map { it.toTrack() }
                }.orEmpty()
            }
            val audiusJob = async {
                withTimeoutOrNull(4_000L) {
                    AudiusCatalogClient.searchTracks(
                        query = secondaryQuery,
                        limit = 18,
                        offset = offset
                    ).getOrNull().orEmpty().map { it.toTrack() }
                }.orEmpty()
            }
            val funkwhaleJob = async {
                withTimeoutOrNull(4_000L) {
                    FunkwhaleCatalogClient.searchTracks(
                        query = primaryQuery,
                        limit = 10,
                        page = (pageIndex % 10) + 1
                    ).getOrNull().orEmpty().map { it.toTrack() }
                }.orEmpty()
            }
            val archiveJob = async {
                withTimeoutOrNull(5_000L) {
                    val items = OpenMusicCatalog.fetchCatalog(
                        category = archiveCat,
                        userQuery = primaryQuery.takeIf { it.length >= 3 }.orEmpty(),
                        limit = 8,
                        page = ((pageIndex / categories.size) % 20) + 1
                    ).getOrNull().orEmpty()
                    items.take(5).map { item ->
                        async {
                            withTimeoutOrNull(3_000L) {
                                OpenMusicCatalog.resolvePlayableTrack(item).getOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull()
                }.orEmpty()
            }
            listOf(megaJob, audiusJob, funkwhaleJob, archiveJob).awaitAll().flatten()
        }

        for (track in parallelResults) {
            if (track.id !in recencyExcluded && track.id != seed.id) {
                collectedOnline.putIfAbsent(track.id, track)
            }
        }

        // Tertiary vibe-locked fallback if all primary sources returned thin results
        if (collectedOnline.size < batchSize / 2) {
            val seedCluster = classifyTrackVibe(seed).cluster
            val clusterSeeds = CLUSTER_DISCOVERY_SEEDS[seedCluster].orEmpty().ifEmpty { ROTATING_DISCOVERY_SEEDS }
            val freshSeed = clusterSeeds[(pageIndex + 3) % clusterSeeds.size]
            val fallbackFetched = withTimeoutOrNull(4_000L) {
                AudiusCatalogClient.searchTracks(
                    query = freshSeed,
                    limit = 16,
                    offset = 0
                ).getOrNull().orEmpty()
            }.orEmpty()
            for (catTrack in fallbackFetched) {
                val track = catTrack.toTrack()
                if (track.id != seed.id) {
                    collectedOnline.putIfAbsent(track.id, track)
                }
            }
        }

        val blended = blendOnlineAndOffline(
            seed = seed,
            onlineCandidates = collectedOnline.values.toList(),
            offlineLibrary = offlineLibrary,
            excludedIds = recencyExcluded,
            topArtistNames = topArtistNames,
            favoriteIds = favoriteIds,
            skippedArtists = skippedArtists,
            config = config,
            batchSize = batchSize,
            recommendationEngine = recommendationEngine
        )

        if (blended.isNotEmpty()) {
            blended
        } else {
            val seedCluster = classifyTrackVibe(seed).cluster
            val relaxedOnline = collectedOnline.values
                .filter { it.id != seed.id && !isHardMoodClash(seedCluster, classifyTrackVibe(it).cluster) }
                .shuffled()
                .take(batchSize)
                .ifEmpty { collectedOnline.values.filter { it.id != seed.id }.shuffled().take(batchSize) }
            if (relaxedOnline.isNotEmpty()) {
                relaxedOnline
            } else {
                offlineLibrary
                    .filter { it.id != seed.id && !isOnlineTrack(it) && !isHardMoodClash(seedCluster, classifyTrackVibe(it).cluster) }
                    .shuffled()
                    .take(batchSize)
                    .ifEmpty { offlineLibrary.filter { it.id != seed.id && !isOnlineTrack(it) }.shuffled().take(batchSize) }
            }
        }
    }
}
