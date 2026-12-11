package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import kotlin.math.abs
import kotlin.math.roundToInt

data class TasteCard(
    val userName: String,
    val topArtists: List<String>,
    val avgEnergy: Float,
    val listenerRhythm: String
)

data class TasteBlendResult(
    val friendName: String,
    val compatibilityPercent: Int,
    val sharedArtists: List<String>,
    val blendTracks: List<Track>
)

/**
 * Phase 4 Peer-to-Peer Offline Taste Blend:
 * Export a compact JSON taste card and import a friend's card to compute an instant
 * offline compatibility score and generate a shared Blend playlist from local tracks.
 */
object TasteBlendEngine {

    fun serializeTasteCard(card: TasteCard): String {
        val artistsJson = card.topArtists.take(12).joinToString(",") { "\"${escape(it)}\"" }
        return """{"type":"music_gallery_taste_card","v":1,"userName":"${escape(card.userName)}","avgEnergy":${"%.3f".format(card.avgEnergy)},"rhythm":"${escape(card.listenerRhythm)}","topArtists":[$artistsJson]}"""
    }

    @Suppress("UNCHECKED_CAST")
    fun parseTasteCard(json: String): TasteCard? {
        val root = runCatching { MiniJsonParser(json).parseObject() }.getOrNull() ?: return null
        if ((root["type"] as? String) != "music_gallery_taste_card") return null
        val name = (root["userName"] as? String)?.ifBlank { "Friend" } ?: "Friend"
        val energy = (root["avgEnergy"] as? Number)?.toFloat()?.coerceIn(0f, 1f) ?: 0.5f
        val rhythm = (root["rhythm"] as? String).orEmpty()
        val artists = (root["topArtists"] as? List<Any?>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() }.orEmpty()
        return TasteCard(userName = name, topArtists = artists, avgEnergy = energy, listenerRhythm = rhythm)
    }

    fun computeBlend(
        myCard: TasteCard,
        friendCard: TasteCard,
        libraryTracks: List<Track>
    ): TasteBlendResult {
        val mySet = myCard.topArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val friendSet = friendCard.topArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val sharedNorm = mySet.intersect(friendSet)
        val unionSize = (mySet + friendSet).size.coerceAtLeast(1)

        val artistOverlap = sharedNorm.size.toFloat() / unionSize.toFloat()
        val energyFit = 1f - abs(myCard.avgEnergy - friendCard.avgEnergy).coerceIn(0f, 1f)
        val rawScore = (0.55f * artistOverlap + 0.45f * energyFit).coerceIn(0.15f, 0.99f)
        val percent = (rawScore * 100f).roundToInt().coerceIn(15, 99)

        val combinedArtists = mySet + friendSet
        val sharedDisplay = friendCard.topArtists.filter { it.trim().lowercase() in sharedNorm }
        val blendTracks = libraryTracks
            .filter { it.artist.trim().lowercase() in combinedArtists }
            .ifEmpty { libraryTracks.shuffled() }
            .take(25)

        return TasteBlendResult(
            friendName = friendCard.userName,
            compatibilityPercent = percent,
            sharedArtists = sharedDisplay,
            blendTracks = blendTracks
        )
    }

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
