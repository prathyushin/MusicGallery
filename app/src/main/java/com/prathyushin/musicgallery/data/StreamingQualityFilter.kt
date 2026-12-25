package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import kotlin.math.ln

/**
 * Unified content quality & curation gate for all streaming catalogs and Home Screen feeds.
 *
 * Enforces:
 * 1. Full-length music only (rejects 2-3s clips, loops, sound effects, ringtones, and sub-60s audio).
 * 2. Zero religious, devotional, sermon, or worship content across streaming & home discovery.
 * 3. High-artwork + real listener engagement ranking (plays, likes, reposts) for Home Screen picks.
 */
object StreamingQualityFilter {

    /** Minimum duration for any music track in streaming feeds (60 seconds). */
    const val MIN_STREAMING_SONG_MS: Long = 60_000L

    /** Preferred minimum duration for Home Screen featured songs (90 seconds). */
    const val MIN_HOME_FEATURED_MS: Long = 90_000L

    private val NON_SONG_SFX_REGEX = Regex(
        pattern = "\\b(sfx|sound\\s*effect|sound\\s*effects|foley|ringtone|notification\\s*tone|alarm\\s*tone|test\\s*tone|one[\\s\\-]?shot|sample\\s*pack|drum\\s*loop|voice\\s*memo|recording\\s*test|jingle|bumper|stinger|intro\\s*clip|outro\\s*clip)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val RELIGIOUS_CONTENT_REGEX = Regex(
        pattern = "\\b(" +
            "religion|religious|devotional|worship|gospel|hymn|hymns|sermon|sermons|preach|preaching|pastor|priest|imam|rabbi|clergy|" +
            "bible|biblical|quran|qur'an|koran|torah|talmud|bhagavad\\s*gita|scripture|psalm|psalms|testament|" +
            "jesus|christ|christian|christianity|catholic|baptist|pentecostal|evangelical|church|cathedral|chapel|hallelujah|alleluia|amen|messiah|savior|saviour|" +
            "allah|islam|islamic|muslim|mosque|masjid|nasheed|naat|hamd|azan|adhan|ramadan|ramzan|eid|mappila\\s*devotional|" +
            "hindu|hinduism|temple|mandir|bhajan|bhajans|kirtan|keertan|aarti|arti|mantra|mantras|stotram|stotra|chalisa|suprabhatam|pooja|puja|" +
            "shiva|krishna|rama|vishnu|ganesh|ganesha|hanuman|durga|lakshmi|saraswati|murugan|ayyappa|sai\\s*baba|devi|radha|govinda|narayana|mahadev|" +
            "buddha|buddhist|buddhism|sikh|sikhism|gurbani|shabad|waheguru|gurdwara|jain|jainism|" +
            "prayer|prayers|chant|chants|chanting|blessing|blessings|holy\\s*spirit|lord\\s*jesus|praise\\s*the\\s*lord|praise\\s*god|god\\s*bless|" +
            "qawwali|sufi\\s*devotional|spiritual\\s*sermon|spiritual\\s*discourse|pravachan|satsang|katha" +
            ")\\b",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Returns true if any supplied metadata string contains religious, devotional, or sermon terms.
     */
    fun containsReligiousContent(vararg fields: String?): Boolean {
        for (field in fields) {
            if (field.isNullOrBlank()) continue
            if (RELIGIOUS_CONTENT_REGEX.containsMatchIn(field)) return true
        }
        return false
    }

    /**
     * Returns true if metadata indicates a non-song sound effect, loop, ringtone, or test clip.
     */
    fun isNonSongClip(vararg fields: String?): Boolean {
        for (field in fields) {
            if (field.isNullOrBlank()) continue
            if (NON_SONG_SFX_REGEX.containsMatchIn(field)) return true
        }
        return false
    }

    /**
     * Strict eligibility check for streaming music tracks across all catalogs.
     * - Rejects short clips (< 60s; or unknown 0ms duration when [allowUnknownDuration] is false)
     * - Rejects sound effects / loops / ringtones
     * - Rejects all religious / devotional / sermon content
     */
    fun isEligibleStreamingSong(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long,
        extraText: String = "",
        allowUnknownDuration: Boolean = false
    ): Boolean {
        if (title.isBlank()) return false
        if (durationMs > 0L && durationMs < MIN_STREAMING_SONG_MS) return false
        if (durationMs <= 0L && !allowUnknownDuration) return false
        if (isNonSongClip(title, album, extraText)) return false
        if (containsReligiousContent(title, artist, album, extraText)) return false
        return true
    }

    fun isEligibleStreamingTrack(
        track: LegalCatalogTrack,
        allowUnknownDuration: Boolean = false
    ): Boolean = isEligibleStreamingSong(
        title = track.title,
        artist = track.artist,
        album = track.album,
        durationMs = track.durationMs,
        extraText = "${track.attributionText} ${track.licenseBadge}",
        allowUnknownDuration = allowUnknownDuration
    )

    /**
     * Eligibility check for local or streamed [Track] items surfaced on the Home Screen.
     */
    fun isEligibleHomeTrack(track: Track): Boolean {
        if (track.title.isBlank()) return false
        if (track.durationMs in 1L until MIN_STREAMING_SONG_MS) return false
        if (isNonSongClip(track.title, track.album, track.folderName)) return false
        if (containsReligiousContent(track.title, track.artist, track.album, track.folderName)) return false
        return true
    }

    /**
     * Checks whether a streaming track meets the higher bar for the Home Screen featured showcase:
     * full-length (>= 90s), real HTTPS cover artwork, clean metadata, and zero religious content.
     */
    fun isEligibleHomeFeaturedStreamingTrack(track: LegalCatalogTrack): Boolean {
        if (!isEligibleStreamingTrack(track, allowUnknownDuration = false)) return false
        if (track.durationMs < MIN_HOME_FEATURED_MS) return false
        val art = track.artworkUrl.trim()
        if (!art.startsWith("https://")) return false
        if (track.artist.isBlank() || track.artist.equals("Unknown Artist", ignoreCase = true)) return false
        return true
    }

    /**
     * Computes a composite curation score for ranking online streaming tracks on the Home Screen
     * based on real listener engagement (plays, likes, reposts), song length sweet spot, and artwork.
     */
    fun homeCuratedScore(track: LegalCatalogTrack): Double {
        val weightedEngagement = (track.favoriteCount.coerceAtLeast(0L) * 5L) +
            (track.repostCount.coerceAtLeast(0L) * 8L) +
            track.playCount.coerceAtLeast(0L)
        val engagementScore = ln(1.0 + weightedEngagement.toDouble()) * 12.0

        // Sweet-spot song duration: 2:00 to 6:00 gets top score
        val durationBonus = when (track.durationMs) {
            in 120_000L..360_000L -> 15.0
            in 90_000L..480_000L -> 8.0
            else -> 0.0
        }

        val artworkBonus = if (track.artworkUrl.startsWith("https://")) 10.0 else 0.0
        val downloadBonus = if (track.downloadAllowed) 4.0 else 0.0
        return engagementScore + durationBonus + artworkBonus + downloadBonus
    }

    /**
     * Formats real listener engagement cleanly for UI cards (e.g. "18.4K plays · 920 likes").
     */
    fun formatEngagementLabel(playCount: Long, favoriteCount: Long): String {
        val parts = ArrayList<String>(2)
        if (playCount > 0L) parts += "${formatCompactCount(playCount)} plays"
        if (favoriteCount > 0L) parts += "${formatCompactCount(favoriteCount)} likes"
        return parts.joinToString(" · ")
    }

    private fun formatCompactCount(count: Long): String {
        return when {
            count >= 1_000_000L -> "%.1fM".format(count / 1_000_000.0)
            count >= 1_000L -> "%.1fK".format(count / 1_000.0)
            else -> count.toString()
        }
    }
}
