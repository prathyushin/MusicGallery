package com.prathyushin.musicgallery.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import java.util.concurrent.TimeUnit

/**
 * Delivers real Android system notifications whenever a new update or announcement
 * (such as the Pre-Christmas launch notice) is published in version.json.
 */
object UpdateNotificationManager {
    const val CHANNEL_ID = "music_gallery_updates"
    private const val CHANNEL_NAME = "App Updates & Announcements"
    private const val NOTIFICATION_ID = 6201
    private const val PREFS_NAME = "music_gallery_update_notifs"
    private const val KEY_LAST_FINGERPRINT = "last_notified_fingerprint"
    private const val WORK_NAME = "music_gallery_periodic_update_check"

    fun formatPersonalizedTitle(userName: String, rawTitle: String): String {
        val cleanName = userName.trim()
        return if (cleanName.isNotEmpty()) "Hey $cleanName — $rawTitle" else rawTitle
    }

    fun announcementFingerprint(prompt: UpdatePromptState): String {
        return "${prompt.latestVersionCode}:${prompt.title.hashCode()}:${prompt.message.hashCode()}"
    }

    fun shouldNotify(context: Context, prompt: UpdatePromptState): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val last = prefs.getString(KEY_LAST_FINGERPRINT, null)
        return last != announcementFingerprint(prompt)
    }

    fun markNotified(context: Context, prompt: UpdatePromptState) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_FINGERPRINT, announcementFingerprint(prompt))
            .apply()
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Release announcements and update notices for Music Gallery"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Posts a system notification if notifications are enabled and this specific announcement
     * hasn't already been delivered to the user. Returns true if a notification was posted.
     */
    fun postIfNew(context: Context, prompt: UpdatePromptState): Boolean {
        if (!shouldNotify(context, prompt)) return false
        if (!MusicGalleryNotificationCenter.canDeliver(context, NotificationCategory.APP_UPDATES)) return false
        val appContext = context.applicationContext
        val ledger = NotificationEventLedger { MusicGalleryDatabase(appContext).writableDatabase }
        val prefs = MusicGalleryNotificationCenter.loadPreferences(appContext)
        val nowMs = System.currentTimeMillis()
        val candidateKey = "app_update:${prompt.latestVersionCode}:${prompt.title.hashCode()}"
        val reservation = ledger.tryReserve(
            candidateKey = candidateKey,
            category = NotificationCategory.APP_UPDATES,
            prefs = prefs,
            nowMs = nowMs,
            scoreBand = "HIGH",
            actionKind = "app_update"
        )
        if (reservation !is ReservationOutcome.Reserved) {
            return false
        }
        ensureChannel(context)

        val launchIntent = if (InputSanitizer.isAllowedUpdateDownloadUrl(prompt.downloadUrl)) {
            Intent(Intent.ACTION_VIEW, Uri.parse(prompt.downloadUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentTitle(formatPersonalizedTitle(SessionStore(context).getUserName(), prompt.title))
            .setContentText(prompt.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(prompt.message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(reservation.notificationId, notification)
            ledger.markPosted(reservation.eventId, System.currentTimeMillis())
            MusicGalleryNotificationCenter.recordDelivery(context, NotificationCategory.APP_UPDATES)
            markNotified(context, prompt)
            true
        }.onFailure {
            runCatching { ledger.markFailed(reservation.eventId, System.currentTimeMillis()) }
        }.getOrDefault(false)
    }

    fun cancelBackgroundChecks(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
            NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
        }
    }

    fun scheduleBackgroundChecks(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prompt = runCatching {
            AppUpdateChecker.checkForUpdate(AppVersion.VERSION_CODE)
        }.getOrNull()
        if (prompt != null) {
            UpdateNotificationManager.postIfNew(applicationContext, prompt)
        }
        return Result.success()
    }
}
