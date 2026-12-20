package com.prathyushin.musicgallery.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.palette.graphics.Palette
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.playback.AmbientSoundMode
import com.prathyushin.musicgallery.playback.AmbientSoundscapeEngine
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import com.prathyushin.musicgallery.ui.lockscreen.LockScreenPlayerActivity

/** 1. Liquid Glass Capsule (4x1) + native Chronometer */
class MusicWidgetCompactProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateCompact(context, manager, ids)
    }
}

/** 2. Liquid Glass Hero Card (4x2 Home / 4x3 Lock Screen Hub) */
class MusicWidgetCardProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateHeroCard(context, manager, ids)
    }
}

/** 3. Tactile Vinyl Turntable (2x2 -> 4x2) */
class MusicWidgetMinimalProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateVinylTurntable(context, manager, ids)
    }
}

/** 4. Retro Hi-Fi Cassette Deck (4x2) */
class MusicWidgetCassetteProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateCassetteDeck(context, manager, ids)
    }
}

/** 5. Live Synced Lyrics Card (4x2 -> 4x3 Lock Screen Hub) */
class MusicWidgetLyricsProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateLyricsCard(context, manager, ids)
    }
}

/** 6. Ambient & Mood Launcher (2x2 -> 4x2) */
class MusicWidgetAmbientProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateAmbientLauncher(context, manager, ids)
    }
}

/** 7. Extra-Large Studio Dashboard (4x4) */
class MusicWidgetStudioProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.updateStudioDashboard(context, manager, ids)
    }
}

data class WidgetPlaybackSnapshot(
    val title: String = "Music Gallery",
    val artist: String = "Tap to play offline library",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isFavorite: Boolean = false,
    val audioSpecLabel: String = "HI-RES",
    val activeLyric: String = "Play a song to view synced lyrics",
    val nextLyric: String = "Tap card to open full lyrics",
    val upNextTitles: List<String> = emptyList(),
    val artwork: Bitmap? = null,
    val accentColor: Int = Color.rgb(55, 129, 252)
)

/**
 * Debounced event-driven Widget Sync Coordinator & Hybrid Offscreen Canvas Renderer host.
 *
 * - Debounces bursts by 150ms and defers non-essential redraws when !powerManager.isInteractive.
 * - Uses Android 17 WidgetBitmapBudget (RGB_565, <= ~1.0 MiB per widget).
 * - Embeds native RemoteViews.setChronometer for zero-CPU live MM:SS elapsed timers.
 * - Routes WIDGET_CATEGORY_KEYGUARD (Android 16/17 Lock Screen Hub) card taps straight to
 *   LockScreenPlayerActivity (showWhenLocked="true") so listeners expand without unlocking.
 * - Ships a 0-bitmap emergency fallback RemoteViews on any render/IPC exception.
 * - Publishes Android 15-17 (API 35+) live Generated Widget Previews via setWidgetPreview.
 */
object WidgetUpdater {
    const val ACTION_TOGGLE_PLAY = "com.prathyushin.musicgallery.widget.TOGGLE_PLAY"
    const val ACTION_NEXT = "com.prathyushin.musicgallery.widget.NEXT"
    const val ACTION_PREV = "com.prathyushin.musicgallery.widget.PREV"
    const val ACTION_TOGGLE_FAVORITE = "com.prathyushin.musicgallery.widget.TOGGLE_FAVORITE"
    const val ACTION_CYCLE_REPEAT = "com.prathyushin.musicgallery.widget.CYCLE_REPEAT"
    const val ACTION_AMBIENT_RAIN = "com.prathyushin.musicgallery.widget.AMBIENT_RAIN"
    const val ACTION_AMBIENT_OCEAN = "com.prathyushin.musicgallery.widget.AMBIENT_OCEAN"
    const val ACTION_AMBIENT_FIRE = "com.prathyushin.musicgallery.widget.AMBIENT_FIRE"
    const val ACTION_AMBIENT_FOCUS = "com.prathyushin.musicgallery.widget.AMBIENT_FOCUS"

    private const val DEBOUNCE_MS = 150L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRefresh: Runnable? = null

    @Volatile
    private var snapshot = WidgetPlaybackSnapshot()

    fun updateAll(
        context: Context,
        title: String?,
        artist: String?,
        isPlaying: Boolean,
        artwork: Bitmap?
    ) {
        val accent = extractAccent(artwork)
        publishSnapshot(
            context = context,
            newSnapshot = snapshot.copy(
                title = title?.takeIf { it.isNotBlank() } ?: snapshot.title,
                artist = artist?.takeIf { it.isNotBlank() } ?: snapshot.artist,
                isPlaying = isPlaying,
                artwork = artwork ?: snapshot.artwork,
                accentColor = accent
            )
        )
    }

    fun publishSnapshot(
        context: Context,
        newSnapshot: WidgetPlaybackSnapshot,
        forceInteractive: Boolean = false
    ) {
        snapshot = newSnapshot
        val appCtx = context.applicationContext
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (!forceInteractive && pm != null && !pm.isInteractive) {
            return
        }
        pendingRefresh?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            refreshAllInstalledWidgets(appCtx)
        }
        pendingRefresh = task
        mainHandler.postDelayed(task, DEBOUNCE_MS)
    }

    fun refreshAllInstalledWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        fun idsOf(cls: Class<*>): IntArray =
            runCatching { manager.getAppWidgetIds(ComponentName(context, cls)) }.getOrDefault(IntArray(0))

        idsOf(MusicWidgetCompactProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            updateCompact(context, manager, it)
        }
        idsOf(MusicWidgetCardProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            updateHeroCard(context, manager, it)
        }
        idsOf(MusicWidgetMinimalProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            updateVinylTurntable(context, manager, it)
        }
        idsOf(MusicWidgetCassetteProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            updateCassetteDeck(context, manager, it)
        }
        idsOf(MusicWidgetLyricsProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            updateLyricsCard(context, manager, it)
        }
        idsOf(MusicWidgetAmbientProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            updateAmbientLauncher(context, manager, it)
        }
        idsOf(MusicWidgetStudioProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            updateStudioDashboard(context, manager, it)
        }
    }

    /**
     * Publishes live Generated Widget Previews on Android 15-17 (API 35+) for both
     * HOME_SCREEN and KEYGUARD (Lock Screen Hub) pickers.
     */
    fun publishGeneratedPreviews(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val manager = AppWidgetManager.getInstance(context)
        val categories = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or
            AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        val targets = listOf(
            MusicWidgetCompactProvider::class.java to buildCompactViews(context, WidgetVisualConfig(), isKeyguard = false),
            MusicWidgetCardProvider::class.java to buildHeroViews(context, WidgetVisualConfig(), isKeyguard = true),
            MusicWidgetMinimalProvider::class.java to buildVinylViews(context, WidgetVisualConfig(), isKeyguard = false),
            MusicWidgetCassetteProvider::class.java to buildCassetteViews(context, WidgetVisualConfig(), isKeyguard = false),
            MusicWidgetLyricsProvider::class.java to buildLyricsViews(context, WidgetVisualConfig(), isKeyguard = true),
            MusicWidgetAmbientProvider::class.java to buildAmbientViews(context, WidgetVisualConfig()),
            MusicWidgetStudioProvider::class.java to buildStudioViews(context, WidgetVisualConfig(), isKeyguard = false)
        )
        targets.forEach { (cls, views) ->
            runCatching {
                manager.setWidgetPreview(ComponentName(context, cls), categories, views)
            }
        }
    }

    fun updateCompact(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = SessionStore(context.applicationContext)
        ids.forEach { widgetId ->
            pushSafely(context, manager, widgetId) {
                val cfg = store.loadWidgetConfig(widgetId)
                buildCompactViews(context, cfg, isKeyguardWidget(manager, widgetId))
            }
        }
    }

    fun updateHeroCard(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = SessionStore(context.applicationContext)
        ids.forEach { widgetId ->
            pushSafely(context, manager, widgetId) {
                val cfg = store.loadWidgetConfig(widgetId)
                buildHeroViews(context, cfg, isKeyguardWidget(manager, widgetId))
            }
        }
    }

    fun updateVinylTurntable(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = SessionStore(context.applicationContext)
        ids.forEach { widgetId ->
            pushSafely(context, manager, widgetId) {
                val cfg = store.loadWidgetConfig(widgetId)
                buildVinylViews(context, cfg, isKeyguardWidget(manager, widgetId))
            }
        }
    }

    fun updateCassetteDeck(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = SessionStore(context.applicationContext)
        ids.forEach { widgetId ->
            pushSafely(context, manager, widgetId) {
                val cfg = store.loadWidgetConfig(widgetId)
                buildCassetteViews(context, cfg, isKeyguardWidget(manager, widgetId))
            }
        }
    }

    fun updateLyricsCard(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = SessionStore(context.applicationContext)
        ids.forEach { widgetId ->
            pushSafely(context, manager, widgetId) {
                val cfg = store.loadWidgetConfig(widgetId)
                buildLyricsViews(context, cfg, isKeyguardWidget(manager, widgetId))
            }
        }
    }

    fun updateAmbientLauncher(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = SessionStore(context.applicationContext)
        ids.forEach { widgetId ->
            pushSafely(context, manager, widgetId) {
                val cfg = store.loadWidgetConfig(widgetId)
                buildAmbientViews(context, cfg)
            }
        }
    }

    fun updateStudioDashboard(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = SessionStore(context.applicationContext)
        ids.forEach { widgetId ->
            pushSafely(context, manager, widgetId) {
                val cfg = store.loadWidgetConfig(widgetId)
                buildStudioViews(context, cfg, isKeyguardWidget(manager, widgetId))
            }
        }
    }

    private fun pushSafely(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        builder: () -> RemoteViews
    ) {
        try {
            manager.updateAppWidget(widgetId, builder())
        } catch (_: Throwable) {
            // Zero-bitmap emergency fallback RemoteViews (Android 17 Binder safety invariant)
            val fallback = RemoteViews(context.packageName, R.layout.widget_fallback).apply {
                setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard = false))
                setTextViewText(R.id.widget_title, snapshot.title)
                setTextViewText(R.id.widget_artist, snapshot.artist)
            }
            runCatching { manager.updateAppWidget(widgetId, fallback) }
        }
    }

    private fun buildCompactViews(context: Context, config: WidgetVisualConfig, isKeyguard: Boolean): RemoteViews {
        val s = snapshot
        val backdrop = LiquidWidgetRenderer.renderGlassBackdrop(
            widthPx = 880,
            heightPx = 220,
            artwork = s.artwork,
            accentColor = s.accentColor,
            config = config,
            blurScale = 0.75f,
            maxBytes = 460_000L
        )
        return RemoteViews(context.packageName, R.layout.widget_compact).apply {
            setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard))
            setImageViewBitmap(R.id.widget_backdrop, backdrop)
            setTextViewText(R.id.widget_title, s.title)
            setTextViewText(R.id.widget_artist, s.artist)
            bindArtBitmap(this, R.id.widget_art, s.artwork, 160)
            bindChronometer(this, R.id.widget_chronometer, s.positionMs, s.isPlaying, config.showChronometer)
            setImageViewResource(R.id.widget_play_pause, if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setOnClickPendingIntent(R.id.widget_prev, serviceActionIntent(context, 2004, ACTION_PREV))
            setOnClickPendingIntent(R.id.widget_play_pause, serviceActionIntent(context, 2002, ACTION_TOGGLE_PLAY))
            setOnClickPendingIntent(R.id.widget_next, serviceActionIntent(context, 2003, ACTION_NEXT))
        }
    }

    private fun buildHeroViews(context: Context, config: WidgetVisualConfig, isKeyguard: Boolean): RemoteViews {
        val s = snapshot
        val backdrop = LiquidWidgetRenderer.renderGlassBackdrop(
            widthPx = 880,
            heightPx = 440,
            artwork = s.artwork,
            accentColor = s.accentColor,
            config = config,
            blurScale = 0.75f,
            maxBytes = 760_000L
        )
        val progress = if (s.durationMs > 0L) (s.positionMs.toFloat() / s.durationMs.toFloat()).coerceIn(0f, 1f) else 0.35f
        return RemoteViews(context.packageName, R.layout.widget_card).apply {
            setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard))
            setImageViewBitmap(R.id.widget_backdrop, backdrop)
            setTextViewText(R.id.widget_title, s.title)
            setTextViewText(R.id.widget_artist, s.artist)
            setViewVisibility(R.id.widget_badge, if (config.showAudioBadge) View.VISIBLE else View.GONE)
            setTextViewText(R.id.widget_badge, "NOW PLAYING · ${s.audioSpecLabel}")
            bindArtBitmap(this, R.id.widget_art, s.artwork, 224)
            bindChronometer(this, R.id.widget_chronometer, s.positionMs, s.isPlaying, config.showChronometer)
            if (config.showWaveform) {
                setViewVisibility(R.id.widget_waveform, View.VISIBLE)
                val wave = LiquidWidgetRenderer.renderWaveformBar(360, 28, progress, s.accentColor, s.title.hashCode())
                setImageViewBitmap(R.id.widget_waveform, wave)
            } else {
                setViewVisibility(R.id.widget_waveform, View.GONE)
            }
            setImageViewResource(R.id.widget_play_pause, if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setImageViewResource(R.id.widget_fav, if (s.isFavorite) R.drawable.ic_notif_fav_on else R.drawable.ic_notif_fav_off)
            setOnClickPendingIntent(R.id.widget_repeat, serviceActionIntent(context, 2005, ACTION_CYCLE_REPEAT))
            setOnClickPendingIntent(R.id.widget_prev, serviceActionIntent(context, 2004, ACTION_PREV))
            setOnClickPendingIntent(R.id.widget_play_pause, serviceActionIntent(context, 2002, ACTION_TOGGLE_PLAY))
            setOnClickPendingIntent(R.id.widget_next, serviceActionIntent(context, 2003, ACTION_NEXT))
            setOnClickPendingIntent(R.id.widget_fav, serviceActionIntent(context, 2006, ACTION_TOGGLE_FAVORITE))
        }
    }

    private fun buildVinylViews(context: Context, config: WidgetVisualConfig, isKeyguard: Boolean): RemoteViews {
        val s = snapshot
        val turntable = LiquidWidgetRenderer.renderVinylTurntable(
            sizePx = 480,
            artwork = s.artwork,
            isPlaying = s.isPlaying,
            accentColor = s.accentColor,
            config = config
        )
        return RemoteViews(context.packageName, R.layout.widget_minimal).apply {
            setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard))
            setImageViewBitmap(R.id.widget_art, turntable)
            setTextViewText(R.id.widget_title, s.title)
            setImageViewResource(R.id.widget_play_pause, if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setOnClickPendingIntent(R.id.widget_play_pause, serviceActionIntent(context, 2002, ACTION_TOGGLE_PLAY))
        }
    }

    private fun buildCassetteViews(context: Context, config: WidgetVisualConfig, isKeyguard: Boolean): RemoteViews {
        val s = snapshot
        val progress = if (s.durationMs > 0L) (s.positionMs.toFloat() / s.durationMs.toFloat()).coerceIn(0f, 1f) else 0.25f
        val deck = LiquidWidgetRenderer.renderCassetteDeck(
            widthPx = 880,
            heightPx = 440,
            title = s.title,
            artist = s.artist,
            progressFraction = progress,
            accentColor = s.accentColor,
            artwork = s.artwork,
            isPlaying = s.isPlaying,
            config = config
        )
        return RemoteViews(context.packageName, R.layout.widget_cassette).apply {
            setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard))
            setImageViewBitmap(R.id.widget_cassette_canvas, deck)
            setImageViewResource(R.id.widget_play_pause, if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setOnClickPendingIntent(R.id.widget_prev, serviceActionIntent(context, 2004, ACTION_PREV))
            setOnClickPendingIntent(R.id.widget_play_pause, serviceActionIntent(context, 2002, ACTION_TOGGLE_PLAY))
            setOnClickPendingIntent(R.id.widget_next, serviceActionIntent(context, 2003, ACTION_NEXT))
        }
    }

    private fun buildLyricsViews(context: Context, config: WidgetVisualConfig, isKeyguard: Boolean): RemoteViews {
        val s = snapshot
        val backdrop = LiquidWidgetRenderer.renderGlassBackdrop(
            widthPx = 640,
            heightPx = 320,
            artwork = s.artwork,
            accentColor = s.accentColor,
            config = config,
            blurScale = 0.5f,
            maxBytes = 420_000L
        )
        return RemoteViews(context.packageName, R.layout.widget_lyrics).apply {
            setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard))
            setImageViewBitmap(R.id.widget_backdrop, backdrop)
            setTextViewText(R.id.widget_title, "LIVE LYRICS · ${s.title}")
            setTextViewText(R.id.widget_lyric_active, s.activeLyric)
            setTextViewText(R.id.widget_lyric_next, s.nextLyric)
            setImageViewResource(R.id.widget_play_pause, if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setOnClickPendingIntent(R.id.widget_play_pause, serviceActionIntent(context, 2002, ACTION_TOGGLE_PLAY))
            setOnClickPendingIntent(R.id.widget_next, serviceActionIntent(context, 2003, ACTION_NEXT))
        }
    }

    private fun buildAmbientViews(context: Context, config: WidgetVisualConfig): RemoteViews {
        val s = snapshot
        val activeMode = AmbientSoundscapeEngine.mode.value
        val backdrop = LiquidWidgetRenderer.renderGlassBackdrop(
            widthPx = 480,
            heightPx = 480,
            artwork = null,
            accentColor = s.accentColor,
            config = config,
            blurScale = 0.5f,
            maxBytes = 240_000L
        )
        return RemoteViews(context.packageName, R.layout.widget_ambient).apply {
            setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard = false))
            setImageViewBitmap(R.id.widget_backdrop, backdrop)
            val statusLabel = if (activeMode == AmbientSoundMode.OFF) {
                "AMBIENT & MOODS · TAP TO MIX"
            } else {
                "AMBIENT ACTIVE · ${activeMode.label.uppercase()}"
            }
            setTextViewText(R.id.widget_ambient_status, statusLabel)
            setOnClickPendingIntent(R.id.widget_tile_rain, serviceActionIntent(context, 2010, ACTION_AMBIENT_RAIN))
            setOnClickPendingIntent(R.id.widget_tile_ocean, serviceActionIntent(context, 2011, ACTION_AMBIENT_OCEAN))
            setOnClickPendingIntent(R.id.widget_tile_fire, serviceActionIntent(context, 2012, ACTION_AMBIENT_FIRE))
            setOnClickPendingIntent(R.id.widget_tile_focus, serviceActionIntent(context, 2013, ACTION_AMBIENT_FOCUS))
        }
    }

    private fun buildStudioViews(context: Context, config: WidgetVisualConfig, isKeyguard: Boolean): RemoteViews {
        val s = snapshot
        val backdrop = LiquidWidgetRenderer.renderGlassBackdrop(
            widthPx = 640,
            heightPx = 640,
            artwork = s.artwork,
            accentColor = s.accentColor,
            config = config,
            blurScale = 0.5f,
            maxBytes = 780_000L
        )
        return RemoteViews(context.packageName, R.layout.widget_studio).apply {
            setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, isKeyguard))
            setImageViewBitmap(R.id.widget_backdrop, backdrop)
            setTextViewText(R.id.widget_title, s.title)
            setTextViewText(R.id.widget_artist, s.artist)
            bindArtBitmap(this, R.id.widget_art, s.artwork, 192)
            setTextViewText(R.id.widget_queue_1, "1 · ${s.upNextTitles.getOrNull(0) ?: "Queue ready"}")
            setTextViewText(R.id.widget_queue_2, "2 · ${s.upNextTitles.getOrNull(1) ?: "Tap to explore library"}")
            setTextViewText(R.id.widget_queue_3, "3 · ${s.upNextTitles.getOrNull(2) ?: "Offline audio & podcasts"}")
            setImageViewResource(R.id.widget_play_pause, if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setOnClickPendingIntent(R.id.widget_prev, serviceActionIntent(context, 2004, ACTION_PREV))
            setOnClickPendingIntent(R.id.widget_play_pause, serviceActionIntent(context, 2002, ACTION_TOGGLE_PLAY))
            setOnClickPendingIntent(R.id.widget_next, serviceActionIntent(context, 2003, ACTION_NEXT))
            setOnClickPendingIntent(R.id.widget_tile_rain, serviceActionIntent(context, 2010, ACTION_AMBIENT_RAIN))
            setOnClickPendingIntent(R.id.widget_tile_focus, serviceActionIntent(context, 2013, ACTION_AMBIENT_FOCUS))
        }
    }

    private fun bindArtBitmap(views: RemoteViews, viewId: Int, art: Bitmap?, sizePx: Int) {
        if (art != null) {
            val rgb565 = WidgetBitmapBudget.toOpaqueRgb565(art, sizePx)
            views.setImageViewBitmap(viewId, rgb565)
        } else {
            views.setImageViewResource(viewId, R.drawable.ic_music_notification)
        }
    }

    private fun bindChronometer(
        views: RemoteViews,
        viewId: Int,
        positionMs: Long,
        isPlaying: Boolean,
        visible: Boolean
    ) {
        if (!visible) {
            views.setViewVisibility(viewId, View.GONE)
            return
        }
        views.setViewVisibility(viewId, View.VISIBLE)
        val base = SystemClock.elapsedRealtime() - positionMs.coerceAtLeast(0L)
        views.setChronometer(viewId, base, null, isPlaying)
    }

    private fun isKeyguardWidget(manager: AppWidgetManager, widgetId: Int): Boolean {
        val opts = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull() ?: return false
        val category = opts.getInt(
            AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        )
        return category == AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
    }

    private fun openPlayerIntent(context: Context, isKeyguard: Boolean): PendingIntent {
        val target = if (isKeyguard) {
            Intent(context, LockScreenPlayerActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
            }
        }
        val reqCode = if (isKeyguard) 2099 else 2001
        return PendingIntent.getActivity(
            context,
            reqCode,
            target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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

    private fun extractAccent(artwork: Bitmap?): Int {
        if (artwork == null) return Color.rgb(55, 129, 252)
        return runCatching {
            val p = Palette.from(artwork).generate()
            p.getVibrantColor(p.getLightVibrantColor(Color.rgb(55, 129, 252)))
        }.getOrDefault(Color.rgb(55, 129, 252))
    }
}
