package com.prathyushin.musicgallery.model

import kotlin.math.abs

/**
 * Unified sealed source representation for hybrid local + streaming playback.
 * Keeps UI rendering decoupled from network transport while preserving deterministic
 * cross-source identity (`stableTrackKey`) and offline-first local playback.
 */
sealed interface TrackSource {
    val sourceType: String

    data class LocalFile(
        val contentUri: String,
        val filePath: String,
        val fileSizeBytes: Long = 0L
    ) : TrackSource {
        override val sourceType: String get() = "LOCAL"
    }

    data class PodcastEpisodeSource(
        val feedUrl: String,
        val enclosureUrl: String,
        val localPath: String? = null
    ) : TrackSource {
        override val sourceType: String get() = "PODCAST"
    }

    data class SelfHosted(
        val serverId: String,
        val protocol: String, // "OPENSUBSONIC" or "JELLYFIN"
        val remoteItemId: String
    ) : TrackSource {
        override val sourceType: String get() = "SELF_HOSTED"
    }

    data class OpenCatalog(
        val providerId: String, // "AUDIUS", "JAMENDO", "SOUNDCLOUD", "INTERNET_ARCHIVE", "RADIO_BROWSER"
        val remoteItemId: String
    ) : TrackSource {
        override val sourceType: String get() = "OPEN_CATALOG"
    }

    data class PluginStream(
        val pluginId: String,
        val remoteItemId: String,
        val resolutionPayload: String = ""
    ) : TrackSource {
        override val sourceType: String get() = "PLUGIN"
    }
}

enum class SourceCapability {
    SEARCH,
    BROWSE,
    STREAM_PROGRESSIVE,
    STREAM_HLS,
    DOWNLOAD,
    LOSSLESS_FLAC,
    LYRICS,
    SCROBBLE,
    TRANSCODE_NEGOTIATION
}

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
    val year: Int = 0,
    val source: TrackSource? = null,
    val stableTrackKey: String = "",
    val serverLoudnessDb: Float? = null
) {
    /** Resolves the effective sealed [TrackSource], inferring safely for legacy Track constructors. */
    fun resolvedSource(): TrackSource {
        source?.let { return it }
        val uri = contentUri?.trim().orEmpty()
        val lower = uri.lowercase()
        val folderLower = folderName.lowercase()
        return when {
            lower.startsWith("mg-stream://") || lower.startsWith("mg://") -> {
                val withoutScheme = uri.substringAfter("://")
                val provider = withoutScheme.substringBefore('/').lowercase()
                val itemId = withoutScheme.substringAfter('/', "").substringBefore('?')
                when {
                    provider.startsWith("plugin:") -> TrackSource.PluginStream(
                        pluginId = provider.removePrefix("plugin:"),
                        remoteItemId = itemId
                    )
                    provider == "subsonic" || provider == "opensubsonic" -> TrackSource.SelfHosted(
                        serverId = "default",
                        protocol = "OPENSUBSONIC",
                        remoteItemId = itemId
                    )
                    provider == "jellyfin" -> TrackSource.SelfHosted(
                        serverId = "default",
                        protocol = "JELLYFIN",
                        remoteItemId = itemId
                    )
                    else -> TrackSource.OpenCatalog(
                        providerId = provider.uppercase(),
                        remoteItemId = itemId
                    )
                }
            }
            lower.startsWith("http://") || lower.startsWith("https://") -> {
                when {
                    folderLower.contains("podcast") -> TrackSource.PodcastEpisodeSource(
                        feedUrl = folderPath,
                        enclosureUrl = uri
                    )
                    folderLower.contains("subsonic") || folderLower.contains("navidrome") || folderLower.contains("self-hosted") ->
                        TrackSource.SelfHosted("default", "OPENSUBSONIC", abs(id).toString())
                    folderLower.contains("jellyfin") ->
                        TrackSource.SelfHosted("default", "JELLYFIN", abs(id).toString())
                    else -> TrackSource.OpenCatalog(
                        providerId = folderName.ifBlank { "ONLINE" }.uppercase(),
                        remoteItemId = abs(id).toString()
                    )
                }
            }
            else -> TrackSource.LocalFile(
                contentUri = uri,
                filePath = filePath
            )
        }
    }

    /** Canonical cross-source track identity key (local fingerprint or deterministic remote key). */
    fun resolvedStableKey(): String {
        if (stableTrackKey.isNotBlank()) return stableTrackKey
        return when (val s = resolvedSource()) {
            is TrackSource.LocalFile -> "local:$id:${s.fileSizeBytes}"
            is TrackSource.PodcastEpisodeSource -> "podcast:${abs(s.enclosureUrl.hashCode())}"
            is TrackSource.SelfHosted -> "selfhosted:${s.protocol.lowercase()}:${s.serverId}:${s.remoteItemId}"
            is TrackSource.OpenCatalog -> "open:${s.providerId.lowercase()}:${s.remoteItemId}"
            is TrackSource.PluginStream -> "plugin:${s.pluginId}:${s.remoteItemId}"
        }
    }

    /** Normalized (title, artist, 5-second duration bucket) key for cross-source history linking. */
    fun normalizedMatchKey(): String {
        val normTitle = normalizeIdentityToken(title)
        val normArtist = normalizeIdentityToken(artist)
        val durationBucket = (durationMs.coerceAtLeast(0L) / 5_000L)
        return "$normTitle|$normArtist|$durationBucket"
    }

    val isRemoteStream: Boolean
        get() = resolvedSource() !is TrackSource.LocalFile

    companion object {
        fun normalizeIdentityToken(raw: String): String {
            return raw.lowercase()
                .replace(Regex("\\([^)]*\\)|\\[[^\\]]*\\]"), " ")
                .replace(Regex("[^a-z0-9\\p{L}]+"), " ")
                .trim()
                .replace(Regex("\\s+"), " ")
        }
    }
}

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
