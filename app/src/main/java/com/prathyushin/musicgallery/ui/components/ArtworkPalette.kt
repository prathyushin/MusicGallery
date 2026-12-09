package com.prathyushin.musicgallery.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ArtworkPalette(
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val accent: Color
) {
    companion object {
        val Default = ArtworkPalette(
            primaryGlow = Color(0xFFB44CFF),
            secondaryGlow = Color(0xFFDF3B4B),
            accent = Color(0xFFD7FF35)
        )
    }
}

object ArtworkRepository {
    private val bitmapCache = object : LruCache<Long, Bitmap>(48) {}
    private val paletteCache = object : LruCache<Long, ArtworkPalette>(64) {}

    suspend fun loadBitmap(context: Context, track: Track, sizePx: Int = 512): Bitmap? {
        bitmapCache.get(track.albumId)?.let { return it }
        return withContext(Dispatchers.IO) {
            val loaded = loadFromMediaStore(context, track, sizePx)
            if (loaded != null && track.albumId != 0L) {
                bitmapCache.put(track.albumId, loaded)
            }
            loaded
        }
    }

    suspend fun extractPalette(context: Context, track: Track): ArtworkPalette {
        paletteCache.get(track.albumId)?.let { return it }
        val bitmap = loadBitmap(context, track, 256) ?: return ArtworkPalette.Default
        return withContext(Dispatchers.Default) {
            val palette = Palette.from(bitmap).generate()
            val vibrant = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
            val dark = palette.darkVibrantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: palette.darkMutedSwatch?.rgb
            val light = palette.lightVibrantSwatch?.rgb
                ?: palette.vibrantSwatch?.rgb

            val result = ArtworkPalette(
                primaryGlow = vibrant?.let { Color(it) } ?: ArtworkPalette.Default.primaryGlow,
                secondaryGlow = dark?.let { Color(it) } ?: ArtworkPalette.Default.secondaryGlow,
                accent = light?.let { Color(it) } ?: ArtworkPalette.Default.accent
            )
            if (track.albumId != 0L) {
                paletteCache.put(track.albumId, result)
            }
            result
        }
    }

    private fun loadFromMediaStore(context: Context, track: Track, sizePx: Int): Bitmap? {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !track.contentUri.isNullOrBlank()) {
            val thumb = runCatching {
                resolver.loadThumbnail(Uri.parse(track.contentUri), Size(sizePx, sizePx), null)
            }.getOrNull()
            if (thumb != null) return thumb
        }
        val artUri = track.artworkUri ?: return null
        return runCatching {
            resolver.openInputStream(Uri.parse(artUri))?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }
}
