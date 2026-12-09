package com.prathyushin.musicgallery.model

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String? = null,
    val contentUri: String? = null,
    val albumId: Long = 0L,
    val folderPath: String = "",
    val folderName: String = "",
    val filePath: String = "",
    val dateAdded: Long = 0L,
    val trackNumber: Int = 0,
    val year: Int = 0
)

data class AlbumGroup(
    val id: Long,
    val name: String,
    val artist: String,
    val artworkUri: String?,
    val tracks: List<Track>
)

data class ArtistGroup(
    val name: String,
    val artworkUri: String?,
    val albumCount: Int,
    val tracks: List<Track>
)

data class FolderGroup(
    val path: String,
    val name: String,
    val tracks: List<Track>
)

data class Playlist(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val trackIds: List<Long>
)

data class TopArtistStat(
    val artist: String,
    val playCount: Int,
    val artworkUri: String?
)

data class RepeatTrackStat(
    val track: Track,
    val playCount: Int
)

data class ListeningStats(
    val minutesPlayed: Long = 0L,
    val uniqueArtistsPlayed: Int = 0,
    val tracksPlayed: Int = 0,
    val topArtists: List<TopArtistStat> = emptyList(),
    val onRepeat: List<RepeatTrackStat> = emptyList()
)

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class PodcastShow(
    val id: String,
    val title: String,
    val author: String,
    val artworkUrl: String? = null,
    val feedUrl: String? = null,
    val description: String = ""
)

data class PodcastEpisode(
    val id: String,
    val showId: String,
    val title: String,
    val description: String = "",
    val audioUrl: String? = null,
    val publishedAt: Long = 0L,
    val durationMs: Long = 0L,
    val progressMs: Long = 0L,
    val artworkUrl: String? = null
)
