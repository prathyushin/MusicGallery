package com.prathyushin.musicgallery.intelligence

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.TrackIdentity
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import com.prathyushin.musicgallery.radio.MoodCluster

/**
 * Lightweight on-device Music Knowledge Graph (Unified Intelligence Blueprint §7 & Phase 5).
 *
 * Connects tracks, recordings, albums, artists, collaborators, playlists, and mood/language clusters
 * without requiring a heavyweight external graph database. Rebuildable on-device from library + catalog tracks.
 */
data class RecordingMatch(
    val canonicalKey: String,
    val primaryTrack: Track,
    val alternateVersions: List<Track>,
    val confidence: Double
)

data class CollaboratorEdge(
    val artist: String,
    val collaborator: String,
    val sharedTrackCount: Int,
    val weight: Double
)

data class PlaylistDnaProfile(
    val playlistName: String,
    val trackCount: Int,
    val topArtists: List<Pair<String, Int>>,
    val dominantMood: MoodCluster,
    val artistDiversityRatio: Double,
    val distinctRecordingCount: Int
)

class MusicKnowledgeGraph(
    tracks: List<Track> = emptyList()
) {
    private val tracksByIdentity = LinkedHashMap<String, Track>()
    private val recordingClusters = LinkedHashMap<String, MutableList<Track>>()
    private val albumIndex = LinkedHashMap<String, MutableList<Track>>()
    private val collaboratorCounts = LinkedHashMap<String, MutableMap<String, Int>>()
    private val artistMoodCounts = LinkedHashMap<String, MutableMap<MoodCluster, Int>>()

    init {
        if (tracks.isNotEmpty()) {
            ingestTracks(tracks)
        }
    }

    @Synchronized
    fun ingestTracks(tracks: List<Track>) {
        for (track in tracks) {
            val identity = StagedUnifiedRecommendationEngine.resolveIdentity(track)
            if (tracksByIdentity.containsKey(identity.stableKey)) continue
            tracksByIdentity[identity.stableKey] = track

            // 1. Track -> Recording (canonical composition clustering for remasters/live/slowed versions)
            val recKey = HybridEndlessQueueEngine.canonicalCompositionKey(track)
            if (recKey.isNotBlank()) {
                recordingClusters.getOrPut(recKey) { ArrayList() }.add(track)
            }

            // 2. Track -> Album
            val albumNorm = track.album.trim().lowercase()
            if (albumNorm.isNotBlank() && albumNorm != "single" && albumNorm != "unknown album") {
                albumIndex.getOrPut(albumNorm) { ArrayList() }.add(track)
            }

            // 3. Artist -> Collaborator (splits multi-artist credits like "K. S. Chithra, Vidyasagar", "feat.", "&")
            val artists = splitArtists(track.artist)
            if (artists.size >= 2) {
                for (i in artists.indices) {
                    for (j in artists.indices) {
                        if (i == j) continue
                        val a = artists[i]
                        val b = artists[j]
                        val edges = collaboratorCounts.getOrPut(a) { LinkedHashMap() }
                        edges[b] = (edges[b] ?: 0) + 1
                    }
                }
            }

            // 4. Artist -> Mood / Language context
            val mood = HybridEndlessQueueEngine.classifyTrackVibe(track).cluster
            for (a in artists) {
                val mMap = artistMoodCounts.getOrPut(a) { LinkedHashMap() }
                mMap[mood] = (mMap[mood] ?: 0) + 1
            }
        }
    }

    /**
     * Resolves a track to its canonical recording cluster, separating the cleanest primary
     * recording from remasters, live sessions, or derivative edits (Blueprint §7).
     */
    @Synchronized
    fun resolveRecordingCluster(track: Track): RecordingMatch {
        val key = HybridEndlessQueueEngine.canonicalCompositionKey(track)
        val group = recordingClusters[key].orEmpty().ifEmpty { listOf(track) }
        val sorted = group.sortedWith(
            compareBy<Track> { HybridEndlessQueueEngine.isDerivativeEdit(it) }
                .thenBy { HybridEndlessQueueEngine.isOnlineTrack(it) }
                .thenByDescending { it.durationMs }
        )
        val primary = sorted.first()
        val alts = sorted.drop(1)
        val confidence = if (group.size > 1) 0.92 else 0.78
        return RecordingMatch(
            canonicalKey = key,
            primaryTrack = primary,
            alternateVersions = alts,
            confidence = confidence
        )
    }

    /**
     * Returns tracks from the same album that have not yet been played in the current session
     * (Album completion & missing-track suggestions, Blueprint §7).
     */
    @Synchronized
    fun missingAlbumTracks(albumName: String, alreadyPlayedIds: Set<Long>): List<Track> {
        val norm = albumName.trim().lowercase()
        return albumIndex[norm].orEmpty().filter { it.id !in alreadyPlayedIds }
    }

    /**
     * Returns ranked collaborators for a given artist based on co-credited tracks.
     */
    @Synchronized
    fun relatedCollaborators(artistName: String, limit: Int = 6): List<CollaboratorEdge> {
        val norm = artistName.trim().lowercase()
        val edges = collaboratorCounts[norm] ?: return emptyList()
        val total = edges.values.sum().coerceAtLeast(1).toDouble()
        return edges.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { (collab, count) ->
                CollaboratorEdge(
                    artist = norm,
                    collaborator = collab,
                    sharedTrackCount = count,
                    weight = (count.toDouble() / total).coerceIn(0.0, 1.0)
                )
            }
    }

    /**
     * Computes Playlist DNA (dominant artists, mood cluster, artist diversity ratio, distinct recordings).
     */
    @Synchronized
    fun analyzePlaylistDna(playlistName: String, playlistTracks: List<Track>): PlaylistDnaProfile {
        if (playlistTracks.isEmpty()) {
            return PlaylistDnaProfile(
                playlistName = playlistName,
                trackCount = 0,
                topArtists = emptyList(),
                dominantMood = MoodCluster.CHILL_MELODIC,
                artistDiversityRatio = 0.0,
                distinctRecordingCount = 0
            )
        }
        val artistCounts = LinkedHashMap<String, Int>()
        val moodCounts = LinkedHashMap<MoodCluster, Int>()
        val distinctRecordings = HashSet<String>()

        for (t in playlistTracks) {
            val primaryArtist = splitArtists(t.artist).firstOrNull() ?: t.artist.trim().lowercase().ifBlank { "unknown" }
            artistCounts[primaryArtist] = (artistCounts[primaryArtist] ?: 0) + 1
            val mood = HybridEndlessQueueEngine.classifyTrackVibe(t).cluster
            moodCounts[mood] = (moodCounts[mood] ?: 0) + 1
            distinctRecordings += HybridEndlessQueueEngine.canonicalCompositionKey(t).ifBlank { t.id.toString() }
        }

        val topArtists = artistCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }
        val dominantMood = moodCounts.maxByOrNull { it.value }?.key ?: MoodCluster.CHILL_MELODIC
        val diversity = artistCounts.size.toDouble() / playlistTracks.size.toDouble()

        return PlaylistDnaProfile(
            playlistName = playlistName,
            trackCount = playlistTracks.size,
            topArtists = topArtists,
            dominantMood = dominantMood,
            artistDiversityRatio = diversity.coerceIn(0.0, 1.0),
            distinctRecordingCount = distinctRecordings.size
        )
    }

    @Synchronized
    fun indexedTrackCount(): Int = tracksByIdentity.size

    @Synchronized
    fun recordingClusterCount(): Int = recordingClusters.size

    companion object {
        private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|&|\b(?:feat|ft)\.?(?:\s+|$)|\bx\b|/)\s*""", RegexOption.IGNORE_CASE)

        fun splitArtists(rawArtist: String): List<String> {
            return rawArtist
                .split(ARTIST_SPLIT_REGEX)
                .map { it.trim().lowercase() }
                .filter { it.length >= 2 && it != "unknown" && it != "various artists" }
                .distinct()
        }
    }
}
