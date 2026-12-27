package com.prathyushin.musicgallery.explorer

import com.prathyushin.musicgallery.explorer.api.ExplorerSourcePlugin
import com.prathyushin.musicgallery.youtube.YoutubeFeature

/**
 * Direct/GitHub distribution flavor registry: exposes the isolated :explorer-youtube plugin.
 */
object ExplorerPluginRegistry {
    val youtubePlugin: ExplorerSourcePlugin? = YoutubeFeature
}
