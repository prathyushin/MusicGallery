package com.prathyushin.musicgallery.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.prathyushin.musicgallery.data.YearlyWrapData
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object WrapPosterRenderer {

    suspend fun sharePoster(context: Context, wrap: YearlyWrapData, accentColorArgb: Int) {
        val topArt = wrap.topTracks.firstOrNull()?.track?.let {
            ArtworkRepository.loadBitmap(context, it, sizePx = 640)
        }
        val file = withContext(Dispatchers.IO) {
            val bitmap = renderPosterBitmap(wrap, topArt, accentColorArgb)
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val out = File(dir, "music_gallery_wrap_${wrap.year}.png")
            FileOutputStream(out).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bitmap.recycle()
            out
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "My ${wrap.year} Music Gallery Wrap — ${wrap.minutesPlayed} minutes played")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${wrap.year} Wrap-Up").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderPosterBitmap(
        wrap: YearlyWrapData,
        topArt: Bitmap?,
        accentArgb: Int
    ): Bitmap {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Deep obsidian gradient backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF0A0A10.toInt(), 0xFF161326.toInt(), 0xFF09090D.toInt()),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Glowing aura orbs
        val orb1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.25f, h * 0.22f, 520f,
                intArrayOf(withAlpha(accentArgb, 115), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(w * 0.25f, h * 0.22f, 520f, orb1)

        val orb2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.80f, h * 0.72f, 540f,
                intArrayOf(0x66A855F7, Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(w * 0.80f, h * 0.72f, 540f, orb2)

        // Glass card frame
        val cardRect = RectF(64f, 88f, w - 64f, h - 88f)
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1AFFFFFF }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0x33FFFFFF
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardFill)
        canvas.drawRoundRect(cardRect, 56f, 56f, cardStroke)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 30f
            letterSpacing = 0.18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB3FFFFFF.toInt()
            textSize = 32f
        }
        val metricValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 62f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 28f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 33f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val ownerLabel = if (wrap.userName.isNotBlank()) {
            "${wrap.userName.uppercase()}'S ${wrap.year} WRAP"
        } else {
            "MUSIC GALLERY · ${wrap.year} WRAP"
        }
        canvas.drawText(ownerLabel, 118f, 180f, labelPaint)
        canvas.drawText("${wrap.year} Replay", 118f, 268f, titlePaint)
        canvas.drawText("${wrap.listenerRhythmLabel} · Peak ${wrap.peakMonthLabel}", 118f, 322f, subPaint)

        // Hero Artwork
        val artSize = 420f
        val artLeft = (w - artSize) / 2f
        val artTop = 385f
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        if (topArt != null) {
            val save = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(artRect, 44f, 44f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(topArt, Rect(0, 0, topArt.width, topArt.height), artRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(save)
        } else {
            val placeholder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
            canvas.drawRoundRect(artRect, 44f, 44f, placeholder)
        }
        canvas.drawRoundRect(artRect, 44f, 44f, cardStroke)

        // Key metrics row
        val metricTop = 880f
        canvas.drawText("${wrap.minutesPlayed}", 118f, metricTop, metricValuePaint)
        canvas.drawText("MINUTES LISTENED", 118f, metricTop + 42f, subPaint)

        canvas.drawText("${wrap.uniqueArtists}", 580f, metricTop, metricValuePaint)
        canvas.drawText("ARTISTS PLAYED", 580f, metricTop + 42f, subPaint)

        // Top 5 Artists & Top 5 Songs columns
        val colTop = 1020f
        canvas.drawText("TOP ARTISTS", 118f, colTop, sectionTitlePaint)
        canvas.drawText("TOP SONGS", 560f, colTop, sectionTitlePaint)

        for (i in 0 until 5) {
            val y = colTop + 66f + i * 74f
            val artist = wrap.topArtists.getOrNull(i)?.artist ?: "—"
            val song = wrap.topTracks.getOrNull(i)?.track?.title ?: "—"
            canvas.drawText("${i + 1}. ${ellipsize(artist, 16)}", 118f, y, rowPaint)
            canvas.drawText("${i + 1}. ${ellipsize(song, 17)}", 560f, y, rowPaint)
        }

        // Top Song & Footer
        val topSong = wrap.topTracks.firstOrNull()
        val footerTop = 1520f
        val pillRect = RectF(118f, footerTop, w - 118f, footerTop + 160f)
        canvas.drawRoundRect(pillRect, 34f, 34f, cardFill)
        canvas.drawRoundRect(pillRect, 34f, 34f, cardStroke)
        canvas.drawText("MOST PLAYED TRACK", 156f, footerTop + 56f, sectionTitlePaint)
        val topTrackLabel = if (topSong != null) {
            "${ellipsize(topSong.track.title, 26)} · ${topSong.playCount}x"
        } else {
            "Start listening to build your mix"
        }
        canvas.drawText(topTrackLabel, 156f, footerTop + 114f, rowPaint)

        canvas.drawText("100% Offline · Music Gallery", 118f, h - 140f, subPaint)
        return bmp
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun ellipsize(text: String, maxChars: Int): String {
        return if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
    }
}
