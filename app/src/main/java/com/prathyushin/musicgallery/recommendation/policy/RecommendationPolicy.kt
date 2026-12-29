package com.prathyushin.musicgallery.recommendation.policy

import com.prathyushin.musicgallery.data.LibraryAudioFilter
import com.prathyushin.musicgallery.data.sources.JioSaavnSourceAdapter
import com.prathyushin.musicgallery.model.Track

/**
 * Policy layer enforcing recommendation eligibility, duration rules, availability,
 * and version-aware duplicate control (studio vs. live vs. acoustic vs. remix vs. cover).
 */
object RecommendationPolicy {

    const val MIN_VERIFIED_DURATION_MS: Long = LibraryAudioFilter.MIN_TRACK_DURATION_MS

    private val VERSION_MARKERS = listOf(
        "live",
        "acoustic",
        "unplugged",
        "remix",
        "remaster",
        "remastered",
        "cover",
        "instrumental",
        "karaoke",
        "slowed",
        "reverb",
        "radio edit",
        "demo"
    )

    /**
     * A recording is duration-eligible for recommendation indexing only when its duration is
     * verified and at least 15,000 ms (Spec Section 12).
     */
    fun isDurationEligible(durationMs: Long, durationIsVerified: Boolean = true): Boolean {
        return durationIsVerified && durationMs >= MIN_VERIFIED_DURATION_MS
    }

    /**
     * Enforces provider data-isolation boundaries (e.g. JioSaavn API Policy Section E.6:
     * no ML/AI ingestion or profiling without explicit written authorization).
     */
    fun isProviderSourceRestricted(sourceProviderId: String?): Boolean {
        val normalized = sourceProviderId?.trim()?.lowercase().orEmpty()
        if (normalized == JioSaavnSourceAdapter.SOURCE_ID || normalized == "saavn") {
            return !JioSaavnSourceAdapter.isPersonalizationSignalPermitted()
        }
        return false
    }

    fun isTrackEligibleForPersonalization(track: Track): Boolean {
        if (JioSaavnSourceAdapter.isJioSaavnTrack(track)) {
            return JioSaavnSourceAdapter.isPersonalizationSignalPermitted()
        }
        return true
    }

    /**
     * Extracts a version-preserving canonical recording key so different versions
     * (studio original, live, acoustic, remix, remaster, cover) are kept distinct while
     * identical re-uploads of the same recording are deduplicated cleanly.
     */
    fun versionAwareIdentityKey(
        title: String,
        artist: String,
        isrc: String? = null,
        musicBrainzId: String? = null,
        contentFingerprint: String? = null
    ): String {
        if (!isrc.isNullOrBlank()) return "isrc:${isrc.trim().uppercase()}"
        if (!musicBrainzId.isNullOrBlank()) return "mbid:${musicBrainzId.trim().lowercase()}"
        if (!contentFingerprint.isNullOrBlank()) return "fp:${contentFingerprint.trim().lowercase()}"

        val rawTitle = title.trim().lowercase()
        val versionTag = extractVersionTag(rawTitle)
        val baseTitle = stripNoise(rawTitle, versionTag)
        val normArtist = artist.trim().lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        return "meta:$normArtist|$baseTitle|$versionTag"
    }

    fun extractVersionTag(lowerTitle: String): String {
        val found = VERSION_MARKERS.filter { marker ->
            Regex("\\b${Regex.escape(marker)}\\b").containsMatchIn(lowerTitle)
        }
        return if (found.isEmpty()) "studio" else found.sorted().joinToString("+")
    }

    private fun stripNoise(lowerTitle: String, versionTag: String): String {
        var cleaned = lowerTitle
            .replace(Regex("\\((official|audio|video|lyric|lyrics|hd|hq|4k)[^)]*\\)"), " ")
            .replace(Regex("\\[(official|audio|video|lyric|lyrics|hd|hq|4k)[^\\]]*\\]"), " ")
        if (versionTag != "studio") {
            for (marker in versionTag.split("+")) {
                cleaned = cleaned.replace(Regex("\\b${Regex.escape(marker)}\\b"), " ")
            }
        }
        return cleaned.replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}
