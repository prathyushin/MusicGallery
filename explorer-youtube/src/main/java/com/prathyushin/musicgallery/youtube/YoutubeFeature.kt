package com.prathyushin.musicgallery.youtube

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.prathyushin.musicgallery.explorer.api.ExplorerPlugin
import com.prathyushin.musicgallery.youtube.data.YoutubeTempCache
import com.prathyushin.musicgallery.youtube.ui.YoutubeExplorerScreen
import java.io.File

/**
 * Single disposable entry point for the :explorer-youtube module.
 * To remove the entire feature in one release:
 * 1. Set ExplorerFeatureFlags remote/local toggle to false
 * 2. Remove :explorer-youtube from settings.gradle.kts and app/build.gradle.kts
 * 3. Remove the Explorer segmented tab hook in MainActivity.kt
 */
object YoutubeFeature : ExplorerPlugin {
    override val id: String = "explorer-youtube"
    override val displayLabel: String = "YouTube Music"

    override fun tempCacheDirectory(context: Context): File =
        YoutubeTempCache.cacheDir(context)

    override fun clearTempCache(context: Context): Long =
        YoutubeTempCache.clearAll(context)

    @Composable
    override fun Content(
        accentColor: Color,
        onRequestPauseMainPlayer: () -> Unit,
        onFallbackToOpenCatalogs: () -> Unit,
        modifier: Modifier
    ) {
        YoutubeExplorerScreen(
            accentColor = accentColor,
            onRequestPauseMainPlayer = onRequestPauseMainPlayer,
            onFallbackToOpenCatalogs = onFallbackToOpenCatalogs,
            modifier = modifier
        )
    }
}
