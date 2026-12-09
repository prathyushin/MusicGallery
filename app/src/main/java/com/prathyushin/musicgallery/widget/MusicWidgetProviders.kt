package com.prathyushin.musicgallery.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.playback.MusicPlaybackService

class MusicWidgetCompactProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateProvider(context, manager, ids, R.layout.widget_compact, hasPrev = false, hasNext = true)
    }
}

class MusicWidgetCardProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateProvider(context, manager, ids, R.layout.widget_card, hasPrev = true, hasNext = true)
    }
}

class MusicWidgetMinimalProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateProvider(context, manager, ids, R.layout.widget_minimal, hasPrev = false, hasNext = false)
    }
}

object WidgetUpdater {
    const val ACTION_TOGGLE_PLAY = "com.prathyushin.musicgallery.widget.TOGGLE_PLAY"
    const val ACTION_NEXT = "com.prathyushin.musicgallery.widget.NEXT"
    const val ACTION_PREV = "com.prathyushin.musicgallery.widget.PREV"

    private var lastTitle: String = "Music Gallery"
    private var lastArtist: String = "Tap to play offline library"
    private var lastPlaying: Boolean = false
    private var lastArtwork: Bitmap? = null

    fun updateAll(
        context: Context,
        title: String?,
        artist: String?,
        isPlaying: Boolean,
        artwork: Bitmap?
    ) {
        if (!title.isNullOrBlank()) lastTitle = title
        if (!artist.isNullOrBlank()) lastArtist = artist
        lastPlaying = isPlaying
        lastArtwork = artwork

        val manager = AppWidgetManager.getInstance(context)
        val compactIds = manager.getAppWidgetIds(ComponentName(context, MusicWidgetCompactProvider::class.java))
        if (compactIds.isNotEmpty()) {
            updateProvider(context, manager, compactIds, R.layout.widget_compact, hasPrev = false, hasNext = true)
        }
        val cardIds = manager.getAppWidgetIds(ComponentName(context, MusicWidgetCardProvider::class.java))
        if (cardIds.isNotEmpty()) {
            updateProvider(context, manager, cardIds, R.layout.widget_card, hasPrev = true, hasNext = true)
        }
        val minimalIds = manager.getAppWidgetIds(ComponentName(context, MusicWidgetMinimalProvider::class.java))
        if (minimalIds.isNotEmpty()) {
            updateProvider(context, manager, minimalIds, R.layout.widget_minimal, hasPrev = false, hasNext = false)
        }
    }

    fun updateProvider(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        layoutId: Int,
        hasPrev: Boolean,
        hasNext: Boolean
    ) {
        val openIntent = PendingIntent.getActivity(
            context,
            2001,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playPauseIntent = serviceActionIntent(context, 2002, ACTION_TOGGLE_PLAY)
        val nextIntent = serviceActionIntent(context, 2003, ACTION_NEXT)
        val prevIntent = serviceActionIntent(context, 2004, ACTION_PREV)

        ids.forEach { widgetId ->
            val views = RemoteViews(context.packageName, layoutId).apply {
                setOnClickPendingIntent(R.id.widget_root, openIntent)
                setTextViewText(R.id.widget_title, lastTitle)
                if (layoutId != R.layout.widget_minimal) {
                    setTextViewText(R.id.widget_artist, lastArtist)
                }
                if (lastArtwork != null) {
                    setImageViewBitmap(R.id.widget_art, lastArtwork)
                } else {
                    setImageViewResource(R.id.widget_art, R.drawable.ic_music_notification)
                }
                setImageViewResource(
                    R.id.widget_play_pause,
                    if (lastPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                )
                setOnClickPendingIntent(R.id.widget_play_pause, playPauseIntent)
                if (hasNext) setOnClickPendingIntent(R.id.widget_next, nextIntent)
                if (hasPrev) setOnClickPendingIntent(R.id.widget_prev, prevIntent)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }

    private fun serviceActionIntent(context: Context, reqCode: Int, action: String): PendingIntent {
        val intent = Intent(context, MusicPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
