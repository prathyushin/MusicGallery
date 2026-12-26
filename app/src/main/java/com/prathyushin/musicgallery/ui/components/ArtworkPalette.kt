package com.prathyushin.musicgallery.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import com.prathyushin.musicgallery.data.CoverArtFetcher
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class ArtworkPalette(
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val accent: Color
) {
    companion object {
        val Default = ArtworkPalette(
            primaryGlow = Color(0xFF1951FC),
            secondaryGlow = Color(0xFF354B60),
            accent = Color(0xFF3781FC)
        )
    }
}

object ArtworkRepository {
    const val HD_ARTWORK_PX = 1024
    private val bitmapCache = object : LruCache<Long, Bitmap>(48) {}
    private val trackBitmapCache = object : LruCache<Long, Bitmap>(64) {}
    private val paletteCache = object : LruCache<Long, ArtworkPalette>(64) {}
    private val playlistPaletteCache = object : LruCache<Long, ArtworkPalette>(32) {}

    private val _coverUpdateVersion = MutableStateFlow(0)
    val coverUpdateVersion: StateFlow<Int> = _coverUpdateVersion.asStateFlow()

    fun notifyCoverUpdated(trackId: Long, albumId: Long) {
        trackBitmapCache.remove(trackId)
        if (albumId != 0L) {
            bitmapCache.remove(albumId)
            paletteCache.remove(albumId)
        }
        _coverUpdateVersion.value = _coverUpdateVersion.value + 1
    }

    fun notifyPlaylistCoverUpdated(playlistId: Long) {
        if (playlistId != 0L) {
            playlistPaletteCache.remove(playlistId)
            _coverUpdateVersion.value = _coverUpdateVersion.value + 1
        }
    }

    fun notifyAlbumCoverUpdated(albumId: Long) {
        if (albumId != 0L) {
            bitmapCache.remove(albumId)
            paletteCache.remove(albumId)
            trackBitmapCache.evictAll()
            _coverUpdateVersion.value = _coverUpdateVersion.value + 1
        }
    }

    fun notifyAllCoversUpdated() {
        trackBitmapCache.evictAll()
        bitmapCache.evictAll()
        paletteCache.evictAll()
        playlistPaletteCache.evictAll()
        _coverUpdateVersion.value = _coverUpdateVersion.value + 1
    }

    suspend fun loadBitmap(context: Context, track: Track, sizePx: Int = HD_ARTWORK_PX): Bitmap? {
        trackBitmapCache.get(track.id)?.takeIf { it.width >= sizePx / 2 || it.height >= sizePx / 2 }?.let { return it }
        // 1. User-chosen custom cover always takes top priority
        val customCover = withContext(Dispatchers.IO) {
            val f = CoverArtFetcher.customCoverFile(context, track.id)
            if (f.exists() && f.length() > 0L) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
        }
        if (customCover != null) {
            trackBitmapCache.put(track.id, customCover)
            return customCover
        }

        // 1b. User-chosen custom album cover applies to all tracks in this album
        if (track.albumId != 0L) {
            val customAlbumCover = withContext(Dispatchers.IO) {
                CoverArtFetcher.loadSavedAlbumCover(context, track.albumId)
            }
            if (customAlbumCover != null) {
                bitmapCache.put(track.albumId, customAlbumCover)
                trackBitmapCache.put(track.id, customAlbumCover)
                return customAlbumCover
            }
        }

        if (track.albumId != 0L) {
            bitmapCache.get(track.albumId)?.takeIf { it.width >= sizePx / 2 || it.height >= sizePx / 2 }?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            val local = loadFromMediaStore(context, track, sizePx)
            if (local != null) {
                if (track.albumId != 0L) bitmapCache.put(track.albumId, local)
                trackBitmapCache.put(track.id, local)
                return@withContext local
            }
            // 2. Fallback: auto-fetch accurate cover from online music catalogs for songs missing art
            val isLiveRadio = track.album.equals("Live Radio", ignoreCase = true) ||
                track.folderName.equals("Live Radio", ignoreCase = true)
            if (!isLiveRadio) {
                val fetched = CoverArtFetcher.autoFetchAndCacheCover(
                    context = context,
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs
                )
                if (fetched != null) {
                    trackBitmapCache.put(track.id, fetched)
                    return@withContext fetched
                }
            }
            null
        }
    }

    suspend fun loadPlaylistCoverBitmap(context: Context, playlistId: Long): Bitmap? {
        if (playlistId == 0L) return null
        return withContext(Dispatchers.IO) {
            CoverArtFetcher.loadSavedPlaylistCover(context, playlistId)
        }?.takeIf { it.width > 0 && it.height > 0 }
    }

    suspend fun extractPaletteFromBitmap(bitmap: Bitmap): ArtworkPalette {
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

            val rawPrimary = vibrant?.let { Color(it) } ?: ArtworkPalette.Default.primaryGlow
            val rawSecondary = dark?.let { Color(it) } ?: ArtworkPalette.Default.secondaryGlow
            val rawAccent = light?.let { Color(it) } ?: ArtworkPalette.Default.accent

            ArtworkPalette(
                primaryGlow = rawPrimary,
                secondaryGlow = rawSecondary,
                accent = ensureLegibleOnDark(rawAccent)
            )
        }
    }

    suspend fun extractPlaylistPalette(playlistId: Long, bitmap: Bitmap): ArtworkPalette {
        if (playlistId != 0L) {
            playlistPaletteCache.get(playlistId)?.let { return it }
        }
        val result = extractPaletteFromBitmap(bitmap)
        if (playlistId != 0L) {
            playlistPaletteCache.put(playlistId, result)
        }
        return result
    }

    suspend fun extractPalette(context: Context, track: Track): ArtworkPalette {
        paletteCache.get(track.albumId)?.let { return it }
        val bitmap = loadBitmap(context, track, HD_ARTWORK_PX) ?: return ArtworkPalette.Default
        val result = extractPaletteFromBitmap(bitmap)
        if (track.albumId != 0L) {
            paletteCache.put(track.albumId, result)
        }
        return result
    }

    /**
     * Ensures extracted artwork accents remain crisp and readable on Black Pearl / Slate surfaces
     * without becoming muddy or invisible.
     */
    private fun ensureLegibleOnDark(color: Color): Color {
        val lum = color.luminance()
        if (lum >= 0.22f) return color
        val lift = ((0.28f - lum) * 1.4f).coerceIn(0.18f, 0.52f)
        return Color(
            red = (color.red + (1f - color.red) * lift).coerceIn(0f, 1f),
            green = (color.green + (1f - color.green) * lift).coerceIn(0f, 1f),
            blue = (color.blue + (1f - color.blue) * lift).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    private fun loadFromMediaStore(context: Context, track: Track, sizePx: Int): Bitmap? {
        val resolver = context.contentResolver
        // 1. Prefer full-resolution embedded cover art from the audio file (avoids blurry 256px MediaStore thumbs)
        if (!track.contentUri.isNullOrBlank() && track.contentUri.startsWith("content://")) {
            val embedded = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(track.contentUri))
                    val bytes = retriever.embeddedPicture
                    if (bytes != null && bytes.isNotEmpty()) decodeSampledBytes(bytes, sizePx) else null
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
            if (embedded != null) return embedded
        }
        // 2. Fallback to high-res MediaStore thumbnail (local content:// URIs only)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !track.contentUri.isNullOrBlank() &&
            track.contentUri.startsWith("content://")
        ) {
            val thumb = runCatching {
                resolver.loadThumbnail(Uri.parse(track.contentUri), Size(sizePx, sizePx), null)
            }.getOrNull()
            if (thumb != null) return thumb
        }
        // 3. Fallback to album artwork URI (supports both local content:// and remote http(s)://)
        val artUri = track.artworkUri?.takeIf { it.isNotBlank() } ?: return null
        if (artUri.startsWith("http://", ignoreCase = true) || artUri.startsWith("https://", ignoreCase = true)) {
            return runCatching {
                val conn = (java.net.URL(artUri).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", com.prathyushin.musicgallery.AppVersion.USER_AGENT)
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        return runCatching {
            resolver.openInputStream(Uri.parse(artUri))?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }

    private fun decodeSampledBytes(bytes: ByteArray, maxDimPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null
        var sample = 1
        while ((rawW / sample) > maxDimPx * 2 || (rawH / sample) > maxDimPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
