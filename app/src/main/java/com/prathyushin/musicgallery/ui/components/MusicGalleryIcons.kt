package com.prathyushin.musicgallery.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Centralized domain-specific icon registry for Music Gallery.
 * Provides concrete acoustic, playback, library, and studio iconography.
 */
object MusicGalleryIcons {
    val AudioEngine: ImageVector = Icons.Rounded.GraphicEq
    val Equalizer: ImageVector = Icons.Rounded.Equalizer
    val SpatialAudio: ImageVector = Icons.Rounded.SurroundSound
    val HiResAudio: ImageVector = Icons.Rounded.HighQuality
    val SmartQueue: ImageVector = Icons.AutoMirrored.Rounded.QueueMusic
    val ThemePalette: ImageVector = Icons.Rounded.Palette
    val StudioTune: ImageVector = Icons.Rounded.Tune
    val SyncedLyrics: ImageVector = Icons.Rounded.Lyrics
    val LiveRadio: ImageVector = Icons.Rounded.Radio
    val ListeningInsights: ImageVector = Icons.Rounded.Insights
    val AppUpdate: ImageVector = Icons.Rounded.SystemUpdate
}
