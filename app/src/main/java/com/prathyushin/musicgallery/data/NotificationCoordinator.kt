package com.prathyushin.musicgallery.data

import android.content.Context
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class PlaybackActivityState {
    PLAYING,
    RECENTLY_PLAYED,
    STOPPED,
    UNAVAILABLE_OR_STALE
}

/**
 * Lightweight, process-local signal updated by `MusicPlaybackService.onIsPlayingChanged`
 * so proactive notifications can reliably detect active playback without redesigning Media3.
 */
object ActivePlaybackSignal {
    private val playing = AtomicBoolean(false)
    private val transitioning = AtomicBoolean(false)
    private val backendPlayingStates = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val lastUpdatedAtMs = AtomicLong(0L)
    private const val STALE_PLAYING_SIGNAL_MS = 4L * 3600L * 1000L

    fun update(isPlaying: Boolean, nowMs: Long = System.currentTimeMillis()) {
        updateForBackend("media3", isPlaying, nowMs)
    }

    fun updateForBackend(
        backendId: String,
        isPlaying: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val key = backendId.trim().lowercase().ifBlank { "media3" }
        backendPlayingStates[key] = isPlaying
        val anyPlaying = backendPlayingStates.values.any { it } || transitioning.get()
        playing.set(anyPlaying)
        lastUpdatedAtMs.set(nowMs)
    }

    fun setTransitioning(inTransition: Boolean, nowMs: Long = System.currentTimeMillis()) {
        transitioning.set(inTransition)
        val anyPlaying = backendPlayingStates.values.any { it } || inTransition
        playing.set(anyPlaying)
        lastUpdatedAtMs.set(nowMs)
    }

    fun isActivelyPlaying(): Boolean = playing.get()
    fun lastUpdatedAtMs(): Long = lastUpdatedAtMs.get()

    internal fun resetForTesting() {
        backendPlayingStates.clear()
        transitioning.set(false)
        playing.set(false)
        lastUpdatedAtMs.set(0L)
    }

    fun evaluateState(
        nowMs: Long,
        lastActivePlayAtMs: Long,
        recentPlaySuppressMs: Long = ListeningNotificationPlanner.RECENT_PLAY_SUPPRESS_MS
    ): PlaybackActivityState {
        // Guard against corrupted/future clock state — fail safely and send nothing
        if (lastActivePlayAtMs > nowMs + 60_000L) {
            return PlaybackActivityState.UNAVAILABLE_OR_STALE
        }
        if (playing.get()) {
            val updatedAt = lastUpdatedAtMs.get()
            if (updatedAt <= 0L || (nowMs - updatedAt) > STALE_PLAYING_SIGNAL_MS || updatedAt > nowMs + 60_000L) {
                return PlaybackActivityState.UNAVAILABLE_OR_STALE
            }
            return PlaybackActivityState.PLAYING
        }
        if (lastActivePlayAtMs > 0L && (nowMs - lastActivePlayAtMs) in 0L until recentPlaySuppressMs) {
            return PlaybackActivityState.RECENTLY_PLAYED
        }
        return PlaybackActivityState.STOPPED
    }
}

fun interface PlaybackStateGate {
    fun evaluate(nowMs: Long): PlaybackActivityState
}

/**
 * Typed deep-link action payloads so every notification action maps unambiguously
 * to a real, validated in-app destination.
 */
sealed class NotificationActionPayload(
    val actionKind: String,
    val legacyDeepLinkAction: String,
    val targetId: String = ""
) {
    data class OpenTrack(val trackKey: String) : NotificationActionPayload(
        actionKind = KIND_OPEN_TRACK,
        legacyDeepLinkAction = MusicGalleryNotificationCenter.ACTION_RESUME_LAST,
        targetId = trackKey
    )

    data class OpenWeeklyRecap(val weekStartMs: Long) : NotificationActionPayload(
        actionKind = KIND_OPEN_WEEKLY_RECAP,
        legacyDeepLinkAction = MusicGalleryNotificationCenter.ACTION_OPEN_STATS,
        targetId = weekStartMs.toString()
    )

    data class OpenMix(val mixId: String) : NotificationActionPayload(
        actionKind = KIND_OPEN_MIX,
        legacyDeepLinkAction = MusicGalleryNotificationCenter.ACTION_PLAY_DAYLIST,
        targetId = mixId
    )

    data object OpenExplore : NotificationActionPayload(
        actionKind = KIND_OPEN_EXPLORE,
        legacyDeepLinkAction = MusicGalleryNotificationCenter.ACTION_OPEN_EXPLORE,
        targetId = ""
    )

    companion object {
        const val KIND_OPEN_TRACK = "OPEN_TRACK"
        const val KIND_OPEN_WEEKLY_RECAP = "OPEN_WEEKLY_RECAP"
        const val KIND_OPEN_MIX = "OPEN_MIX"
        const val KIND_OPEN_EXPLORE = "OPEN_EXPLORE"

        fun fromExtras(actionKind: String?, targetId: String?): NotificationActionPayload? {
            return when (actionKind) {
                KIND_OPEN_TRACK -> targetId?.takeIf { it.isNotBlank() }?.let { OpenTrack(it) }
                KIND_OPEN_WEEKLY_RECAP -> OpenWeeklyRecap(targetId?.toLongOrNull() ?: 0L)
                KIND_OPEN_MIX -> OpenMix(targetId.orEmpty())
                KIND_OPEN_EXPLORE -> OpenExplore
                else -> null
            }
        }
    }
}

data class ProactiveNotificationCandidate(
    val candidateKey: String,
    val category: NotificationCategory,
    val title: String,
    val message: String,
    val actionLabel: String,
    val actionPayload: NotificationActionPayload,
    val confidenceScore: Float = 0.85f,
    val scoreBand: String = "HIGH",
    val hasPlayableDestination: Boolean = true
)

sealed class NotificationDeliveryResult {
    data class Sent(
        val eventId: Long,
        val notificationId: Int,
        val candidateKey: String
    ) : NotificationDeliveryResult()

    data class NoSend(
        val reason: NotificationBlockReason
    ) : NotificationDeliveryResult()
}

fun interface NotificationDeliveryAdapter {
    fun post(candidate: ProactiveNotificationCandidate, eventId: Long, notificationId: Int): Boolean
}

/**
 * Single proactive notification send boundary for Music Gallery.
 *
 * Enforces opt-in, permission, reliable playback-state gating, confidence threshold,
 * reservation-based SQLite budget/cooldown enforcement, and post-delivery ledger recording.
 * No proactive notification may bypass this coordinator.
 */
class NotificationCoordinator(
    private val ledger: NotificationEventLedger,
    private val preferencesProvider: () -> NotificationPreferences,
    private val permissionGate: () -> Boolean,
    private val playbackStateGate: PlaybackStateGate,
    private val deliveryAdapter: NotificationDeliveryAdapter
) {
    fun evaluateAndDeliver(
        candidate: ProactiveNotificationCandidate?,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): NotificationDeliveryResult {
        if (candidate == null || candidate.candidateKey.isBlank() || !candidate.hasPlayableDestination) {
            return NotificationDeliveryResult.NoSend(NotificationBlockReason.NO_CANDIDATE)
        }
        if (candidate.confidenceScore < MIN_NOTIFICATION_SCORE) {
            return NotificationDeliveryResult.NoSend(NotificationBlockReason.LOW_CONFIDENCE)
        }

        val prefs = preferencesProvider()
        if (candidate.category.countsTowardGlobalProactiveBudget) {
            if (!prefs.smartSuggestionsEnabled) {
                return NotificationDeliveryResult.NoSend(NotificationBlockReason.OPTED_OUT)
            }
            if (prefs.isPaused(nowMs)) {
                return NotificationDeliveryResult.NoSend(NotificationBlockReason.PAUSED)
            }
        }

        if (!permissionGate()) {
            return NotificationDeliveryResult.NoSend(NotificationBlockReason.PERMISSION_MISSING)
        }

        when (playbackStateGate.evaluate(nowMs)) {
            PlaybackActivityState.PLAYING -> {
                return NotificationDeliveryResult.NoSend(NotificationBlockReason.ACTIVE_PLAYBACK)
            }
            PlaybackActivityState.RECENTLY_PLAYED -> {
                return NotificationDeliveryResult.NoSend(NotificationBlockReason.RECENT_LISTENING)
            }
            PlaybackActivityState.UNAVAILABLE_OR_STALE -> {
                return NotificationDeliveryResult.NoSend(NotificationBlockReason.PLAYBACK_STATE_UNCERTAIN)
            }
            PlaybackActivityState.STOPPED -> Unit
        }

        val reservation = ledger.tryReserve(
            candidateKey = candidate.candidateKey,
            category = candidate.category,
            prefs = prefs,
            nowMs = nowMs,
            timeZone = timeZone,
            scoreBand = candidate.scoreBand,
            actionKind = candidate.actionPayload.actionKind
        )

        val reserved = when (reservation) {
            is ReservationOutcome.Blocked -> return NotificationDeliveryResult.NoSend(reservation.reason)
            is ReservationOutcome.Reserved -> reservation
        }

        val posted = runCatching {
            deliveryAdapter.post(candidate, reserved.eventId, reserved.notificationId)
        }.getOrDefault(false)

        if (!posted) {
            ledger.markFailed(reserved.eventId, nowMs)
            return NotificationDeliveryResult.NoSend(NotificationBlockReason.POST_FAILED)
        }

        ledger.markPosted(reserved.eventId, nowMs)
        return NotificationDeliveryResult.Sent(
            eventId = reserved.eventId,
            notificationId = reserved.notificationId,
            candidateKey = candidate.candidateKey
        )
    }

    companion object {
        const val MIN_NOTIFICATION_SCORE = 0.78f

        fun createDefault(context: Context): NotificationCoordinator {
            val appContext = context.applicationContext
            val db = MusicGalleryDatabase(appContext)
            val store = SessionStore(appContext)
            val ledger = NotificationEventLedger { db.writableDatabase }
            return NotificationCoordinator(
                ledger = ledger,
                preferencesProvider = {
                    val base = MusicGalleryNotificationCenter.loadPreferences(appContext)
                    base.copy(
                        smartSuggestionsEnabled = store.isSmartRemindersEnabled(),
                        weeklyProactiveBudget = store.getSmartSuggestionsWeeklyBudget(),
                        pausedUntilMs = store.getSmartSuggestionsPausedUntilMs()
                    )
                },
                permissionGate = { MusicGalleryNotificationCenter.hasNotificationPermission(appContext) },
                playbackStateGate = PlaybackStateGate { nowMs ->
                    ActivePlaybackSignal.evaluateState(
                        nowMs = nowMs,
                        lastActivePlayAtMs = store.getLastActivePlayAtMs()
                    )
                },
                deliveryAdapter = NotificationDeliveryAdapter { candidate, eventId, notificationId ->
                    MusicGalleryNotificationCenter.deliverReservedProactiveNotification(
                        context = appContext,
                        candidate = candidate,
                        eventId = eventId,
                        notificationId = notificationId
                    )
                }
            )
        }
    }
}
