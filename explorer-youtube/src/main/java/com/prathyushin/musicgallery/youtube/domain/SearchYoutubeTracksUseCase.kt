package com.prathyushin.musicgallery.youtube.domain

import android.content.Context
import com.prathyushin.musicgallery.youtube.data.YoutubeCatalogRepository
import com.prathyushin.musicgallery.youtube.data.YoutubeSearchResult

class SearchYoutubeTracksUseCase {
    suspend operator fun invoke(
        context: Context,
        query: String,
        maxResults: Int = 15
    ): YoutubeSearchResult {
        return YoutubeCatalogRepository.searchMusic(
            context = context,
            query = query,
            maxResults = maxResults
        )
    }
}
