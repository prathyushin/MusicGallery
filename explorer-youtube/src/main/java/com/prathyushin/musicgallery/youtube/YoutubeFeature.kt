package com.prathyushin.musicgallery.youtube

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.prathyushin.musicgallery.explorer.api.ExplorerSourcePlugin
import com.prathyushin.musicgallery.youtube.data.YoutubeTempCache
import com.prathyushin.musicgallery.youtube.ui.YoutubeExplorerScreen
import java.io.File

/**
 * Single disposable entry point for the :explorer-youtube module.
 * Compiled ONLY into the `direct` productFlavor via `directImplementation(project(":explorer-youtube"))`.
 * Never exists in the `play` productFlavor APK.
 */
object YoutubeFeature : ExplorerSourcePlugin {
    override val id: String = "explorer-youtube"
    override val displayLabel: String = "YouTube Music"

    override fun tempCacheDirectory(context: Context): File =
        YoutubeTempCache.cacheDir(context)

    override fun clearCache(context: Context): Long =
        YoutubeTempCache.clearAll(context)

    @Composable
    override fun Content(
        accentColor: Color,
        onRequestAudioFocusPauseMainPlayer: () -> Unit,
        onFallbackToOpenCatalogs: () -> Unit,
        modifier: Modifier
    ) {
        YoutubeExplorerScreen(
            accentColor = accentColor,
            onRequestPauseMainPlayer = onRequestAudioFocusPauseMainPlayer,
            onFallbackToOpenCatalogs = onFallbackToOpenCatalogs,
            modifier = modifier
        )
    }
}
