package com.prathyushin.musicgallery.data

import android.content.Context
import android.content.Intent
import org.robolectric.RuntimeEnvironment
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationIntelligenceP0Test {

    private lateinit var context: Context
    private lateinit var db: MusicGalleryDatabase
    private lateinit var ledger: NotificationEventLedger

    private val utc = TimeZone.getTimeZone("UTC")
    private val dayMs = 24L * 3600L * 1000L

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("music_gallery_session", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("music_gallery_notification_center", Context.MODE_PRIVATE).edit().clear().commit()
        context.deleteDatabase("musicgallery.db")
        db = MusicGalleryDatabase(context)
        ledger = NotificationEventLedger { db.writableDatabase }
        ActivePlaybackSignal.resetForTesting()
    }

    @After
    fun tearDown() {
        ActivePlaybackSignal.resetForTesting()
        runCatching { db.close() }
    }

    private fun middayUtc(dayOffset: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 10 + dayOffset, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun makeCandidate(
        key: String,
        category: NotificationCategory = NotificationCategory.REDISCOVERY,
        score: Float = 0.88f,
        playable: Boolean = true
    ): ProactiveNotificationCandidate = ProactiveNotificationCandidate(
        candidateKey = key,
        category = category,
        title = "A favourite, back in rotation",
        message = "A track you saved is ready to revisit.",
        actionLabel = "Play",
        actionPayload = NotificationActionPayload.OpenTrack(key),
        confidenceScore = score,
        hasPlayableDestination = playable
    )

    private fun enabledPrefs(weeklyBudget: Int = 2): NotificationPreferences = NotificationPreferences(
        smartSuggestionsEnabled = true,
        rediscoveryEnabled = true,
        newMusicEnabled = true,
        recommendationsEnabled = true,
        listeningInsightsEnabled = true,
        weatherSuggestionsEnabled = false,
        quietHoursEnabled = true,
        quietStartHour = 22,
        quietEndHour = 8,
        weeklyProactiveBudget = weeklyBudget
    )

    // --- Refinement 1: Exact, Atomic, Idempotent Legacy Preference Migration ---

    @Test
    fun migration_newInstallDefaultsOffAndNotExplicit() {
        val store = SessionStore(context)
        assertFalse(store.isSmartRemindersEnabled())
        assertFalse(store.hasExplicitSmartRemindersChoice())
    }

    @Test
    fun migration_legacyAbsentKeyMigratesToOffAndIsIdempotent() {
        val rawPrefs = context.getSharedPreferences("music_gallery_session", Context.MODE_PRIVATE)
        // Simulate legacy install that stored user name but never explicitly toggled smart reminders
        rawPrefs.edit().putString("profile_user_name", "Prathyush").commit()

        val store = SessionStore(context)
        assertFalse(store.isSmartRemindersEnabled())
        assertFalse(store.hasExplicitSmartRemindersChoice())

        // Re-running migration after user later turns it ON must never reset choice
        store.setSmartRemindersEnabled(true)
        store.ensureNotificationPrefsMigrated()
        assertTrue(store.isSmartRemindersEnabled())
        assertTrue(store.hasExplicitSmartRemindersChoice())
    }

    @Test
    fun migration_legacyExplicitTruePreservedOnUpgrade() {
        val rawPrefs = context.getSharedPreferences("music_gallery_session", Context.MODE_PRIVATE)
        rawPrefs.edit().putBoolean("core_loop_smart_reminders_enabled", true).commit()

        val store = SessionStore(context)
        assertTrue(store.isSmartRemindersEnabled())
        assertTrue(store.hasExplicitSmartRemindersChoice())
    }

    @Test
    fun migration_legacyExplicitFalsePreservedOnUpgrade() {
        val rawPrefs = context.getSharedPreferences("music_gallery_session", Context.MODE_PRIVATE)
        rawPrefs.edit().putBoolean("core_loop_smart_reminders_enabled", false).commit()

        val store = SessionStore(context)
        assertFalse(store.isSmartRemindersEnabled())
        assertTrue(store.hasExplicitSmartRemindersChoice())
    }

    // --- Refinement 2 & 3: Global Budget Across Categories, Spacing, Reservation, Open/Dismiss ---

    @Test
    fun globalBudget_enforcesTwoPerSevenDaysAcrossDifferentCategoriesEvenAfterOpenedOrDismissed() {
        val coordinator = NotificationCoordinator(
            ledger = ledger,
            preferencesProvider = { enabledPrefs(weeklyBudget = 2) },
            permissionGate = { true },
            playbackStateGate = { PlaybackActivityState.STOPPED },
            deliveryAdapter = { _, _, _ -> true }
        )

        // Send 1: Rediscovery on Day 0
        val r1 = coordinator.evaluateAndDeliver(
            makeCandidate("track:1", NotificationCategory.REDISCOVERY),
            nowMs = middayUtc(0),
            timeZone = utc
        )
        assertTrue(r1 is NotificationDeliveryResult.Sent)
        val e1 = (r1 as NotificationDeliveryResult.Sent).eventId

        // Mark OPENED — must STILL count against the global 2/7 budget!
        ledger.recordStateTransition(e1, NotificationEventState.OPENED, middayUtc(0) + 60_000L)
        val stored1 = ledger.getEvent(e1)
        assertNotNull(stored1)
        assertEquals(NotificationEventState.OPENED, stored1!!.state)
        assertTrue(stored1.postedAtMs > 0L)

        // Send 2: Weekly Recap on Day 2 (different category) -> allowed
        val r2 = coordinator.evaluateAndDeliver(
            makeCandidate("recap:w50", NotificationCategory.LISTENING_INSIGHTS),
            nowMs = middayUtc(2),
            timeZone = utc
        )
        assertTrue(r2 is NotificationDeliveryResult.Sent)
        val e2 = (r2 as NotificationDeliveryResult.Sent).eventId
        // Mark DISMISSED — must STILL count against the global 2/7 budget!
        ledger.recordStateTransition(e2, NotificationEventState.DISMISSED, middayUtc(2) + 60_000L)

        // Send 3: New Music on Day 4 (3rd distinct category in same 7-day window) -> BLOCKED by global cap
        val r3 = coordinator.evaluateAndDeliver(
            makeCandidate("new:3", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(4),
            timeZone = utc
        )
        assertEquals(NotificationDeliveryResult.NoSend(NotificationBlockReason.GLOBAL_BUDGET_REACHED), r3)

        // Day 8 (past Day 0's 7-day rolling window) -> allowed again!
        val r4 = coordinator.evaluateAndDeliver(
            makeCandidate("new:4", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(8),
            timeZone = utc
        )
        assertTrue(r4 is NotificationDeliveryResult.Sent)
    }

    @Test
    fun globalBudget_hardCeilingClampsAtThreePerSevenDaysAndSpacingEnforces24h() {
        val coordinator = NotificationCoordinator(
            ledger = ledger,
            preferencesProvider = { enabledPrefs(weeklyBudget = 99) }, // clamped to hard ceiling 3
            permissionGate = { true },
            playbackStateGate = { PlaybackActivityState.STOPPED },
            deliveryAdapter = { _, _, _ -> true }
        )

        assertTrue(
            coordinator.evaluateAndDeliver(
                makeCandidate("a", NotificationCategory.REDISCOVERY),
                nowMs = middayUtc(0),
                timeZone = utc
            ) is NotificationDeliveryResult.Sent
        )

        // 4 hours later (18:00 UTC, same local day, outside quiet hours) -> blocked by DAILY_SPACING
        val sameDay = coordinator.evaluateAndDeliver(
            makeCandidate("b", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(0) + 4L * 3600L * 1000L,
            timeZone = utc
        )
        assertEquals(NotificationDeliveryResult.NoSend(NotificationBlockReason.DAILY_SPACING), sameDay)

        // 20 hours later (10:00 UTC next morning: new local day, outside quiet hours, still < 24h) -> blocked by DAILY_SPACING
        val under24h = coordinator.evaluateAndDeliver(
            makeCandidate("b", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(0) + 20L * 3600L * 1000L,
            timeZone = utc
        )
        assertEquals(NotificationDeliveryResult.NoSend(NotificationBlockReason.DAILY_SPACING), under24h)

        // Day 2 & Day 4 -> allowed (2nd and 3rd sends)
        assertTrue(
            coordinator.evaluateAndDeliver(
                makeCandidate("b", NotificationCategory.NEW_MUSIC),
                nowMs = middayUtc(2),
                timeZone = utc
            ) is NotificationDeliveryResult.Sent
        )
        assertTrue(
            coordinator.evaluateAndDeliver(
                makeCandidate("c", NotificationCategory.LISTENING_INSIGHTS),
                nowMs = middayUtc(4),
                timeZone = utc
            ) is NotificationDeliveryResult.Sent
        )

        // 4th send on Day 6 -> blocked by hard ceiling of 3/7
        val fourth = coordinator.evaluateAndDeliver(
            makeCandidate("d", NotificationCategory.RECOMMENDATIONS),
            nowMs = middayUtc(6),
            timeZone = utc
        )
        assertEquals(NotificationDeliveryResult.NoSend(NotificationBlockReason.GLOBAL_BUDGET_REACHED), fourth)
    }

    @Test
    fun failedPostDoesNotConsumeBudgetAndConcurrentTriggersCannotDoubleSend() {
        var shouldFailPost = true
        val postAttempts = AtomicInteger(0)
        val coordinator = NotificationCoordinator(
            ledger = ledger,
            preferencesProvider = { enabledPrefs(weeklyBudget = 2) },
            permissionGate = { true },
            playbackStateGate = { PlaybackActivityState.STOPPED },
            deliveryAdapter = { _, _, _ ->
                postAttempts.incrementAndGet()
                !shouldFailPost
            }
        )

        val t0 = middayUtc(0)
        val failed = coordinator.evaluateAndDeliver(
            makeCandidate("track:retry", NotificationCategory.REDISCOVERY),
            nowMs = t0,
            timeZone = utc
        )
        assertEquals(NotificationDeliveryResult.NoSend(NotificationBlockReason.POST_FAILED), failed)
        assertEquals(0, ledger.countDeliveredGlobalProactive(t0))

        // Now allow post — two concurrent triggers race for the same day's single slot
        shouldFailPost = false
        val pool = Executors.newFixedThreadPool(2)
        try {
            val f1 = pool.submit(Callable {
                coordinator.evaluateAndDeliver(
                    makeCandidate("track:race1", NotificationCategory.REDISCOVERY),
                    nowMs = t0 + 1000L,
                    timeZone = utc
                )
            })
            val f2 = pool.submit(Callable {
                coordinator.evaluateAndDeliver(
                    makeCandidate("track:race2", NotificationCategory.NEW_MUSIC),
                    nowMs = t0 + 1000L,
                    timeZone = utc
                )
            })
            val results = listOf(f1.get(), f2.get())
            assertEquals(1, results.count { it is NotificationDeliveryResult.Sent })
            assertEquals(1, results.count { it is NotificationDeliveryResult.NoSend })
            assertEquals(1, ledger.countDeliveredGlobalProactive(t0 + 2000L))
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun explicitNotInterestedTriggersCandidateCooldownAndCategoryPause() {
        val coordinator = NotificationCoordinator(
            ledger = ledger,
            preferencesProvider = { enabledPrefs(weeklyBudget = 3) },
            permissionGate = { true },
            playbackStateGate = { PlaybackActivityState.STOPPED },
            deliveryAdapter = { _, _, _ -> true }
        )

        val r1 = coordinator.evaluateAndDeliver(
            makeCandidate("nm:1", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(0),
            timeZone = utc
        ) as NotificationDeliveryResult.Sent
        ledger.recordStateTransition(r1.eventId, NotificationEventState.NOT_INTERESTED, middayUtc(0) + 5_000L)

        // Same candidate 10 days later (past normal 7d cooldown, inside 30d negative cooldown) -> blocked
        val sameLater = coordinator.evaluateAndDeliver(
            makeCandidate("nm:1", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(10),
            timeZone = utc
        )
        assertEquals(NotificationDeliveryResult.NoSend(NotificationBlockReason.CANDIDATE_COOLDOWN), sameLater)

        // Second negative feedback in NEW_MUSIC on Day 2 -> pauses NEW_MUSIC for 7 days
        val r2 = coordinator.evaluateAndDeliver(
            makeCandidate("nm:2", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(2),
            timeZone = utc
        ) as NotificationDeliveryResult.Sent
        ledger.recordStateTransition(r2.eventId, NotificationEventState.NOT_INTERESTED, middayUtc(2) + 5_000L)

        val paused = coordinator.evaluateAndDeliver(
            makeCandidate("nm:3", NotificationCategory.NEW_MUSIC),
            nowMs = middayUtc(4),
            timeZone = utc
        )
        assertEquals(NotificationDeliveryResult.NoSend(NotificationBlockReason.CATEGORY_PAUSED), paused)

        // Different category (REDISCOVERY) is NOT paused by NEW_MUSIC feedback
        val otherCategory = coordinator.evaluateAndDeliver(
            makeCandidate("rediscover:1", NotificationCategory.REDISCOVERY),
            nowMs = middayUtc(4),
            timeZone = utc
        )
        assertTrue(otherCategory is NotificationDeliveryResult.Sent)
    }

    // --- Refinement 5: Playback-State Gate & Fail-Safe Uncertain State ---

    @Test
    fun playbackStateGate_blocksActiveRecentAndUncertainStatesSafely() {
        val t0 = middayUtc(0)

        fun runWithState(state: PlaybackActivityState): NotificationDeliveryResult {
            val coord = NotificationCoordinator(
                ledger = ledger,
                preferencesProvider = { enabledPrefs() },
                permissionGate = { true },
                playbackStateGate = { state },
                deliveryAdapter = { _, _, _ -> true }
            )
            return coord.evaluateAndDeliver(makeCandidate("p:$state"), nowMs = t0, timeZone = utc)
        }

        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.ACTIVE_PLAYBACK),
            runWithState(PlaybackActivityState.PLAYING)
        )
        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.RECENT_LISTENING),
            runWithState(PlaybackActivityState.RECENTLY_PLAYED)
        )
        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.PLAYBACK_STATE_UNCERTAIN),
            runWithState(PlaybackActivityState.UNAVAILABLE_OR_STALE)
        )
        assertTrue(runWithState(PlaybackActivityState.STOPPED) is NotificationDeliveryResult.Sent)

        // ActivePlaybackSignal fails safely when playing flag is stale (> 4h old)
        ActivePlaybackSignal.update(isPlaying = true, nowMs = t0 - 5L * 3600L * 1000L)
        assertEquals(
            PlaybackActivityState.UNAVAILABLE_OR_STALE,
            ActivePlaybackSignal.evaluateState(nowMs = t0, lastActivePlayAtMs = 0L)
        )
    }

    // --- Refinement 4 & Security/Boundary Gates ---

    @Test
    fun optOutPermissionNoCandidateLowConfidenceAndTimeChangeReceiverNeverSend() {
        val t0 = middayUtc(0)
        val baseCoord = NotificationCoordinator(
            ledger = ledger,
            preferencesProvider = { enabledPrefs() },
            permissionGate = { true },
            playbackStateGate = { PlaybackActivityState.STOPPED },
            deliveryAdapter = { _, _, _ -> true }
        )

        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.NO_CANDIDATE),
            baseCoord.evaluateAndDeliver(null, nowMs = t0, timeZone = utc)
        )
        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.NO_CANDIDATE),
            baseCoord.evaluateAndDeliver(makeCandidate("unplayable", playable = false), nowMs = t0, timeZone = utc)
        )
        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.LOW_CONFIDENCE),
            baseCoord.evaluateAndDeliver(makeCandidate("weak", score = 0.60f), nowMs = t0, timeZone = utc)
        )

        val optedOutCoord = NotificationCoordinator(
            ledger = ledger,
            preferencesProvider = { enabledPrefs().copy(smartSuggestionsEnabled = false) },
            permissionGate = { true },
            playbackStateGate = { PlaybackActivityState.STOPPED },
            deliveryAdapter = { _, _, _ -> true }
        )
        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.OPTED_OUT),
            optedOutCoord.evaluateAndDeliver(makeCandidate("c1"), nowMs = t0, timeZone = utc)
        )

        val noPermCoord = NotificationCoordinator(
            ledger = ledger,
            preferencesProvider = { enabledPrefs() },
            permissionGate = { false },
            playbackStateGate = { PlaybackActivityState.STOPPED },
            deliveryAdapter = { _, _, _ -> true }
        )
        assertEquals(
            NotificationDeliveryResult.NoSend(NotificationBlockReason.PERMISSION_MISSING),
            noPermCoord.evaluateAndDeliver(makeCandidate("c2"), nowMs = t0, timeZone = utc)
        )

        // TIME_CHANGED and TIMEZONE_CHANGED must only reschedule and never write to the ledger
        val receiver = ListeningReminderReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))
        receiver.onReceive(context, Intent(Intent.ACTION_TIMEZONE_CHANGED))
        assertEquals(0, ledger.countDeliveredGlobalProactive(System.currentTimeMillis()))

        // Media3 playback channel remains isolated from smart suggestion & category channels
        assertNotEquals(
            MusicPlaybackService.CHANNEL_ID,
            MusicGalleryNotificationCenter.CHANNEL_SMART_SUGGESTIONS_ID
        )
        assertFalse(NotificationCategory.APP_UPDATES.countsTowardGlobalProactiveBudget)
        assertFalse(NotificationCategory.DOWNLOADS.countsTowardGlobalProactiveBudget)
    }
}
