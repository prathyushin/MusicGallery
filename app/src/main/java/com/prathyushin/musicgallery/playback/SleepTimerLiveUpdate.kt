package com.prathyushin.musicgallery.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R

/**
 * Android 16 (API 36), 16.1 (API 36.1), and 17 (API 37) Promoted Live Updates for
 * Music Gallery's time-bounded Sleep Timer countdown.
 *
 * Strictly separates Sleep Timer progress (Notification.ProgressStyle) from media playback
 * controls (Notification.MediaStyle), adhering to Android Live Updates promotion rules:
 * - No RemoteViews, no setColorized(true), no group summary, no IMPORTANCE_MIN.
 * - Keeps shortCriticalText under 7 characters (e.g. "12m", "45s") to fit the 96 dp status chip.
 * - Handles the API 36.0 vs 36.1+ promotion request split cleanly without manually setting
 *   FLAG_PROMOTED_ONGOING.
 */
object SleepTimerLiveUpdate {
    const val CHANNEL_ID = "music_gallery_sleep_timer_live"
    const val NOTIFICATION_ID = 4108
    private const val FADE_WINDOW_MS = 15_000L
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    private const val ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS =
        "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS"

    fun formatShortCriticalText(remainingMs: Long): String {
        val clamped = remainingMs.coerceAtLeast(0L)
        val totalSeconds = (clamped + 999L) / 1000L
        return when {
            totalSeconds >= 3600L -> {
                val hours = totalSeconds / 3600L
                val mins = (totalSeconds % 3600L) / 60L
                if (mins > 0) "${hours}h${mins}m" else "${hours}h"
            }
            totalSeconds >= 60L -> "${(totalSeconds + 59L) / 60L}m"
            else -> "${totalSeconds}s"
        }
    }

    fun computeProgressUnits(totalDurationMs: Long, remainingMs: Long): Pair<Int, Int> {
        val safeTotal = totalDurationMs.coerceAtLeast(1_000L)
        val elapsed = (safeTotal - remainingMs.coerceIn(0L, safeTotal)).coerceIn(0L, safeTotal)
        val maxUnits = 1000
        val currentUnits = ((elapsed.toDouble() / safeTotal.toDouble()) * maxUnits).toInt().coerceIn(0, maxUnits)
        return currentUnits to maxUnits
    }

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val method = nm?.javaClass?.methods?.firstOrNull { it.name == "canPostPromotedNotifications" }
            (method?.invoke(nm) as? Boolean) ?: NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
    }

    fun openPromotionSettings(context: Context) {
        val primary = Intent(ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(primary)
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun postOrUpdate(
        context: Context,
        totalDurationMs: Long,
        remainingMs: Long,
        endTimeMillis: Long,
        trackTitle: String? = null
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val openIntent = PendingIntent.getActivity(
            context,
            4109,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inFadeWindow = remainingMs <= FADE_WINDOW_MS
        val shortChip = formatShortCriticalText(remainingMs)
        val (progressUnits, maxUnits) = computeProgressUnits(totalDurationMs, remainingMs)
        val titleText = if (inFadeWindow) "Fading out audio..." else "Sleep Timer · $shortChip left"
        val subtitleText = trackTitle?.takeIf { it.isNotBlank() }?.let {
            if (inFadeWindow) "15s gentle fade · $it" else "Playing $it"
        } ?: if (inFadeWindow) "15-second gradual volume fade-out" else "Music Gallery will pause automatically"

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }

        builder
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentTitle(titleText)
            .setContentText(subtitleText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(endTimeMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (Build.VERSION.SDK_INT >= 36) {
            applyProgressStyleAndPromotion(
                builder = builder,
                totalDurationMs = totalDurationMs,
                progressUnits = progressUnits,
                maxUnits = maxUnits,
                shortChip = shortChip
            )
        } else {
            builder.setProgress(maxUnits, progressUnits, false)
        }

        runCatching {
            nm.notify(NOTIFICATION_ID, builder.build())
        }
    }

    fun cancel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.cancel(NOTIFICATION_ID) }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Sleep Timer Live Update",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Live countdown chip and lock-screen progress for the Sleep Timer"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun applyProgressStyleAndPromotion(
        builder: Notification.Builder,
        totalDurationMs: Long,
        progressUnits: Int,
        maxUnits: Int,
        shortChip: String
    ) {
        // Compute main playback segment + distinct amber 15-second fade-out segment
        val fadeUnits = ((FADE_WINDOW_MS.toDouble() / totalDurationMs.coerceAtLeast(FADE_WINDOW_MS).toDouble()) * maxUnits)
            .toInt()
            .coerceIn(25, maxUnits / 2)
        val mainUnits = (maxUnits - fadeUnits).coerceAtLeast(1)

        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                val style = Notification.ProgressStyle()
                    .setStyledByProgress(true)
                    .setProgress(progressUnits)
                    .setProgressSegments(
                        listOf(
                            Notification.ProgressStyle.Segment(mainUnits)
                                .setColor(Color.parseColor("#3781FC")),
                            Notification.ProgressStyle.Segment(fadeUnits)
                                .setColor(Color.parseColor("#FF9F1C"))
                        )
                    )
                builder.setStyle(style)
            }

            // Set short critical text (<= 7 chars) for the 96dp status bar Live Update chip
            runCatching {
                val m = builder.javaClass.getMethod("setShortCriticalText", CharSequence::class.java)
                m.invoke(builder, shortChip.take(6))
            }

            // Handle API 36.0 vs API 36.1+ (BAKLAVA_1) / 37 promotion request split
            val invokedDirect = runCatching {
                val m = builder.javaClass.getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                m.invoke(builder, true)
                true
            }.getOrDefault(false)

            if (!invokedDirect) {
                val extras = android.os.Bundle().apply {
                    putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
                }
                builder.addExtras(extras)
            }
        }
    }
}
