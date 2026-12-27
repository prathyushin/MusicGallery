package com.prathyushin.musicgallery.youtube.data

data class YoutubeTrackItem(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val musicWatchUrl: String = "https://music.youtube.com/watch?v=$videoId",
    val webWatchUrl: String = "https://www.youtube.com/watch?v=$videoId"
)

data class YoutubeCacheStats(
    val directoryPath: String,
    val fileCount: Int,
    val totalBytes: Long
)

sealed class YoutubeSearchResult {
    data class Success(val items: List<YoutubeTrackItem>, val fromCache: Boolean = false) : YoutubeSearchResult()
    data class MissingApiKey(val query: String) : YoutubeSearchResult()
    data class Error(val message: String) : YoutubeSearchResult()
}
