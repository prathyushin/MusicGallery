package com.prathyushin.musicgallery.ui.components

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AudioTechnicalInfo
import com.prathyushin.musicgallery.data.LibraryPinStore
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.ui.LiquidColors

data class TrackBadgeSpec(
    val label: String,
    val tint: Color,
    val background: Color,
    val border: Color
)

/**
 * Resolves a clean, unified source badge ("Local", "YT", "JioSaavn", "Open", "Self-Hosted", "Podcast")
 * consistent with MusicGallery's Liquid Glass aesthetic.
 */
fun resolveTrackSourceBadge(track: Track): TrackBadgeSpec {
    val uriLower = track.contentUri.orEmpty().lowercase()
    val folderLower = track.folderName.lowercase()
    val pathLower = track.filePath.lowercase()
    val source = track.resolvedSource()

    return when {
        uriLower.contains("jiosaavn") || folderLower.contains("jiosaavn") || pathLower.contains("jiosaavn") -> TrackBadgeSpec(
            label = "JioSaavn",
            tint = Color(0xFF5EEAD4),
            background = Color(0xFF14B8A6).copy(alpha = 0.16f),
            border = Color(0xFF5EEAD4).copy(alpha = 0.34f)
        )
        uriLower.contains("youtube") || uriLower.contains("ytclient") || uriLower.contains("yt_client") ||
            uriLower.contains("googlevideo") || folderLower.contains("youtube") || folderLower.contains("yt ") ||
            folderLower == "yt" -> TrackBadgeSpec(
            label = "YT",
            tint = Color(0xFFFF8A8A),
            background = Color(0xFFEF4444).copy(alpha = 0.16f),
            border = Color(0xFFFF8A8A).copy(alpha = 0.34f)
        )
        source is TrackSource.SelfHosted -> TrackBadgeSpec(
            label = "Self-Hosted",
            tint = Color(0xFFC4B5FD),
            background = Color(0xFF8B5CF6).copy(alpha = 0.16f),
            border = Color(0xFFC4B5FD).copy(alpha = 0.34f)
        )
        source is TrackSource.PodcastEpisodeSource -> TrackBadgeSpec(
            label = "Podcast",
            tint = Color(0xFFFCD34D),
            background = Color(0xFFF59E0B).copy(alpha = 0.16f),
            border = Color(0xFFFCD34D).copy(alpha = 0.32f)
        )
        source is TrackSource.OpenCatalog || source is TrackSource.PluginStream -> TrackBadgeSpec(
            label = "Open",
            tint = Color(0xFF93C5FD),
            background = Color(0xFF3B82F6).copy(alpha = 0.16f),
            border = Color(0xFF93C5FD).copy(alpha = 0.34f)
        )
        else -> TrackBadgeSpec(
            label = "Local",
            tint = Color.White.copy(alpha = 0.80f),
            background = Color.White.copy(alpha = 0.10f),
            border = Color.White.copy(alpha = 0.22f)
        )
    }
}

/**
 * Resolves a genuine audio quality tier ("Hi-Res", "Lossless", or "HQ") from technical info
 * or file/stream metadata. Returns null when quality is standard or unknown.
 */
fun resolveTrackQualityBadge(
    track: Track,
    audioInfo: AudioTechnicalInfo? = null
): TrackBadgeSpec? {
    val codec = audioInfo?.codec.orEmpty().uppercase()
    val mime = audioInfo?.mimeType.orEmpty().lowercase()
    val path = (audioInfo?.filePath.orEmpty().ifBlank { track.filePath } + " " + track.contentUri.orEmpty()).lowercase()
    val folder = track.folderName.lowercase()

    val isLosslessFormat = codec.contains("FLAC") || codec.contains("ALAC") || codec.contains("WAV") ||
        codec.contains("PCM") || codec.contains("AIFF") || codec.contains("APE") ||
        mime.contains("flac") || mime.contains("alac") || mime.contains("wav") ||
        path.endsWith(".flac") || path.contains(".flac?") ||
        path.endsWith(".wav") || path.endsWith(".alac") || path.endsWith(".aiff") || path.endsWith(".ape") ||
        folder.contains("lossless") || folder.contains("flac")

    val isHiRes = (isLosslessFormat && (audioInfo?.sampleRateHz ?: 0) > 48_000) ||
        path.contains("24bit") || path.contains("24-bit") || path.contains("hi-res") ||
        path.contains("96khz") || path.contains("192khz") || folder.contains("hi-res")

    return when {
        isHiRes -> TrackBadgeSpec(
            label = "Hi-Res",
            tint = Color(0xFFFDE68A),
            background = Color(0xFFF59E0B).copy(alpha = 0.20f),
            border = Color(0xFFFDE68A).copy(alpha = 0.44f)
        )
        isLosslessFormat -> TrackBadgeSpec(
            label = "Lossless",
            tint = Color(0xFF6EE7B7),
            background = Color(0xFF10B981).copy(alpha = 0.18f),
            border = Color(0xFF6EE7B7).copy(alpha = 0.40f)
        )
        (audioInfo?.bitrateKbps ?: 0) >= 256 || path.contains("320kbps") || path.contains("_320") -> TrackBadgeSpec(
            label = "HQ",
            tint = Color(0xFFBAE6FD),
            background = Color(0xFF0EA5E9).copy(alpha = 0.16f),
            border = Color(0xFFBAE6FD).copy(alpha = 0.34f)
        )
        else -> null
    }
}

@Composable
fun GlassMicroBadge(
    spec: TrackBadgeSpec,
    compact: Boolean = false,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(spec.background)
            .border(0.75.dp, spec.border, RoundedCornerShape(999.dp))
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 1.5.dp else 3.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = spec.tint,
                modifier = Modifier.size(if (compact) 10.dp else 12.dp)
            )
        }
        Text(
            text = spec.label,
            color = spec.tint,
            fontSize = if (compact) 9.5.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

@Composable
fun TrackBadgeRow(
    track: Track,
    audioInfo: AudioTechnicalInfo? = null,
    compact: Boolean = false,
    showLocalSource: Boolean = true,
    modifier: Modifier = Modifier
) {
    val sourceBadge = remember(track.id, track.contentUri, track.folderName, track.filePath) {
        resolveTrackSourceBadge(track)
    }
    val qualityBadge = remember(track.id, track.filePath, track.contentUri, audioInfo) {
        resolveTrackQualityBadge(track, audioInfo)
    }
    val showSource = showLocalSource || sourceBadge.label != "Local"
    if (!showSource && qualityBadge == null) return

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (qualityBadge != null) {
            GlassMicroBadge(
                spec = qualityBadge,
                compact = compact,
                icon = if (!compact) Icons.Rounded.HighQuality else null
            )
        }
        if (showSource) {
            GlassMicroBadge(
                spec = sourceBadge,
                compact = compact
            )
        }
    }
}

fun shareTrackIntent(context: Context, track: Track) {
    val shareUrl = track.contentUri?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val body = buildString {
        append("${track.title} — ${track.artist}")
        if (track.album.isNotBlank() && !track.album.equals("Unknown Album", ignoreCase = true)) {
            append("\nAlbum: ${track.album}")
        }
        if (shareUrl != null) {
            append("\n$shareUrl")
        }
        append("\n\nShared from Music Gallery")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "${track.title} — ${track.artist}")
        putExtra(Intent.EXTRA_TEXT, body)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share track"))
    }.onFailure {
        Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
    }
}

fun shareCollectionIntent(context: Context, title: String, subtitle: String, trackCount: Int) {
    val body = buildString {
        append(title)
        if (subtitle.isNotBlank()) append(" · $subtitle")
        append(" ($trackCount songs)")
        append("\n\nShared from Music Gallery")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share $title"))
    }.onFailure {
        Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Consistent Liquid Glass contextual bottom sheet triggered by long-press or overflow button
 * on any track across Local, Open Catalog, YouTube, JioSaavn, and Self-Hosted sources.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackContextActionSheet(
    track: Track,
    isFavorite: Boolean = false,
    onDismiss: () -> Unit,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onChangeArtwork: (() -> Unit)? = null,
    onInspectTrack: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null
) {
    val context = LocalContext.current
    LibraryPinStore.ensureLoaded(context)
    val pinnedItems by LibraryPinStore.pinnedItems.collectAsState()
    val pinKey = remember(track) { LibraryPinStore.trackPinKey(track) }
    val isPinned = remember(pinnedItems, pinKey) {
        pinnedItems.any { it.key == pinKey && it.type == com.prathyushin.musicgallery.data.PinTargetType.TRACK }
    }
    val canDownload = onDownload != null && track.isRemoteStream

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF14151C),
        contentColor = LiquidColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
        ) {
            // Header: Track artwork, title, artist + unified quality & source badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(track = track, size = 56.dp, cornerRadius = 14.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${track.artist} · ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    TrackBadgeRow(track = track, compact = true, showLocalSource = true)
                }
            }

            Spacer(Modifier.height(16.dp))

            // Quick Glass Tiles Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onPlayNext != null) {
                    GlassQuickTile(
                        icon = Icons.Rounded.SkipNext,
                        label = "Play next",
                        onClick = { onDismiss(); onPlayNext() },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (onAddToQueue != null) {
                    GlassQuickTile(
                        icon = Icons.Rounded.QueueMusic,
                        label = "Queue",
                        onClick = { onDismiss(); onAddToQueue() },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (onAddToPlaylist != null) {
                    GlassQuickTile(
                        icon = Icons.Rounded.PlaylistAdd,
                        label = "Playlist",
                        onClick = { onDismiss(); onAddToPlaylist() },
                        modifier = Modifier.weight(1f)
                    )
                }
                GlassQuickTile(
                    icon = Icons.Rounded.PushPin,
                    label = if (isPinned) "Unpin" else "Pin",
                    highlighted = isPinned,
                    onClick = {
                        val pinnedNow = LibraryPinStore.toggleTrackPin(context, track)
                        Toast.makeText(
                            context,
                            if (pinnedNow) "Pinned '${track.title}' to Library" else "Unpinned '${track.title}'",
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(Modifier.height(8.dp))

            // Detailed Contextual Actions
            if (canDownload) {
                ContextSheetActionRow(
                    icon = Icons.Rounded.Download,
                    title = "Download for offline",
                    subtitle = "Save to local library when available",
                    accentTint = Color(0xFF6EE7B7),
                    onClick = { onDismiss(); onDownload?.invoke() }
                )
            }

            if (onToggleFavorite != null) {
                ContextSheetActionRow(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    title = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                    accentTint = if (isFavorite) LiquidColors.CrimsonGlow else LiquidColors.TextPrimary,
                    onClick = { onDismiss(); onToggleFavorite() }
                )
            }

            if (onStartRadio != null) {
                ContextSheetActionRow(
                    icon = Icons.Rounded.Radio,
                    title = "Start mix / radio",
                    subtitle = "Queue similar tracks across your sources",
                    onClick = { onDismiss(); onStartRadio() }
                )
            }

            ContextSheetActionRow(
                icon = Icons.Rounded.IosShare,
                title = "Share",
                subtitle = "Send track info or link",
                onClick = {
                    onDismiss()
                    if (onShare != null) onShare() else shareTrackIntent(context, track)
                }
            )

            if (onInspectTrack != null) {
                ContextSheetActionRow(
                    icon = Icons.Rounded.Info,
                    title = "Track info & tags",
                    subtitle = "Codec, bitrate, file details & tag editor",
                    onClick = { onDismiss(); onInspectTrack() }
                )
            }

            if (onChangeArtwork != null) {
                ContextSheetActionRow(
                    icon = Icons.Rounded.Image,
                    title = "Change artwork",
                    onClick = { onDismiss(); onChangeArtwork() }
                )
            }
        }
    }
}

/**
 * Consistent Liquid Glass contextual bottom sheet for long-pressing Playlists, Albums, or Artists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionContextActionSheet(
    title: String,
    subtitle: String,
    typeLabel: String,
    trackCount: Int,
    coverTrack: Track?,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onPlayAll: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onTogglePin: () -> Unit,
    onShare: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF14151C),
        contentColor = LiquidColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (coverTrack != null) {
                    TrackArtwork(track = coverTrack, size = 54.dp, cornerRadius = 14.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(LiquidColors.Accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = LiquidColors.Accent)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$typeLabel · $subtitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Spacer(Modifier.height(8.dp))

            if (onPlayAll != null) {
                ContextSheetActionRow(
                    icon = Icons.Rounded.PlayArrow,
                    title = "Play all",
                    onClick = { onDismiss(); onPlayAll() }
                )
            }
            if (onShuffle != null) {
                ContextSheetActionRow(
                    icon = Icons.Rounded.Shuffle,
                    title = "Shuffle",
                    onClick = { onDismiss(); onShuffle() }
                )
            }
            ContextSheetActionRow(
                icon = Icons.Rounded.PushPin,
                title = if (isPinned) "Unpin from Library" else "Pin to Library",
                subtitle = if (isPinned) "Remove from top of Library" else "Keep pinned at the top of your Library",
                accentTint = if (isPinned) LiquidColors.Accent else LiquidColors.TextPrimary,
                onClick = { onDismiss(); onTogglePin() }
            )
            ContextSheetActionRow(
                icon = Icons.Rounded.IosShare,
                title = "Share $typeLabel",
                onClick = {
                    onDismiss()
                    if (onShare != null) onShare() else shareCollectionIntent(context, title, subtitle, trackCount)
                }
            )
            if (onDelete != null) {
                ContextSheetActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Delete $typeLabel",
                    accentTint = LiquidColors.CrimsonGlow,
                    onClick = { onDismiss(); onDelete() }
                )
            }
        }
    }
}

@Composable
private fun GlassQuickTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (highlighted) LiquidColors.Accent.copy(alpha = 0.22f)
                else Color.White.copy(alpha = 0.08f)
            )
            .border(
                0.75.dp,
                if (highlighted) LiquidColors.Accent.copy(alpha = 0.55f)
                else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) LiquidColors.Accent else Color.White,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (highlighted) LiquidColors.Accent else LiquidColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContextSheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    accentTint: Color = LiquidColors.TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accentTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = accentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
