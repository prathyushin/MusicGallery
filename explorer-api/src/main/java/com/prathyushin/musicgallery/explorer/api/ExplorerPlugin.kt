package com.prathyushin.musicgallery.explorer.api

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.io.File

/**
 * Pure, immutable result model shared across the :explorer-api boundary.
 */
data class ExplorerTrackResult(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val durationMs: Long = 0L,
    val externalUrl: String = ""
)

/**
 * Isolated plugin boundary for optional Explorer sources.
 * Implementations must never depend on :app, the main playback queue, local library, or download manager.
 */
interface ExplorerSourcePlugin {
    val id: String
    val displayLabel: String

    fun tempCacheDirectory(context: Context): File
    fun clearCache(context: Context): Long

    @Composable
    fun Content(
        accentColor: Color,
        onRequestAudioFocusPauseMainPlayer: () -> Unit,
        onFallbackToOpenCatalogs: () -> Unit,
        modifier: Modifier
    )
}
