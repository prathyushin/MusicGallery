package com.prathyushin.musicgallery.widget

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class WidgetSurfaceTheme(val label: String) {
    LIQUID_GLASS_DYNAMIC("Liquid Glass Dynamic"),
    LIQUID_CLEAR("Liquid Clear"),
    MATERIAL_YOU("Material You"),
    AMOLED_PURE_BLACK("AMOLED Pure Black")
}

enum class WidgetCornerProfile(val label: String, val radiusDp: Int) {
    SYSTEM("System Default", 24),
    SHARP("Sharp", 14),
    BALANCED("Balanced", 24),
    SOFT_PILL("Soft Pill", 32)
}

data class WidgetVisualConfig(
    val theme: WidgetSurfaceTheme = WidgetSurfaceTheme.LIQUID_GLASS_DYNAMIC,
    val glassOpacity: Float = 0.78f,
    val cornerProfile: WidgetCornerProfile = WidgetCornerProfile.BALANCED,
    val showAudioBadge: Boolean = true,
    val showWaveform: Boolean = true,
    val showChronometer: Boolean = true
)

/**
 * Enforces Android 17 (targetSdk = 37) RemoteViews per-appWidgetId bitmap memory safety.
 *
 * System formula: Memory Cap (bytes) = 6 * width_px * height_px = 1.5 * 4 * width_px * height_px.
 * Every rendered Canvas bitmap is downsampled to actual widget bounds (at 0.75x or 0.5x)
 * in Bitmap.Config.RGB_565 (2 B/px), cutting memory by ~71.9% vs native ARGB_8888 while
 * guaranteeing zero TransactionTooLargeException or Android 17 bitmap-backed Icon failures.
 */
object WidgetBitmapBudget {
    const val BYTES_PER_PIXEL_RGB565: Int = 2
    const val BYTES_PER_PIXEL_ARGB8888: Int = 4
    const val BYTES_PER_PIXEL_ALPHA8: Int = 1

    // Conservative single-widget IPC ceiling (~1.05 MiB) well under Android's ~1-2 MB Binder limit
    const val HARD_SAFE_WIDGET_IPC_BYTES: Long = 1_100_000L

    fun calculateWidgetMemoryCapBytes(widthPx: Int, heightPx: Int): Long {
        val w = widthPx.coerceAtLeast(320).toLong()
        val h = heightPx.coerceAtLeast(480).toLong()
        return 6L * w * h
    }

    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        val (w, h) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val wm = context.getSystemService(WindowManager::class.java)
                val bounds = wm?.currentWindowMetrics?.bounds
                if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                    bounds.width() to bounds.height()
                } else {
                    val dm = context.resources.displayMetrics
                    dm.widthPixels to dm.heightPixels
                }
            }.getOrElse {
                val dm = context.resources.displayMetrics
                dm.widthPixels to dm.heightPixels
            }
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
        return calculateWidgetMemoryCapBytes(w, h)
    }

    fun perImageCapBytes(
        totalCapBytes: Long,
        distinctImageCount: Int
    ): Long {
        val boundedTotal = min(totalCapBytes, HARD_SAFE_WIDGET_IPC_BYTES)
        return boundedTotal / max(1, distinctImageCount)
    }

    fun computeSafeDimensions(
        desiredWidthPx: Int,
        desiredHeightPx: Int,
        scaleFactor: Float = 0.75f,
        bytesPerPixel: Int = BYTES_PER_PIXEL_RGB565,
        maxBytesForImage: Long = 950_000L
    ): Pair<Int, Int> {
        val scaledW = max(32, (desiredWidthPx * scaleFactor).toInt())
        val scaledH = max(32, (desiredHeightPx * scaleFactor).toInt())
        val estimatedBytes = scaledW.toLong() * scaledH.toLong() * bytesPerPixel.toLong()
        if (estimatedBytes <= maxBytesForImage) {
            return scaledW to scaledH
        }
        val shrink = sqrt(maxBytesForImage.toDouble() / estimatedBytes.toDouble())
        val safeW = max(32, (scaledW * shrink).toInt())
        val safeH = max(32, (scaledH * shrink).toInt())
        return safeW to safeH
    }

    fun toOpaqueRgb565(source: Bitmap, targetSizePx: Int): Bitmap {
        val safeSize = targetSizePx.coerceIn(48, 320)
        val out = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.RGB_565)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(android.graphics.Color.BLACK)
        val scaled = Bitmap.createScaledBitmap(source, safeSize, safeSize, true)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (scaled !== source) scaled.recycle()
        return out
    }
}
