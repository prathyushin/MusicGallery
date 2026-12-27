package com.prathyushin.musicgallery.explorer.api

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.io.File

/**
 * Isolated plugin boundary for optional Explorer sources.
 * Implementations must never depend on :app, the main playback queue, local library, or download manager.
 */
interface ExplorerPlugin {
    val id: String
    val displayLabel: String

    fun tempCacheDirectory(context: Context): File
    fun clearTempCache(context: Context): Long

    @Composable
    fun Content(
        accentColor: Color,
        onRequestPauseMainPlayer: () -> Unit,
        onFallbackToOpenCatalogs: () -> Unit,
        modifier: Modifier
    )
}
