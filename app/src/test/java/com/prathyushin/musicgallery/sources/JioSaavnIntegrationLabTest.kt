package com.prathyushin.musicgallery.sources

import android.content.Context
import com.prathyushin.musicgallery.data.DownloadSecurityGuard
import com.prathyushin.musicgallery.data.NotificationPolicyEngine
import com.prathyushin.musicgallery.data.sources.JioSaavnAuthStatus
import com.prathyushin.musicgallery.data.sources.JioSaavnAuthorizationGrant
import com.prathyushin.musicgallery.data.sources.JioSaavnNetworkException
import com.prathyushin.musicgallery.data.sources.JioSaavnPartnerApiClient
import com.prathyushin.musicgallery.data.sources.JioSaavnPermissionScope
import com.prathyushin.musicgallery.data.sources.JioSaavnPlaybackMode
import com.prathyushin.musicgallery.data.sources.JioSaavnPlaylistDto
import com.prathyushin.musicgallery.data.sources.JioSaavnSourceAdapter
import com.prathyushin.musicgallery.data.sources.JioSaavnTrackDto
import com.prathyushin.musicgallery.data.sources.JioSaavnUnauthorizedException
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.data.sources.ResolvedStream
import com.prathyushin.musicgallery.model.SourceCapability
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.playback.PlaybackCapabilities
import com.prathyushin.musicgallery.playback.PlaybackRoute
import com.prathyushin.musicgallery.playback.QueueOrigin
import com.prathyushin.musicgallery.playback.UnifiedPlaybackCoordinator
import com.prathyushin.musicgallery.playback.UnifiedPlaybackState
import com.prathyushin.musicgallery.playback.UnifiedQueueRepository
import com.prathyushin.musicgallery.recommendation.ondevice.ListeningEventCollector
import com.prathyushin.musicgallery.recommendation.policy.RecommendationPolicy
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JioSaavnIntegrationLabTest {

    private lateinit var context: Context

    private val sampleDto = JioSaavnTrackDto(
        remoteId = "js_99102",
        title = "Malare",
        artist = "Vijay Yesudas",
        artistId = "art_55",
        album = "Premam",
        albumId = "alb_77",
        durationMs = 315_000L,
        artworkUrl = "https://c.saavncdn.com/premam-500x500.jpg",
        canonicalWebUrl = "https://www.jiosaavn.com/song/malare/js_99102",
        year = 2015
    )

    private fun localTrack(id: Long, title: String) = Track(
        id = id,
        title = title,
        artist = "Local Artist",
        album = "Local Album",
        durationMs = 210_000L,
        contentUri = "content://media/external/audio/media/$id",
        filePath = "/storage/emulated/0/Music/$title.flac",
        source = TrackSource.LocalFile("content://media/external/audio/media/$id", "/storage/emulated/0/Music/$title.flac"),
        stableTrackKey = "local:$id"
    )

    private class FakeAuthorizedPartnerClient(
        private val tracks: List<JioSaavnTrackDto>,
        private val failWithNetwork: Boolean = false
    ) : JioSaavnPartnerApiClient {
        override suspend fun searchTracks(grant: JioSaavnAuthorizationGrant, query: String, limit: Int): List<JioSaavnTrackDto> {
            if (failWithNetwork) throw JioSaavnNetworkException("Simulated network outage")
            return tracks.take(limit)
        }

        override suspend fun browseCatalog(grant: JioSaavnAuthorizationGrant, category: String, limit: Int): List<JioSaavnTrackDto> {
            if (failWithNetwork) throw JioSaavnNetworkException("Simulated network outage")
            return tracks.take(limit)
        }

        override suspend fun fetchPlaylist(grant: JioSaavnAuthorizationGrant, playlistId: String): JioSaavnPlaylistDto {
            if (failWithNetwork) throw JioSaavnNetworkException("Simulated network outage")
            return JioSaavnPlaylistDto(playlistId = playlistId, title = "Malayalam Classics", tracks = tracks)
        }

        override suspend fun resolveAuthorizedStream(
            grant: JioSaavnAuthorizationGrant,
            remoteItemId: String,
            qualityTier: String
        ): ResolvedStream {
            if (failWithNetwork) throw JioSaavnNetworkException("Simulated network outage")
            return ResolvedStream(
                uri = "https://partner-cdn.jiosaavn.com/hls/$remoteItemId/master.m3u8",
                headers = mapOf("Authorization" to "Bearer ${grant.accessToken}"),
                isHls = true,
                customCacheKey = "jiosaavn:$remoteItemId:$qualityTier"
            )
        }
    }

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        JioSaavnSourceAdapter.clearAuthorization()
        JioSaavnSourceAdapter.clockMs = { 1_800_000_000_000L }
        UnifiedQueueRepository.resetForTesting()
        UnifiedQueueRepository.attachContext(context)
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    @After
    fun tearDown() {
        JioSaavnSourceAdapter.clearAuthorization()
        JioSaavnSourceAdapter.clockMs = { System.currentTimeMillis() }
        UnifiedQueueRepository.resetForTesting()
        UnifiedPlaybackCoordinator.resetForTesting()
    }

    // 1. Source adapter contract
    @Test
    fun sourceAdapterContract_registered_neverSupportsDownload_andDomainsRemainBlocked() {
        assertEquals("jiosaavn", JioSaavnSourceAdapter.sourceId)
        assertEquals("JioSaavn", JioSaavnSourceAdapter.displayName)
        assertNotNull(MusicSourceRegistry.get("jiosaavn"))
        assertFalse(JioSaavnSourceAdapter.supportsDownload())
        assertTrue(JioSaavnSourceAdapter.capabilities.isEmpty())
        assertTrue(DownloadSecurityGuard.validateMusicDownloadUrl("https://www.jiosaavn.com/song/test/123").isFailure)
        assertTrue(DownloadSecurityGuard.validateMusicDownloadUrl("https://saavn.com/stream/test.mp3").isFailure)
    }

    // 2. Metadata identity
    @Test
    fun metadataIdentity_canonicalStableKeyAndDeterministicTrackMapping() {
        val t1 = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)
        val t2 = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)

        assertEquals("open:jiosaavn:js_99102", t1.resolvedStableKey())
        assertEquals(t1.id, t2.id)
        assertTrue(t1.id < 0L)
        assertTrue(JioSaavnSourceAdapter.isJioSaavnTrack(t1))
        assertEquals("js_99102", JioSaavnSourceAdapter.extractRemoteId(t1))
        assertEquals("jiosaavn:js_99102", JioSaavnSourceAdapter.canonicalIdentity("js_99102").stableKey)
        assertEquals("Premam", t1.album)
        assertEquals("https://c.saavncdn.com/premam-500x500.jpg", t1.artworkUri)
    }

    // 3. Search failure and availability (unauthorized default -> external handoff, no fake playing)
    @Test
    fun unauthorizedSearch_failsExplicitly_andPlansExternalHandoffOnly() = runBlocking {
        val searchResult = JioSaavnSourceAdapter.search(context, "Malare")
        assertTrue(searchResult.isFailure)
        assertTrue(searchResult.exceptionOrNull() is JioSaavnUnauthorizedException)

        val availability = JioSaavnSourceAdapter.currentAvailability()
        assertEquals(JioSaavnAuthStatus.UNAUTHORIZED_EXTERNAL_ONLY, availability.status)
        assertFalse(availability.nativePlaybackPermitted)
        assertTrue(availability.externalHandoffAvailable)

        val track = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)
        val plan = JioSaavnSourceAdapter.planPlayback(context, track)
        assertEquals(JioSaavnPlaybackMode.EXTERNAL_HANDOFF, plan.mode)
        assertEquals(PlaybackRoute.EXTERNAL_APP, plan.route)
        assertNull(plan.resolvedStream)
        assertNotNull(plan.externalHandoffUrl)
        assertEquals(PlaybackCapabilities.EXTERNAL_HANDOFF_DEFAULT, plan.capabilities)
    }

    // 4. Queue insertion + persistence + process-recreation recovery
    @Test
    fun queueInsertion_persistsSerializableMetadata_andRecoversAfterProcessRecreation() {
        val jsTrack = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)
        val local = localTrack(101L, "Local Song")

        val gen = UnifiedQueueRepository.setQueue(
            tracks = listOf(jsTrack, local),
            activeIndex = 0,
            route = PlaybackRoute.MEDIA3_NATIVE
        )
        assertTrue(gen > 0L)
        assertEquals("open:jiosaavn:js_99102", UnifiedQueueRepository.state.value.currentTrack?.resolvedStableKey())

        // Simulate cold process restart by clearing in-memory state and restoring from SharedPreferences
        UnifiedQueueRepository.resetForTesting()
        UnifiedQueueRepository.attachContext(context)
        val restored = UnifiedQueueRepository.restorePersistedQueue(context)

        assertNotNull(restored)
        assertEquals(2, restored!!.entries.size)
        assertEquals("open:jiosaavn:js_99102", restored.entries[0].stableKey)
        assertEquals("Malare", restored.entries[0].track.title)
        assertEquals("Premam", restored.entries[0].track.album)
        assertTrue(JioSaavnSourceAdapter.isJioSaavnTrack(restored.entries[0].track))
    }

    // 5. Manual queue preservation across source changes
    @Test
    fun sourceSwitch_preservesUpcomingManualQueueEntries() {
        val l1 = localTrack(1L, "Local Seed")
        val manualLocal = localTrack(2L, "User Manual Pick")
        val jsSeed = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)

        UnifiedQueueRepository.setQueue(tracks = listOf(l1), activeIndex = 0, route = PlaybackRoute.MEDIA3_NATIVE)
        UnifiedQueueRepository.playNext(manualLocal)
        assertEquals(QueueOrigin.MANUAL, UnifiedQueueRepository.state.value.entries[1].origin)

        // Switch source to JioSaavn while preserving manual queue entries
        UnifiedQueueRepository.setQueuePreservingManual(
            tracks = listOf(jsSeed),
            activeIndex = 0,
            route = PlaybackRoute.MEDIA3_NATIVE
        )

        val entries = UnifiedQueueRepository.state.value.entries
        assertEquals(2, entries.size)
        assertEquals("open:jiosaavn:js_99102", entries[0].stableKey)
        assertEquals("local:2", entries[1].stableKey)
        assertEquals(QueueOrigin.MANUAL, entries[1].origin)
    }

    // 6. Source switching + queue-generation protection
    @Test
    fun sourceSwitching_bumpsGeneration_andRejectsStaleAsyncCallbacks() {
        val l1 = localTrack(10L, "Local A")
        val js1 = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)
        val staleCandidate = localTrack(99L, "Stale Candidate")

        val gen1 = UnifiedQueueRepository.setQueue(listOf(l1), 0, PlaybackRoute.MEDIA3_NATIVE)
        val gen2 = UnifiedQueueRepository.setQueuePreservingManual(listOf(js1), 0, PlaybackRoute.MEDIA3_NATIVE)

        assertTrue(gen2 > gen1)
        val appendedStale = UnifiedQueueRepository.appendRecommended(listOf(staleCandidate), expectedGeneration = gen1)
        assertTrue(appendedStale.isEmpty())
    }

    // 7. Background lifecycle capabilities
    @Test
    fun backgroundLifecycle_declaresHonestCapabilitiesBasedOnGrantedScope() {
        // Without BACKGROUND_PLAYBACK scope
        JioSaavnSourceAdapter.configureAuthorizedPartner(
            grant = JioSaavnAuthorizationGrant(
                partnerId = "partner_mg",
                accessToken = "tok_123",
                expiresAtEpochMs = 1_900_000_000_000L,
                grantedScopes = setOf(JioSaavnPermissionScope.STREAM_PLAYBACK)
            ),
            client = FakeAuthorizedPartnerClient(listOf(sampleDto))
        )
        val fgOnlyCaps = JioSaavnSourceAdapter.declaredPlaybackCapabilities()
        assertTrue(fgOnlyCaps.canSeek)
        assertFalse(fgOnlyCaps.canBackgroundPlay)
        assertFalse(fgOnlyCaps.canPublishSystemSession)

        // With explicit BACKGROUND_PLAYBACK scope
        JioSaavnSourceAdapter.configureAuthorizedPartner(
            grant = JioSaavnAuthorizationGrant(
                partnerId = "partner_mg",
                accessToken = "tok_123",
                expiresAtEpochMs = 1_900_000_000_000L,
                grantedScopes = setOf(
                    JioSaavnPermissionScope.STREAM_PLAYBACK,
                    JioSaavnPermissionScope.BACKGROUND_PLAYBACK
                )
            ),
            client = FakeAuthorizedPartnerClient(listOf(sampleDto))
        )
        val bgCaps = JioSaavnSourceAdapter.declaredPlaybackCapabilities()
        assertTrue(bgCaps.canBackgroundPlay)
        assertTrue(bgCaps.canPublishSystemSession)
    }

    // 8. Session synchronization (single authoritative MediaSession, honest external handoff controls)
    @Test
    fun sessionSynchronization_externalHandoffNeverAdvertisesUnsupportedControls() {
        val jsTrack = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)
        UnifiedQueueRepository.setQueue(listOf(jsTrack), 0, PlaybackRoute.EXTERNAL_APP)

        val snap = UnifiedPlaybackCoordinator.snapshot.value
        assertEquals(PlaybackRoute.EXTERNAL_APP, snap.activeRoute)
        assertEquals(UnifiedPlaybackState.PREPARING, snap.state)
        assertEquals(PlaybackCapabilities.EXTERNAL_HANDOFF_DEFAULT, snap.capabilities)
        assertFalse(snap.capabilities!!.canSeek)
        assertFalse(snap.capabilities!!.canBackgroundPlay)
        assertFalse(snap.capabilities!!.canPublishSystemSession)
    }

    // 9. Expired authorization
    @Test
    fun expiredAuthorization_autoDowngradesToExternalHandoff_withoutCorruptingOtherSources() = runBlocking {
        val expiredGrant = JioSaavnAuthorizationGrant(
            partnerId = "partner_mg",
            accessToken = "tok_expired",
            expiresAtEpochMs = 1_799_999_000_000L, // < clockMs (1_800_000_000_000L)
            grantedScopes = setOf(
                JioSaavnPermissionScope.CATALOG_SEARCH,
                JioSaavnPermissionScope.STREAM_PLAYBACK
            )
        )
        JioSaavnSourceAdapter.configureAuthorizedPartner(expiredGrant, FakeAuthorizedPartnerClient(listOf(sampleDto)))

        assertEquals(JioSaavnAuthStatus.AUTHORIZATION_EXPIRED, JioSaavnSourceAdapter.currentAvailability().status)
        assertTrue(JioSaavnSourceAdapter.capabilities.isEmpty())
        assertTrue(JioSaavnSourceAdapter.search(context, "Malare").isFailure)

        val plan = JioSaavnSourceAdapter.planPlayback(context, JioSaavnSourceAdapter.toCanonicalTrack(sampleDto))
        assertEquals(JioSaavnPlaybackMode.EXTERNAL_HANDOFF, plan.mode)
        assertEquals(JioSaavnAuthStatus.AUTHORIZATION_EXPIRED, plan.status)

        // Other registered sources remain intact
        assertNotNull(MusicSourceRegistry.get("audius"))
    }

    // 10. Network loss recovery
    @Test
    fun networkLoss_reportsNetworkUnavailable_andPreservesExistingLocalQueue() = runBlocking {
        val local = localTrack(55L, "Safe Local Track")
        UnifiedQueueRepository.setQueue(listOf(local), 0, PlaybackRoute.MEDIA3_NATIVE)

        val validGrant = JioSaavnAuthorizationGrant(
            partnerId = "partner_mg",
            accessToken = "tok_live",
            expiresAtEpochMs = 1_900_000_000_000L,
            grantedScopes = setOf(
                JioSaavnPermissionScope.CATALOG_SEARCH,
                JioSaavnPermissionScope.STREAM_PLAYBACK
            )
        )
        JioSaavnSourceAdapter.configureAuthorizedPartner(
            validGrant,
            FakeAuthorizedPartnerClient(listOf(sampleDto), failWithNetwork = true)
        )

        val searchRes = JioSaavnSourceAdapter.search(context, "Malare")
        assertTrue(searchRes.isFailure)
        assertTrue(searchRes.exceptionOrNull() is JioSaavnNetworkException)
        assertEquals(JioSaavnAuthStatus.NETWORK_UNAVAILABLE, JioSaavnSourceAdapter.currentAvailability().status)

        // Existing local queue must remain untouched
        assertEquals(1, UnifiedQueueRepository.state.value.entries.size)
        assertEquals("local:55", UnifiedQueueRepository.state.value.currentTrack?.resolvedStableKey())
    }

    // 11. Event policy boundaries
    @Test
    fun eventPolicyBoundaries_blocksJioSaavnFromTasteModelByDefault() {
        val jsTrack = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)

        val blocked = ListeningEventCollector.record(
            track = jsTrack,
            playedMs = 180_000L,
            durationMs = 315_000L,
            isCompleted = true,
            isEarlySkip = false,
            recoDao = null,
            smartQueueDb = null,
            sessionId = "sess_js_1"
        )
        assertFalse(blocked.recordedToRecoDao)
        assertTrue(blocked.features.isEmpty())
        assertEquals(0.0, blocked.reward, 0.0001)
    }

    // 12. Provider data isolation (RecommendationPolicy + NotificationPolicyEngine)
    @Test
    fun providerDataIsolation_enforcedAcrossRecommendationAndNotificationPolicies() {
        val jsTrack = JioSaavnSourceAdapter.toCanonicalTrack(sampleDto)
        val local = localTrack(77L, "Local Track")

        // Default: JioSaavn restricted, local allowed
        assertFalse(RecommendationPolicy.isTrackEligibleForPersonalization(jsTrack))
        assertTrue(RecommendationPolicy.isTrackEligibleForPersonalization(local))
        assertTrue(RecommendationPolicy.isProviderSourceRestricted("jiosaavn"))
        assertFalse(RecommendationPolicy.isProviderSourceRestricted("audius"))
        assertFalse(NotificationPolicyEngine.isSourceEligibleForSongRecommendation("jiosaavn"))
        assertTrue(NotificationPolicyEngine.isSourceEligibleForSongRecommendation("audius"))

        // Even with STREAM_PLAYBACK authorized, ML_PERSONALIZATION remains blocked unless explicitly granted
        JioSaavnSourceAdapter.configureAuthorizedPartner(
            grant = JioSaavnAuthorizationGrant(
                partnerId = "partner_mg",
                accessToken = "tok_stream_only",
                expiresAtEpochMs = 1_900_000_000_000L,
                grantedScopes = setOf(JioSaavnPermissionScope.STREAM_PLAYBACK)
            ),
            client = FakeAuthorizedPartnerClient(listOf(sampleDto))
        )
        assertFalse(RecommendationPolicy.isTrackEligibleForPersonalization(jsTrack))
        assertFalse(NotificationPolicyEngine.isSourceEligibleForSongRecommendation("jiosaavn"))
        assertTrue(SourceCapability.STREAM_HLS in JioSaavnSourceAdapter.capabilities)

        // Only when ML_PERSONALIZATION is explicitly granted in writing does it unlock
        JioSaavnSourceAdapter.configureAuthorizedPartner(
            grant = JioSaavnAuthorizationGrant(
                partnerId = "partner_mg",
                accessToken = "tok_ml_approved",
                expiresAtEpochMs = 1_900_000_000_000L,
                grantedScopes = setOf(
                    JioSaavnPermissionScope.STREAM_PLAYBACK,
                    JioSaavnPermissionScope.ML_PERSONALIZATION
                )
            ),
            client = FakeAuthorizedPartnerClient(listOf(sampleDto))
        )
        assertTrue(RecommendationPolicy.isTrackEligibleForPersonalization(jsTrack))
        assertTrue(NotificationPolicyEngine.isSourceEligibleForSongRecommendation("jiosaavn"))
    }
}
