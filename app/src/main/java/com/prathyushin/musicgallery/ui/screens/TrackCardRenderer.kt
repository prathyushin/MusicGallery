package com.prathyushin.musicgallery.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object TrackCardRenderer {

    suspend fun shareTrackOrLyricCard(
        context: Context,
        track: Track,
        accentColorArgb: Int,
        lyricQuote: String? = null
    ) {
        val art = ArtworkRepository.loadBitmap(context, track, sizePx = 720)
        val file = withContext(Dispatchers.IO) {
            val bitmap = renderCardBitmap(track, art, accentColorArgb, lyricQuote)
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val out = File(dir, "music_gallery_card_${track.id}.png")
            FileOutputStream(out).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bitmap.recycle()
            out
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareText = if (!lyricQuote.isNullOrBlank()) {
            "\"$lyricQuote\" — ${track.title} by ${track.artist} · Music Gallery"
        } else {
            "Listening to ${track.title} by ${track.artist} on Music Gallery"
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Story Card").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderCardBitmap(
        track: Track,
        art: Bitmap?,
        accentArgb: Int,
        lyricQuote: String?
    ): Bitmap {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF0A0A10.toInt(), 0xFF171625.toInt(), 0xFF09090D.toInt()),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.36f, 640f,
                intArrayOf(withAlpha(accentArgb, 135), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(w * 0.5f, h * 0.36f, 640f, orbPaint)

        // Liquid Glass Card
        val cardRect = RectF(84f, 190f, w - 84f, h - 190f)
        canvas.drawRoundRect(cardRect, 64f, 64f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1EFFFFFF })
        canvas.drawRoundRect(
            cardRect,
            64f,
            64f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = 0x40FFFFFF
            }
        )

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 30f
            letterSpacing = 0.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            if (lyricQuote.isNullOrBlank()) "NOW PLAYING" else "LYRIC MOMENT",
            148f,
            286f,
            tagPaint
        )

        // Album Artwork
        val artSize = if (lyricQuote.isNullOrBlank()) 760f else 540f
        val artLeft = (w - artSize) / 2f
        val artTop = 340f
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        if (art != null) {
            canvas.save()
            val clipPath = Path().apply { addRoundRect(artRect, 48f, 48f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(art, Rect(0, 0, art.width, art.height), artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            canvas.drawRoundRect(artRect, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
        }

        var cursorY = artTop + artSize + 92f

        if (!lyricQuote.isNullOrBlank()) {
            val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 54f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val lines = wrapText("“$lyricQuote”", quotePaint, w - 296f).take(4)
            lines.forEach { line ->
                canvas.drawText(line, 148f, cursorY, quotePaint)
                cursorY += 72f
            }
            cursorY += 36f
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (lyricQuote.isNullOrBlank()) 66f else 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            textSize = if (lyricQuote.isNullOrBlank()) 40f else 34f
        }

        val titleLines = wrapText(track.title, titlePaint, w - 296f).take(2)
        titleLines.forEach { line ->
            canvas.drawText(line, 148f, cursorY, titlePaint)
            cursorY += if (lyricQuote.isNullOrBlank()) 80f else 62f
        }
        canvas.drawText(track.artist, 148f, cursorY + 8f, artistPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            textSize = 30f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("MUSIC GALLERY · LIQUID GLASS", 148f, h - 252f, footerPaint)
        return bmp
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines += current
                current = word
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines
    }

    private fun withAlpha(argb: Int, alpha: Int): Int {
        return (alpha.coerceIn(0, 255) shl 24) or (argb and 0x00FFFFFF)
    }
}
