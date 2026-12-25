package com.prathyushin.musicgallery.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.Track
import kotlin.math.absoluteValue

/**
 * Dynamic high-contrast tokens derived from [ArtworkPalette] for the MONO-style
 * full-bleed Now Playing layout.
 */
data class MonoContrastTokens(
    val scrimAnchor: Color,
    val titleColor: Color,
    val artistColor: Color,
    val footerColor: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val primaryButtonFill: Color,
    val primaryButtonContent: Color,
    val accent: Color
)

/**
 * Resolves legible foreground, glass, and scrim colors from [palette] luminance so
 * lower-third typography and circular glass controls stay crisp on every album cover.
 */
fun resolveMonoContrastTokens(palette: ArtworkPalette): MonoContrastTokens {
    val deepTint = lerp(palette.secondaryGlow, Color(0xFF06070A), 0.72f)
    val anchorLum = deepTint.luminance()
    val safeAnchor = if (anchorLum > 0.09f) {
        lerp(deepTint, Color(0xFF050608), 0.65f)
    } else {
        deepTint
    }

    val accentLum = palette.accent.luminance()
    val crispAccent = if (accentLum < 0.28f) {
        lerp(palette.accent, Color.White, 0.36f)
    } else {
        palette.accent
    }

    return MonoContrastTokens(
        scrimAnchor = safeAnchor,
        titleColor = Color.White,
        artistColor = Color.White.copy(alpha = 0.76f),
        footerColor = Color.White.copy(alpha = 0.50f),
        glassFill = Color.White.copy(alpha = 0.13f),
        glassBorder = Color.White.copy(alpha = 0.24f),
        primaryButtonFill = Color.White,
        primaryButtonContent = Color(0xFF090B0F),
        accent = crispAccent
    )
}

/**
 * Formats the minimal MONO-style uppercase metadata footer, e.g.:
 * `ALBUM  ·  18 SONGS  ·  51 MIN  ·  2024`
 */
fun formatMonoMetadataFooter(
    track: Track,
    albumTracks: List<Track>,
    queueTracks: List<Track>
): String {
    val isLiveRadio = track.album.equals("Live Radio", ignoreCase = true) ||
        track.folderName.equals("Live Radio", ignoreCase = true) ||
        (track.durationMs <= 0L && (track.contentUri?.startsWith("http") == true || track.contentUri?.startsWith("mg://radio/") == true))
    if (isLiveRadio) {
        return "LIVE RADIO  ·  STREAMING"
    }

    val matchingAlbum = if (track.album.isNotBlank()) {
        albumTracks.filter {
            (track.albumId != 0L && it.albumId == track.albumId) ||
                it.album.equals(track.album, ignoreCase = true)
        }
    } else {
        emptyList()
    }

    val useAlbumScope = matchingAlbum.isNotEmpty()
    val scopedTracks = if (useAlbumScope) matchingAlbum else queueTracks.ifEmpty { listOf(track) }
    val kindLabel = if (useAlbumScope) "ALBUM" else "QUEUE"
    val count = scopedTracks.size
    val songWord = if (count == 1) "SONG" else "SONGS"

    val totalMin = (scopedTracks.sumOf { it.durationMs.coerceAtLeast(0L) } / 60_000L).coerceAtLeast(1L)
    val durationLabel = if (totalMin >= 60L) {
        val hrs = totalMin / 60L
        val rem = totalMin % 60L
        if (rem == 0L) "$hrs HR" else "$hrs HR $rem MIN"
    } else {
        "$totalMin MIN"
    }

    val parts = mutableListOf(kindLabel, "$count $songWord", durationLabel)
    when {
        track.year in 1900..2100 -> parts += track.year.toString()
        track.folderName.isNotBlank() && !track.folderName.equals("Music", ignoreCase = true) -> {
            parts += track.folderName.trim().uppercase().take(16)
        }
    }
    return parts.joinToString("  ·  ")
}

/**
 * Full-bleed high-resolution artwork layer with horizontal swipe paging across the queue,
 * pure unblurred upper ~55% artwork, and a palette-tinted lower vertical scrim.
 */
@Composable
fun ImmersiveFullBleedArtworkLayer(
    queueTracks: List<Track>,
    pagerState: PagerState,
    playing: Boolean,
    palette: ArtworkPalette,
    contrast: MonoContrastTokens,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val animatedAnchor by animateColorAsState(
        targetValue = contrast.scrimAnchor,
        animationSpec = tween(420),
        label = "monoScrimAnchor"
    )
    val breathScale by animateFloatAsState(
        targetValue = if (playing) 1.03f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "monoArtworkBreath"
    )

    Box(modifier = modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            when {
                                offset.x < w * 0.28f -> onPrevious()
                                offset.x > w * 0.72f -> onNext()
                                else -> onTogglePlayPause()
                            }
                        }
                    )
                }
        ) { page ->
            val pageTrack = queueTracks[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            var hdBitmap by remember(pageTrack.id, pageTrack.albumId) { mutableStateOf<Bitmap?>(null) }

            LaunchedEffect(pageTrack.id, pageTrack.albumId) {
                hdBitmap = ArtworkRepository.loadBitmap(context, pageTrack, ArtworkRepository.HD_ARTWORK_PX)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(animatedAnchor)
            ) {
                val bmp = hdBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = pageTrack.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val s = breathScale + (pageOffset * 0.04f)
                                scaleX = s
                                scaleY = s
                                alpha = 1f - (pageOffset * 0.22f)
                            }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        palette.primaryGlow.copy(alpha = 0.58f),
                                        animatedAnchor
                                    )
                                )
                            )
                    )
                }
            }
        }

        // Minimal top status-bar protection so the dismiss icon stays legible without dimming the artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.34f),
                            0.65f to Color.Black.copy(alpha = 0.10f),
                            1.0f to Color.Transparent
                        )
                    )
                )
        )

        // MONO lower vertical scrim: keeps upper ~54% pure untouched artwork, melts cleanly below
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.52f to Color.Transparent,
                            0.66f to animatedAnchor.copy(alpha = 0.52f),
                            0.79f to animatedAnchor.copy(alpha = 0.86f),
                            0.90f to animatedAnchor.copy(alpha = 0.96f),
                            1.0f to animatedAnchor.copy(alpha = 0.99f)
                        )
                    )
                )
        )
    }
}

/**
 * Bold lower-third centered track title & artist lockup with smooth AnimatedContent switching.
 */
@Composable
fun ImmersiveLowerThirdHeader(
    track: Track,
    contrast: MonoContrastTokens,
    onOpenArtist: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = track,
        transitionSpec = {
            (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 5 }) togetherWith
                (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 5 })
        },
        modifier = modifier.fillMaxWidth(),
        label = "monoLowerThirdTitle"
    ) { current ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = current.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 30.sp,
                    lineHeight = 35.sp,
                    letterSpacing = (-0.6).sp
                ),
                color = contrast.titleColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = current.artist.ifBlank { "Unknown Artist" },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    letterSpacing = 0.1.sp
                ),
                color = contrast.artistColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.let { m ->
                    if (onOpenArtist != null && current.artist.isNotBlank()) {
                        m.clickable { onOpenArtist(current.artist) }
                    } else {
                        m
                    }
                }
            )
        }
    }
}
