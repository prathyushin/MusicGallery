package com.prathyushin.musicgallery.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Offscreen Skia Canvas Renderer for Music Gallery's 7 Liquid Glass & Tactile Widgets.
 *
 * Renders internal artwork refraction (64x64 blurred aura + 15% saturation boost + convex
 * specular gradient + 1px luminous inner rim stroke), procedural vinyl turntables, smoked-glass
 * retro cassette decks with dual wound-tape reels, and stepped waveform bars—strictly onto
 * Bitmap.Config.RGB_565 canvases bounded by WidgetBitmapBudget.
 */
object LiquidWidgetRenderer {

    fun renderGlassBackdrop(
        widthPx: Int,
        heightPx: Int,
        artwork: Bitmap?,
        accentColor: Int,
        config: WidgetVisualConfig = WidgetVisualConfig(),
        blurScale: Float = 0.75f,
        maxBytes: Long = 920_000L
    ): Bitmap {
        val (w, h) = WidgetBitmapBudget.computeSafeDimensions(
            desiredWidthPx = widthPx,
            desiredHeightPx = heightPx,
            scaleFactor = blurScale,
            bytesPerPixel = WidgetBitmapBudget.BYTES_PER_PIXEL_RGB565,
            maxBytesForImage = maxBytes
        )
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)

        when (config.theme) {
            WidgetSurfaceTheme.AMOLED_PURE_BLACK -> {
                canvas.drawColor(Color.BLACK)
                drawSubtleRim(canvas, w, h, Color.argb(46, 255, 255, 255))
                return out
            }
            WidgetSurfaceTheme.LIQUID_CLEAR -> {
                canvas.drawColor(Color.rgb(10, 14, 22))
            }
            WidgetSurfaceTheme.MATERIAL_YOU -> {
                canvas.drawColor(blendColor(Color.rgb(18, 22, 30), accentColor, 0.24f))
            }
            WidgetSurfaceTheme.LIQUID_GLASS_DYNAMIC -> {
                canvas.drawColor(Color.rgb(6, 10, 18))
            }
        }

        // Internal artwork refraction: downsample to 64x64, fast box blur, boost saturation +15%, upscale bilinear
        if (artwork != null && config.theme != WidgetSurfaceTheme.AMOLED_PURE_BLACK) {
            val blurred = fastBlurredArtwork(artwork, 48, 48, passes = 2)
            val satPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                val cm = ColorMatrix().apply { setSaturation(1.18f) }
                colorFilter = ColorMatrixColorFilter(cm)
                alpha = (config.glassOpacity.coerceIn(0.35f, 1.0f) * 215f).toInt()
            }
            canvas.drawBitmap(blurred, null, Rect(0, 0, w, h), satPaint)
            blurred.recycle()
        } else {
            // Signature Liquid Glass radial aura when no artwork is available
            val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.24f,
                    h * 0.20f,
                    maxOf(w, h) * 0.85f,
                    intArrayOf(
                        withAlpha(accentColor, 130),
                        Color.rgb(10, 20, 38),
                        Color.rgb(4, 8, 16)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), auraPaint)
        }

        // Dark readability scrim so foreground typography stays crisp
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(
                    Color.argb(115, 6, 10, 18),
                    Color.argb(155, 4, 8, 15)
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrimPaint)

        // Convex Liquid Glass top-to-bottom specular sheen
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w * 0.65f, h * 0.70f,
                intArrayOf(
                    Color.argb(72, 255, 255, 255),
                    Color.argb(18, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.35f, 0.78f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sheenPaint)

        // Luminous 1px top/left inner rim stroke
        drawSubtleRim(canvas, w, h, Color.argb(95, 255, 255, 255))
        return out
    }

    /**
     * Tactile Vinyl Turntable Canvas (2x2 -> 4x2):
     * Procedural vinyl disc with micro-grooves, specular light cone, center artwork label,
     * and pivoted tonearm (resting when paused, engaged on groove when playing).
     */
    fun renderVinylTurntable(
        sizePx: Int,
        artwork: Bitmap?,
        isPlaying: Boolean,
        accentColor: Int,
        config: WidgetVisualConfig = WidgetVisualConfig()
    ): Bitmap {
        val (w, h) = WidgetBitmapBudget.computeSafeDimensions(
            desiredWidthPx = sizePx,
            desiredHeightPx = sizePx,
            scaleFactor = 0.75f,
            bytesPerPixel = WidgetBitmapBudget.BYTES_PER_PIXEL_RGB565,
            maxBytesForImage = 520_000L
        )
        val bmp = renderGlassBackdrop(w, h, artwork, accentColor, config, blurScale = 1.0f, maxBytes = 520_000L)
        val canvas = Canvas(bmp)
        val cx = w * 0.46f
        val cy = h * 0.52f
        val discR = min(w, h) * 0.40f

        // Vinyl disc obsidian base
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(12, 14, 18)
        }
        canvas.drawCircle(cx, cy, discR, discPaint)

        // Specular light cone across vinyl grooves
        val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.argb(0, 255, 255, 255),
                    Color.argb(60, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Color.argb(46, 255, 255, 255),
                    Color.argb(0, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.16f, 0.34f, 0.66f, 1f)
            )
        }
        canvas.drawCircle(cx, cy, discR * 0.96f, conePaint)

        // Concentric micro-grooves
        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = Color.argb(38, 255, 255, 255)
        }
        for (i in 1..7) {
            val frac = 0.46f + (i / 8f) * 0.48f
            canvas.drawCircle(cx, cy, discR * frac, groovePaint)
        }

        // Center artwork label
        val labelR = discR * 0.38f
        if (artwork != null) {
            val save = canvas.save()
            val clipPath = Path().apply { addCircle(cx, cy, labelR, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            val dst = RectF(cx - labelR, cy - labelR, cx + labelR, cy + labelR)
            canvas.drawBitmap(artwork, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(save)
        } else {
            canvas.drawCircle(cx, cy, labelR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor })
        }

        // Center spindle hole
        canvas.drawCircle(cx, cy, discR * 0.065f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(14, 16, 22) })

        // Pivoted tonearm (engaged on groove when playing, resting at outer edge when paused)
        val pivotX = w * 0.85f
        val pivotY = h * 0.17f
        val armAngleDeg = if (isPlaying) 128.0 else 104.0
        val armRad = armAngleDeg * PI / 180.0
        val armLen = min(w, h) * 0.46f
        val tipX = pivotX + (cos(armRad) * armLen).toFloat()
        val tipY = pivotY + (sin(armRad) * armLen).toFloat()

        // Tonearm pivot base
        canvas.drawCircle(pivotX, pivotY, min(w, h) * 0.055f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 210, 220, 235)
        })
        // Tonearm shaft
        val armPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 234, 244)
            strokeWidth = maxOf(3f, min(w, h) * 0.018f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(pivotX, pivotY, tipX, tipY, armPaint)
        // Headshell cartridge
        canvas.drawCircle(tipX, tipY, min(w, h) * 0.026f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPlaying) accentColor else Color.rgb(180, 190, 204)
        })

        return bmp
    }

    /**
     * Retro Hi-Fi Cassette Deck Canvas (4x2):
     * Smoked Liquid Glass cassette shell tinted by ArtworkPalette, custom TextPaint
     * handwritten-style track label, and dual tape reels whose wound-tape radius visualizes
     * elapsed vs remaining track progress.
     */
    fun renderCassetteDeck(
        widthPx: Int,
        heightPx: Int,
        title: String,
        artist: String,
        progressFraction: Float,
        accentColor: Int,
        artwork: Bitmap?,
        isPlaying: Boolean,
        config: WidgetVisualConfig = WidgetVisualConfig()
    ): Bitmap {
        val (w, h) = WidgetBitmapBudget.computeSafeDimensions(
            desiredWidthPx = widthPx,
            desiredHeightPx = heightPx,
            scaleFactor = 0.75f,
            bytesPerPixel = WidgetBitmapBudget.BYTES_PER_PIXEL_RGB565,
            maxBytesForImage = 900_000L
        )
        val bmp = renderGlassBackdrop(w, h, artwork, accentColor, config, blurScale = 1.0f, maxBytes = 900_000L)
        val canvas = Canvas(bmp)
        val pad = min(w, h) * 0.07f
        val shell = RectF(pad, pad, w - pad, h - pad)

        // Smoked cassette shell body
        val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 16, 22, 32)
        }
        canvas.drawRoundRect(shell, 22f, 22f, shellPaint)
        canvas.drawRoundRect(shell, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.argb(90, 255, 255, 255)
        })

        // Top cream/tinted cassette paper label strip with custom TextPaint
        val labelRect = RectF(shell.left + w * 0.05f, shell.top + h * 0.08f, shell.right - w * 0.05f, shell.top + h * 0.40f)
        canvas.drawRoundRect(labelRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = blendColor(Color.rgb(245, 240, 230), accentColor, 0.14f)
        })
        // Accent stripe at bottom of label
        canvas.drawRect(
            labelRect.left,
            labelRect.bottom - 8f,
            labelRect.right,
            labelRect.bottom,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        )

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 24, 34)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            textSize = (h * 0.115f).coerceIn(16f, 34f)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(75, 84, 98)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = (h * 0.072f).coerceIn(11f, 22f)
        }
        val safeTitle = title.ifBlank { "Music Gallery" }.take(28)
        val safeArtist = artist.ifBlank { "Type II Chrome · Hi-Fi" }.take(34)
        canvas.drawText(safeTitle, labelRect.left + 14f, labelRect.top + labelRect.height() * 0.46f, titlePaint)
        canvas.drawText(safeArtist, labelRect.left + 14f, labelRect.top + labelRect.height() * 0.78f, artistPaint)

        // Central smoked tape window with dual reels visualizing elapsed vs remaining tape
        val windowRect = RectF(shell.left + w * 0.14f, shell.top + h * 0.47f, shell.right - w * 0.14f, shell.bottom - h * 0.14f)
        canvas.drawRoundRect(windowRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 8, 10, 16)
        })

        val p = progressFraction.coerceIn(0f, 1f)
        val reelY = windowRect.centerY()
        val leftReelX = windowRect.left + windowRect.width() * 0.25f
        val rightReelX = windowRect.right - windowRect.width() * 0.25f
        val hubR = windowRect.height() * 0.20f
        val maxTapeR = windowRect.height() * 0.42f
        val leftTapeR = hubR + (maxTapeR - hubR) * (1f - p * 0.75f)
        val rightTapeR = hubR + (maxTapeR - hubR) * (0.25f + p * 0.75f)

        val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(52, 34, 24) }
        val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 236, 245) }
        val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 24, 32)
            strokeWidth = 2.5f
        }

        // Wound magnetic tape packs
        canvas.drawCircle(leftReelX, reelY, leftTapeR, tapePaint)
        canvas.drawCircle(rightReelX, reelY, rightTapeR, tapePaint)
        // White reel hubs
        canvas.drawCircle(leftReelX, reelY, hubR, hubPaint)
        canvas.drawCircle(rightReelX, reelY, hubR, hubPaint)
        // Reel gear spokes
        val angleOffset = if (isPlaying) p * 360.0 else 0.0
        for (rx in listOf(leftReelX, rightReelX)) {
            for (k in 0 until 6) {
                val rad = (angleOffset + k * 60.0) * PI / 180.0
                canvas.drawLine(
                    rx + (cos(rad) * hubR * 0.25f).toFloat(),
                    reelY + (sin(rad) * hubR * 0.25f).toFloat(),
                    rx + (cos(rad) * hubR * 0.85f).toFloat(),
                    reelY + (sin(rad) * hubR * 0.85f).toFloat(),
                    spokePaint
                )
            }
        }

        // Corner screws
        val screwPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 200, 210, 224) }
        val sr = 4f
        canvas.drawCircle(shell.left + 12f, shell.top + 12f, sr, screwPaint)
        canvas.drawCircle(shell.right - 12f, shell.top + 12f, sr, screwPaint)
        canvas.drawCircle(shell.left + 12f, shell.bottom - 12f, sr, screwPaint)
        canvas.drawCircle(shell.right - 12f, shell.bottom - 12f, sr, screwPaint)

        return bmp
    }

    /**
     * Stepped waveform bar for the Liquid Glass Hero Card (4x2 / 4x3 Lock Screen Hub).
     */
    fun renderWaveformBar(
        widthPx: Int,
        heightPx: Int,
        progressFraction: Float,
        accentColor: Int,
        seed: Int = 42
    ): Bitmap {
        val w = widthPx.coerceIn(120, 640)
        val h = heightPx.coerceIn(16, 48)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val barCount = 34
        val gap = 3f
        val barW = ((w - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(72, 255, 255, 255) }
        val filledBars = (barCount * progressFraction.coerceIn(0f, 1f)).toInt()

        for (i in 0 until barCount) {
            val wave = kotlin.math.abs(sin((i + 1) * 0.72 + (seed % 19))).toFloat()
            val barH = (h * (0.28f + 0.68f * wave)).coerceIn(4f, h.toFloat())
            val left = i * (barW + gap)
            val top = (h - barH) / 2f
            canvas.drawRoundRect(
                RectF(left, top, left + barW, top + barH),
                barW / 2f,
                barW / 2f,
                if (i <= filledBars) activePaint else inactivePaint
            )
        }
        return out
    }

    private fun drawSubtleRim(canvas: Canvas, w: Int, h: Int, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            this.color = color
        }
        canvas.drawRect(1f, 1f, (w - 1).toFloat(), (h - 1).toFloat(), paint)
    }

    private fun fastBlurredArtwork(source: Bitmap, smallW: Int, smallH: Int, passes: Int): Bitmap {
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
            .copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(smallW * smallH)
        val temp = IntArray(smallW * smallH)
        small.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)

        repeat(passes) {
            // Horizontal 3-tap box blur
            for (y in 0 until smallH) {
                val row = y * smallW
                for (x in 0 until smallW) {
                    val p0 = pixels[row + maxOf(0, x - 1)]
                    val p1 = pixels[row + x]
                    val p2 = pixels[row + minOf(smallW - 1, x + 1)]
                    val r = (Color.red(p0) + Color.red(p1) + Color.red(p2)) / 3
                    val g = (Color.green(p0) + Color.green(p1) + Color.green(p2)) / 3
                    val b = (Color.blue(p0) + Color.blue(p1) + Color.blue(p2)) / 3
                    temp[row + x] = Color.rgb(r, g, b)
                }
            }
            // Vertical 3-tap box blur
            for (y in 0 until smallH) {
                val y0 = maxOf(0, y - 1) * smallW
                val y1 = y * smallW
                val y2 = minOf(smallH - 1, y + 1) * smallW
                for (x in 0 until smallW) {
                    val p0 = temp[y0 + x]
                    val p1 = temp[y1 + x]
                    val p2 = temp[y2 + x]
                    val r = (Color.red(p0) + Color.red(p1) + Color.red(p2)) / 3
                    val g = (Color.green(p0) + Color.green(p1) + Color.green(p2)) / 3
                    val b = (Color.blue(p0) + Color.blue(p1) + Color.blue(p2)) / 3
                    pixels[y1 + x] = Color.rgb(r, g, b)
                }
            }
        }
        small.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        return small
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun blendColor(c1: Int, c2: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(c1) * (1f - t) + Color.red(c2) * t).toInt()
        val g = (Color.green(c1) * (1f - t) + Color.green(c2) * t).toInt()
        val b = (Color.blue(c1) * (1f - t) + Color.blue(c2) * t).toInt()
        return Color.rgb(r, g, b)
    }
}
