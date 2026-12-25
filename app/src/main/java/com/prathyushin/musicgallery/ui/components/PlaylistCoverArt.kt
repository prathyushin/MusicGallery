package com.prathyushin.musicgallery.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Selects up to [maxCount] representative tracks with distinct albums/artwork
 * so auto-generated playlist covers ("Party Vibes", "Saturday Vibes", Daylist, etc.)
 * showcase crisp, varied artwork instead of repeating one cover.
 */
fun selectDistinctCoverTracks(tracks: List<Track>, maxCount: Int = 4): List<Track> {
    if (tracks.isEmpty() || maxCount <= 0) return emptyList()
    val picked = ArrayList<Track>(maxCount)
    val seenAlbumKeys = HashSet<String>()

    // Pass 1: Prefer tracks with distinct album IDs / album names
    for (t in tracks) {
        if (picked.size >= maxCount) break
        val key = when {
            t.albumId != 0L -> "aid_${t.albumId}"
            !t.artworkUri.isNullOrBlank() -> "uri_${t.artworkUri}"
            t.album.isNotBlank() -> "alb_${t.album.lowercase()}"
            else -> "tid_${t.id}"
        }
        if (seenAlbumKeys.add(key)) {
            picked += t
        }
    }
    return picked
}

/**
 * High-clarity HD playlist & smart-mix cover art renderer.
 * - If [playlistId] has a user-chosen custom cover photo, renders it full-bleed in HD.
 * - Otherwise loads full-resolution HD bitmaps (1024px) with FilterQuality.High and renders
 *   a crisp 2x2 editorial mosaic (4 covers), 1+2 collage (3 covers), split diptych (2 covers),
 *   or crisp HD single cover (1 cover).
 */
@Composable
fun PlaylistCoverArt(
    tracks: List<Track>,
    modifier: Modifier = Modifier,
    size: Dp? = null,
    cornerRadius: Dp = 18.dp,
    titleSeed: String = "",
    playlistId: Long? = null
) {
    val context = LocalContext.current
    val coverVersion by ArtworkRepository.coverUpdateVersion.collectAsState()
    val candidateTracks = remember(tracks) { selectDistinctCoverTracks(tracks, maxCount = 8) }
    val trackKey = remember(candidateTracks) { candidateTracks.joinToString(",") { "${it.id}:${it.albumId}" } }
    var customBitmap by remember(playlistId, coverVersion) { mutableStateOf<Bitmap?>(null) }
    var bitmaps by remember(playlistId, trackKey, coverVersion) { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(playlistId, trackKey, coverVersion) {
        val savedCustom = if (playlistId != null) {
            withContext(Dispatchers.IO) {
                CoverArtFetcher.loadSavedPlaylistCover(context, playlistId)
            }
        } else {
            null
        }
        if (savedCustom != null && savedCustom.width > 0 && savedCustom.height > 0) {
            customBitmap = savedCustom
            bitmaps = emptyList()
            return@LaunchedEffect
        }
        customBitmap = null
        val loaded = ArrayList<Bitmap>(4)
        for (candidate in candidateTracks) {
            if (loaded.size >= 4) break
            val bmp = ArtworkRepository.loadBitmap(
                context = context,
                track = candidate,
                sizePx = ArtworkRepository.HD_ARTWORK_PX
            )
            if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                loaded += bmp
            }
        }
        bitmaps = loaded
    }

    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = if (size != null) {
        modifier.size(size).clip(shape)
    } else {
        modifier.clip(shape)
    }

    val seamColor = Color(0x66041018)

    Box(
        modifier = baseModifier.background(moodGradientBrush(titleSeed)),
        contentAlignment = Alignment.Center
    ) {
        val custom = customBitmap
        if (custom != null) {
            CrispBitmapTile(bitmap = custom, modifier = Modifier.fillMaxSize())
        } else when (bitmaps.size) {
            0 -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(this.size.width * 0.72f, this.size.height * 0.28f)
                    val maxR = this.size.minDimension * 0.65f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.08f),
                        radius = maxR,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.12f),
                        radius = maxR * 0.58f,
                        center = center,
                        style = Stroke(width = 1.5f)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(if (size != null && size < 80.dp) 26.dp else 44.dp)
                )
            }
            1 -> {
                CrispBitmapTile(bitmap = bitmaps[0], modifier = Modifier.fillMaxSize())
            }
            2 -> {
                Row(
                    modifier = Modifier.fillMaxSize().background(seamColor),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    CrispBitmapTile(bitmap = bitmaps[0], modifier = Modifier.weight(1f).fillMaxHeight())
                    CrispBitmapTile(bitmap = bitmaps[1], modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
            3 -> {
                Row(
                    modifier = Modifier.fillMaxSize().background(seamColor),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    CrispBitmapTile(bitmap = bitmaps[0], modifier = Modifier.weight(1.15f).fillMaxHeight())
                    Column(
                        modifier = Modifier.weight(0.85f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(1.5.dp)
                    ) {
                        CrispBitmapTile(bitmap = bitmaps[1], modifier = Modifier.fillMaxWidth().weight(1f))
                        CrispBitmapTile(bitmap = bitmaps[2], modifier = Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize().background(seamColor),
                    verticalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                    ) {
                        CrispBitmapTile(bitmap = bitmaps[0], modifier = Modifier.weight(1f).fillMaxHeight())
                        CrispBitmapTile(bitmap = bitmaps[1], modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                    ) {
                        CrispBitmapTile(bitmap = bitmaps[2], modifier = Modifier.weight(1f).fillMaxHeight())
                        CrispBitmapTile(bitmap = bitmaps[3], modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }

        // Subtle crisp glass specular top edge for optical depth without softening the image
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.14f),
                            0.14f to Color.Transparent,
                            1.0f to Color.Transparent
                        )
                    )
                )
        )
    }
}

@Composable
private fun CrispBitmapTile(
    bitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High,
        modifier = modifier
    )
}

private fun moodGradientBrush(seed: String): Brush {
    val palettes = listOf(
        listOf(Color(0xFF1A3A5C), Color(0xFF0E1D30)),
        listOf(Color(0xFF3E2258), Color(0xFF17132A)),
        listOf(Color(0xFF124B54), Color(0xFF0B1F27)),
        listOf(Color(0xFF5A2B36), Color(0xFF1E131A)),
        listOf(Color(0xFF224663), Color(0xFF11212F))
    )
    val chosen = palettes[abs(seed.hashCode()) % palettes.size]
    return Brush.linearGradient(chosen)
}
