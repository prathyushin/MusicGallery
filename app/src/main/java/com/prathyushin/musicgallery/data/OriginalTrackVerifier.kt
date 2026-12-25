package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.radio.CanonicalTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln

enum class TrackOriginalityTier(val label: String) {
    VERIFIED_ORIGINAL("Original"),
    CLEAN_RELEASE("Clean"),
    ALTERNATE_VERSION("Alternate")
}

data class CanonicalRecordingMetadata(
    val officialTitle: String,
    val officialArtist: String,
    val releaseTitle: String = "",
    val releaseYear: Int = 0,
    val officialDurationMs: Long = 0L,
    val coverArtUrl: String = ""
)

data class VerifiedTrackCluster(
    val canonicalKey: String,
    val primaryTrack: LegalCatalogTrack,
    val originalityTier: TrackOriginalityTier,
    val originalityScore: Int,
    val verifiedAlbumName: String = "",
    val verifiedYear: Int = 0,
    val officialDurationMs: Long = 0L,
    val alternateVersions: List<LegalCatalogTrack> = emptyList()
) {
    val alternateCount: Int get() = alternateVersions.size
}

/**
 * Identifies canonical original recordings vs. altered/duplicate uploads (slowed, remix, 8D,
 * cover, live, misspelled re-uploads) and optionally enriches top tracks with official
 * MusicBrainz + Cover Art Archive metadata (zero API key, 100% open & legal).
 */
object OriginalTrackVerifier {

    private const val MB_RECORDING_ENDPOINT = "https://musicbrainz.org/ws/2/recording/"
    private const val CAA_RELEASE_FRONT_ENDPOINT = "https://coverartarchive.org/release"
    private const val DURATION_MATCH_TOLERANCE_MS = 10_000L
    private const val TIMEOUT_MS = 4_000

    private val mbCache = ConcurrentHashMap<String, CanonicalRecordingMetadata>()

    /**
     * Scores a streaming track candidate on a 0–100 originality rubric:
     * 1. Clean title & artist (up to 35 pts; penalized for variant tags or upload noise)
     * 2. Official studio duration match within ±10s (up to 25 pts)
     * 3. Audio fidelity (up to 15 pts; FLAC / lossless / clean stream)
     * 4. Community engagement (up to 15 pts; log-scaled plays + likes + reposts)
     * 5. Verified high-resolution artwork (up to 10 pts)
     */
    fun scoreOriginality(
        track: LegalCatalogTrack,
        officialDurationMs: Long = 0L
    ): Int {
        val identity = CanonicalTrackMatcher.extractIdentity(track.title, track.artist)

        // 1. Clean title & artist (max 35)
        var cleanPts = if (identity.variantTag == null) 35 else 8
        cleanPts = (cleanPts - identity.noisePenalty * 6).coerceAtLeast(0)

        // 2. Duration match (max 25)
        val durationPts = when {
            officialDurationMs > 0L && track.durationMs > 0L -> {
                val diff = abs(track.durationMs - officialDurationMs)
                when {
                    diff <= DURATION_MATCH_TOLERANCE_MS -> 25
                    diff <= 20_000L -> 14
                    else -> 0
                }
            }
            track.durationMs in 120_000L..390_000L -> 15
            track.durationMs >= StreamingQualityFilter.MIN_STREAMING_SONG_MS -> 8
            else -> 0
        }

        // 3. Audio fidelity (max 15)
        val streamLower = track.streamUrl.lowercase()
        val fidelityPts = when {
            streamLower.endsWith(".flac") || track.licenseBadge.contains("FLAC", ignoreCase = true) -> 15
            streamLower.endsWith(".opus") || streamLower.endsWith(".m4a") -> 12
            track.provider.equals("Audius", ignoreCase = true) ||
                track.provider.equals("Free Music Archive", ignoreCase = true) -> 10
            else -> 7
        }

        // 4. Community engagement (max 15)
        val engagement = track.playCount.coerceAtLeast(0L) +
            track.favoriteCount.coerceAtLeast(0L) * 5L +
            track.repostCount.coerceAtLeast(0L) * 8L
        val engagementPts = if (engagement > 0L) {
            (ln(1.0 + engagement.toDouble()) * 1.4).toInt().coerceIn(2, 15)
        } else {
            4
        }

        // 5. Artwork quality (max 10)
        val art = track.artworkUrl.trim()
        val artPts = when {
            art.startsWith("https://") && (art.contains("1000x1000") || art.contains("coverartarchive")) -> 10
            art.startsWith("https://") -> 7
            else -> 0
        }

        return (cleanPts + durationPts + fidelityPts + engagementPts + artPts).coerceIn(0, 100)
    }

    /**
     * Groups duplicate, misspelled, and variant uploads under one canonical song card,
     * promoting the cleanest original recording and collapsing alternates into [VerifiedTrackCluster.alternateVersions].
     */
    fun clusterByOriginal(tracks: List<LegalCatalogTrack>): List<VerifiedTrackCluster> {
        if (tracks.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, MutableList<LegalCatalogTrack>>()
        for (track in tracks) {
            val identity = CanonicalTrackMatcher.extractIdentity(track.title, track.artist)
            val key = identity.canonicalKey.ifBlank {
                "${track.title.trim().lowercase()}|${track.artist.trim().lowercase()}"
            }
            grouped.getOrPut(key) { ArrayList() }.add(track)
        }

        return grouped.entries.map { (key, bucket) ->
            val scored = bucket
                .map { t -> t to scoreOriginality(t) }
                .sortedByDescending { it.second }
            val (bestTrack, bestScore) = scored.first()
            val bestIdentity = CanonicalTrackMatcher.extractIdentity(bestTrack.title, bestTrack.artist)
            val tier = when {
                bestIdentity.variantTag != null -> TrackOriginalityTier.ALTERNATE_VERSION
                bestScore >= 65 -> TrackOriginalityTier.VERIFIED_ORIGINAL
                else -> TrackOriginalityTier.CLEAN_RELEASE
            }
            val alternates = scored.drop(1).map { it.first }
            VerifiedTrackCluster(
                canonicalKey = key,
                primaryTrack = bestTrack,
                originalityTier = tier,
                originalityScore = bestScore,
                verifiedAlbumName = bestTrack.album,
                alternateVersions = alternates
            )
        }
    }

    /**
     * Optionally verifies a [VerifiedTrackCluster] against MusicBrainz + Cover Art Archive
     * to attach official release/film album name, year, studio duration, and high-res cover art.
     */
    suspend fun enrichWithMusicBrainz(cluster: VerifiedTrackCluster): VerifiedTrackCluster =
        withContext(Dispatchers.IO) {
            val cached = mbCache[cluster.canonicalKey]
            val meta = cached ?: fetchMusicBrainzRecording(
                title = cluster.primaryTrack.title,
                artist = cluster.primaryTrack.artist
            )?.also { mbCache[cluster.canonicalKey] = it }
                ?: return@withContext cluster

            val rescored = scoreOriginality(cluster.primaryTrack, officialDurationMs = meta.officialDurationMs)
            val primaryIdentity = CanonicalTrackMatcher.extractIdentity(
                cluster.primaryTrack.title,
                cluster.primaryTrack.artist
            )
            val upgradedTrack = cluster.primaryTrack.copy(
                album = meta.releaseTitle.ifBlank { cluster.primaryTrack.album },
                artworkUrl = cluster.primaryTrack.artworkUrl.ifBlank { meta.coverArtUrl }
            )
            val upgradedTier = when {
                primaryIdentity.variantTag != null -> TrackOriginalityTier.ALTERNATE_VERSION
                rescored >= 65 -> TrackOriginalityTier.VERIFIED_ORIGINAL
                else -> TrackOriginalityTier.CLEAN_RELEASE
            }
            cluster.copy(
                primaryTrack = upgradedTrack,
                originalityTier = upgradedTier,
                originalityScore = rescored,
                verifiedAlbumName = meta.releaseTitle.ifBlank { cluster.verifiedAlbumName },
                verifiedYear = meta.releaseYear,
                officialDurationMs = meta.officialDurationMs
            )
        }

    internal fun parseMusicBrainzRecordingJson(rawJson: String): CanonicalRecordingMetadata? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val recordings = root.optJSONArray("recordings") ?: return null
        if (recordings.length() == 0) return null
        val best = recordings.optJSONObject(0) ?: return null
        val title = best.optString("title").trim()
        if (title.isEmpty()) return null
        val lengthMs = best.optLong("length", 0L).coerceAtLeast(0L)
        val artist = best.optJSONArray("artist-credit")
            ?.optJSONObject(0)
            ?.optJSONObject("artist")
            ?.optString("name")
            ?.trim()
            .orEmpty()
        val releaseObj = best.optJSONArray("releases")?.optJSONObject(0)
        val releaseId = releaseObj?.optString("id")?.trim().orEmpty()
        val releaseTitle = releaseObj?.optString("title")?.trim().orEmpty()
        val releaseYear = releaseObj?.optString("date")?.trim()?.take(4)?.toIntOrNull() ?: 0
        val coverArtUrl = if (releaseId.isNotBlank()) {
            "$CAA_RELEASE_FRONT_ENDPOINT/$releaseId/front-500"
        } else ""
        return CanonicalRecordingMetadata(
            officialTitle = title,
            officialArtist = artist,
            releaseTitle = releaseTitle,
            releaseYear = releaseYear,
            officialDurationMs = lengthMs,
            coverArtUrl = coverArtUrl
        )
    }

    private fun fetchMusicBrainzRecording(title: String, artist: String): CanonicalRecordingMetadata? {
        if (!NetworkRateLimiter.allowRequest("mb_recording_verify", minIntervalMs = 1_100L)) return null
        val id = CanonicalTrackMatcher.extractIdentity(title, artist)
        if (id.cleanTitle.isBlank()) return null
        val query = buildString {
            append("recording:\"")
            append(id.cleanTitle)
            append('"')
            if (id.cleanArtist.isNotBlank() && !id.cleanArtist.equals("unknown artist", ignoreCase = true)) {
                append(" AND artist:\"")
                append(id.cleanArtist)
                append('"')
            }
        }
        val url = "$MB_RECORDING_ENDPOINT?query=${URLEncoder.encode(query, "UTF-8")}&limit=1&fmt=json"
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", AppVersion.USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.use { InputSanitizer.readBoundedUtf8(it, 512 * 1024) }
                parseMusicBrainzRecordingJson(body)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
