package com.prathyushin.musicgallery.ui.screens

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AudioInspector
import com.prathyushin.musicgallery.data.AudioTechnicalInfo
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.Material3MediaScrubber
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import com.prathyushin.musicgallery.ui.components.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure, testable audio-quality badge & output-device resolvers for Music Gallery Studio UI.
 */
object GalleryStudioPlayerHelpers {
    fun formatQualityChip(info: AudioTechnicalInfo?): String? {
        if (info == null) return null
        val c = info.codec.uppercase()
        val isLossless = c.contains("FLAC") || c.contains("ALAC") || c.contains("WAV") || c.contains("PCM")
        return when {
            isLossless && info.sampleRateHz > 48_000 -> "Hi-Res Lossless"
            isLossless -> "Lossless"
            info.bitrateKbps >= 256 -> "High Quality · ${info.bitrateKbps} kbps"
            info.bitrateKbps > 0 -> "${info.bitrateKbps} kbps · ${info.codec}"
            info.codec.isNotBlank() && info.codec != "Audio" -> info.codec
            else -> null
        }
    }

    fun formatStatsForNerds(info: AudioTechnicalInfo?): String {
        if (info == null) return "Inspecting audio stream…"
        val parts = buildList {
            add(info.codec)
            if (info.sampleRateHz > 0) {
                val khz = info.sampleRateHz / 1000.0
                add(if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format("%.1f kHz", khz))
            }
            if (info.channels > 0) add(if (info.channels == 2) "Stereo" else "${info.channels} ch")
            if (info.bitrateKbps > 0) add("${info.bitrateKbps} kbps")
        }
        return parts.joinToString(" · ")
    }

    fun resolveOutputDeviceLabel(context: Context, userName: String): Pair<String, Boolean> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val devices = runCatching {
            am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val bt = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        if (bt != null) {
            val name = bt.productName?.toString()?.trim().orEmpty().ifBlank { "Bluetooth Audio" }
            return name to true
        }
        val usb = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usb != null) {
            val name = usb.productName?.toString()?.trim().orEmpty().ifBlank { "USB DAC" }
            return name to true
        }
        val wired = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }
        if (wired != null) {
            return "Wired Headphones" to true
        }
        val cleanName = userName.trim()
        val phoneLabel = if (cleanName.isNotEmpty()) "${cleanName}'s Phone" else "This Phone"
        return phoneLabel to false
    }
}

/**
 * Music Gallery Studio Now Playing Stage:
 * - Warm charcoal surface subtly tinted by artwork dominant color with crisp readability scrim
 * - Artwork-first oversized cover that flips in-place into full-bleed full-screen synced lyrics
 * - Live verified quality chip (tap to inspect Stats for Nerds)
 * - Quiet thin timeline (elapsed + remaining)
 * - Centered Prev / Play-Pause / Next main axis + off-axis secondary icons
 * - Translucent named output device pill ("Pratyush's Phone", DAC, Bluetooth)
 */
@Composable
fun GalleryStudioNowPlayingStage(
    track: Track,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    isFavorite: Boolean,
    palette: ArtworkPalette,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEq: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val userName = remember(context) { SessionStore(context).getUserName() }
    val (outputLabel, isExternalOutput) = remember(context, track.id, userName) {
        GalleryStudioPlayerHelpers.resolveOutputDeviceLabel(context, userName)
    }

    var showLyricsStage by remember(track.id) { mutableStateOf(false) }
    var showNerdsStats by remember(track.id) { mutableStateOf(false) }
    var techInfo by remember(track.id) { mutableStateOf<AudioTechnicalInfo?>(null) }
    var lyricsLines by remember(track.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsSource by remember(track.id) { mutableStateOf("None") }
    var lyricsReloadKey by remember(track.id) { mutableIntStateOf(0) }

    LaunchedEffect(track.id) {
        techInfo = withContext(Dispatchers.IO) {
            runCatching { AudioInspector.inspect(context, track) }.getOrNull()
        }
    }

    LaunchedEffect(track.id, lyricsReloadKey) {
        val lookup = LyricsRepository.loadLyrics(context, track, allowOnline = true)
        lyricsLines = lookup.lines
        lyricsSource = lookup.source
    }

    val safeDuration = durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val liveFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val sliderValue = if (dragging) dragFraction else liveFraction
    val displayPosMs = if (dragging) (dragFraction * safeDuration).toLong() else positionMs
    val remainingMs = (safeDuration - displayPosMs).coerceAtLeast(0L)

    // Warm charcoal base tinted softly with cover's dominant hue (never pure flat black, always high-contrast scrim)
    val warmCharcoal = Color(0xFF111114)
    val tintedTop by animateColorAsState(
        targetValue = lerp(warmCharcoal, palette.primaryGlow, 0.32f),
        animationSpec = tween(420),
        label = "galleryStudioTopBg"
    )
    val accentTint by animateColorAsState(
        targetValue = if (palette.accent == Color.Unspecified) Color(0xFFF6A623) else palette.accent,
        animationSpec = tween(360),
        label = "galleryStudioAccent"
    )
    val qualityChip = remember(techInfo) { GalleryStudioPlayerHelpers.formatQualityChip(techInfo) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(tintedTop, Color(0xFF131317), Color(0xFF0C0C0F))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal top bar: collapse handle + subtle album label
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse player",
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = track.album.ifBlank { "Now Playing" },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp
                    ),
                    color = Color.White.copy(alpha = 0.56f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                IconButton(onClick = onOpenEq) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Audio effects",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Primary Stage: Oversized Artwork OR In-Place Full-Screen Lyrics (never a drawer)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(targetState = showLyricsStage, label = "artworkOrLyrics") { lyricsMode ->
                    if (!lyricsMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .aspectRatio(1f)
                                .shadow(28.dp, RoundedCornerShape(24.dp), clip = false)
                                .clip(RoundedCornerShape(24.dp))
                        ) {
                            TrackArtwork(
                                track = track,
                                size = 340.dp,
                                cornerRadius = 24.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        GalleryStudioInlineLyricsStage(
                            lines = lyricsLines,
                            positionMs = displayPosMs,
                            providerCredit = lyricsSource,
                            onSeekTo = onSeekTo,
                            onRefreshSource = { lyricsReloadKey++ }
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Two-type-size hierarchy: Large bold song title + subtle low-contrast artist + off-axis heart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) accentTint else Color.White.copy(alpha = 0.68f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quiet hairline timeline + elapsed / remaining timestamps
            Material3MediaScrubber(
                value = sliderValue,
                playing = playing,
                onValueChange = {
                    dragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    dragging = false
                    onSeekTo((dragFraction * safeDuration).toLong())
                },
                activeColor = Color.White.copy(alpha = 0.94f),
                inactiveColor = Color.White.copy(alpha = 0.22f),
                thumbColor = Color.White,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(displayPosMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.56f)
                )
                Text(
                    text = "-${formatDuration(remainingMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.56f)
                )
            }

            // Live truthful Quality Status Chip (tappable for inline Stats for Nerds)
            if (qualityChip != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable { showNerdsStats = !showNerdsStats }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = accentTint,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (showNerdsStats) GalleryStudioPlayerHelpers.formatStatsForNerds(techInfo) else qualityChip,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Centered 3-control main transport axis (Prev · Play/Pause · Next)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom floating glass row: Lyrics toggle · Named Output Pill · Queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showLyricsStage = !showLyricsStage }) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Toggle lyrics",
                        tint = if (showLyricsStage) accentTint else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Named Output Device Pill ("Pratyush's Phone", DAC, Bluetooth)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isExternalOutput) Icons.Rounded.Headphones else Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = outputLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onOpenQueue) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = "Up next queue",
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryStudioInlineLyricsStage(
    lines: List<LyricLine>,
    positionMs: Long,
    providerCredit: String,
    onSeekTo: (Long) -> Unit,
    onRefreshSource: () -> Unit
) {
    val activeIdx = remember(lines, positionMs) {
        lines.indexOfLast { it.timestampMs <= positionMs }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIdx) {
        if (lines.isNotEmpty()) {
            runCatching { listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0)) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        if (lines.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No synced lyrics found for this track",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.62f)
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                itemsIndexed(lines) { index, line ->
                    val isActive = index == activeIdx
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = if (isActive) 25.sp else 20.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                            lineHeight = if (isActive) 32.sp else 27.sp
                        ),
                        color = if (isActive) Color.White else Color.White.copy(alpha = 0.34f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeekTo(line.timestampMs) }
                    )
                }
            }
        }

        // Small credit line + Change/Refresh trust affordance
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (providerCredit == "None") "Lyrics unavailable" else "Lyrics by $providerCredit",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.48f)
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onRefreshSource)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh lyrics",
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Change",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.80f)
                )
            }
        }
    }
}
