package com.prathyushin.musicgallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * 100% private, on-device-only storage for the user's optional Profile photo.
 *
 * Privacy guarantees:
 * - Uses Android's Photo Picker (one-time URI grant, zero storage permissions).
 * - Copies & re-encodes into app-private internal storage (`filesDir`), stripping
 *   all EXIF metadata (GPS coordinates, camera model, timestamps) automatically.
 * - Never uploaded, never synced to cloud, removable in a single tap.
 */
object ProfileAvatarStore {

    private const val FILE_NAME = "private_profile_avatar.jpg"
    private const val TARGET_SIZE_PX = 512

    private fun avatarFile(context: Context): File = File(context.filesDir, FILE_NAME)

    fun hasAvatar(context: Context): Boolean = avatarFile(context).let { it.exists() && it.length() > 0L }

    suspend fun loadAvatarBitmap(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        val file = avatarFile(context)
        if (!file.exists() || file.length() <= 0L) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    suspend fun saveAvatarFromUri(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver

            // 1. Read bounds only to compute safe subsampling
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            val minDim = min(bounds.outWidth, bounds.outHeight)
            while (minDim / (sampleSize * 2) >= TARGET_SIZE_PX) {
                sampleSize *= 2
            }

            // 2. Decode subsampled bitmap
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@runCatching null

            // 3. Apply EXIF rotation (if present), then strip EXIF on re-encode
            val rotationDeg = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    when (ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }.getOrDefault(0f)
            } ?: 0f

            val oriented = if (rotationDeg != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDeg) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                    if (it !== raw) raw.recycle()
                }
            } else {
                raw
            }

            // 4. Center-crop to square and scale cleanly to 512x512
            val side = min(oriented.width, oriented.height)
            val cropX = (oriented.width - side) / 2
            val cropY = (oriented.height - side) / 2
            val square = Bitmap.createBitmap(oriented, cropX, cropY, side, side).also {
                if (it !== oriented) oriented.recycle()
            }
            val finalBmp = if (side != TARGET_SIZE_PX) {
                Bitmap.createScaledBitmap(square, TARGET_SIZE_PX, TARGET_SIZE_PX, true).also {
                    if (it !== square) square.recycle()
                }
            } else {
                square
            }

            // 5. Write atomically into app-private internal storage (EXIF-free JPEG)
            val temp = File(context.filesDir, "$FILE_NAME.tmp")
            FileOutputStream(temp).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.flush()
            }
            val dest = avatarFile(context)
            if (!temp.renameTo(dest)) {
                temp.copyTo(dest, overwrite = true)
                temp.delete()
            }
            finalBmp
        }.getOrNull()
    }

    suspend fun clearAvatar(context: Context): Boolean = withContext(Dispatchers.IO) {
        val file = avatarFile(context)
        if (!file.exists()) true else file.delete()
    }
}
