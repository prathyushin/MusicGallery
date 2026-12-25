package com.prathyushin.musicgallery

import android.database.sqlite.SQLiteDatabase
import android.util.LruCache
import com.prathyushin.musicgallery.data.NetworkRateLimiter
import com.prathyushin.musicgallery.data.StreamQualityPolicyStore
import com.prathyushin.musicgallery.data.StreamQualitySettings
import com.prathyushin.musicgallery.data.plugins.PluginStore
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.data.sources.ResolvedStream
import com.prathyushin.musicgallery.data.sources.SourceHealthRegistry
import com.prathyushin.musicgallery.data.sources.StreamRepository
import com.prathyushin.musicgallery.data.sources.StreamSource
import com.prathyushin.musicgallery.recommendation.ondevice.Candidate
import com.prathyushin.musicgallery.recommendation.ondevice.Context
import com.prathyushin.musicgallery.recommendation.ondevice.PlayEvent
import com.prathyushin.musicgallery.recommendation.ondevice.RecoDao
import com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine
import com.prathyushin.musicgallery.recommendation.ondevice.Scorer
import com.prathyushin.musicgallery.recommendation.ondevice.Source
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamingArchitectureUpgradeTest {

    private lateinit var db: SQLiteDatabase
    private lateinit var dao: RecoDao
    private lateinit var engine: RecommendationEngine

    @Before
    fun setUp() {
        NetworkRateLimiter.reset()
        SourceHealthRegistry.reset()
        db = SQLiteDatabase.create(null)
        dao = RecoDao(db).also { it.ensureSchema() }
        engine = RecommendationEngine(dao)
    }

    @After
    fun tearDown() {
        db.close()
        SourceHealthRegistry.reset()
        NetworkRateLimiter.reset()
    }

    @Test
    fun firstClassSourcesRegisteredIncludingJamendoCcMixterAndInternetRadio() {
        val ids = MusicSourceRegistry.allProviders().map { it.sourceId.lowercase() }.toSet()
        val expected = setOf(
            "audius", "archive", "fma", "openverse", "jamendo", "ccmixter",
            "musopen", "librivox", "funkwhale", "opensubsonic", "jellyfin",
            "radiobrowser", "somafm"
        )
        expected.forEach { id ->
            assertTrue("Expected first-class provider '$id' to be registered", id in ids)
        }
    }

    @Test
    fun streamRepositoryCachesFailsOverMarksUnhealthyAndPrefetches() = runBlocking {
        var now = 1_700_000_000_000L
        var failingCalls = 0
        var backupCalls = 0

        val failingPrimary = object : StreamSource {
            override val id = "audius"
            override val priority = 10
            override suspend fun search(q: String, limit: Int): List<Candidate> = emptyList()
            override suspend fun resolve(c: Candidate): ResolvedStream? {
                failingCalls++
                error("Simulated upstream 503")
            }
            override suspend fun healthy(): Boolean = true
        }

        val healthyBackup = object : StreamSource {
            override val id = "jamendo"
            override val priority = 20
            override suspend fun search(q: String, limit: Int): List<Candidate> = emptyList()
            override suspend fun resolve(c: Candidate): ResolvedStream {
                backupCalls++
                return ResolvedStream(
                    uri = "https://cdn.jamendo.example/audio/${c.id}.mp3",
                    expiresAtEpochMs = now + 600_000L,
                    license = "CC-BY"
                )
            }
            override suspend fun healthy(): Boolean = true
        }

        val repo = StreamRepository(
            sources = listOf(failingPrimary, healthyBackup),
            limiter = NetworkRateLimiter,
            resolveCache = LruCache(32),
            unhealthyCooldownMs = 300_000L,
            nowMs = { now }
        )

        val cand = Candidate(id = "trk-1", artist = "Artist", source = Source.CC, catalogId = "audius")
        val first = repo.resolve(cand)
        assertNotNull(first)
        assertEquals("https://cdn.jamendo.example/audio/trk-1.mp3", first!!.url)
        assertEquals("CC-BY", first.license)
        assertFalse("Failing source should be marked unhealthy", repo.isSourceHealthy("audius"))
        assertEquals(1, failingCalls)
        assertEquals(1, backupCalls)

        // Second resolve hits LRU cache without hitting sources again
        val cached = repo.resolve(cand)
        assertEquals(first.url, cached?.url)
        assertEquals(1, backupCalls)

        // Prefetch next 3 queue items
        NetworkRateLimiter.reset()
        val upcoming = (2..4).map { Candidate(id = "trk-$it", artist = "A$it", source = Source.CC) }
        val prefetched = repo.prefetch(upcoming, maxItems = 3)
        assertEquals(3, prefetched)
        assertNotNull(repo.peekCached("trk-2"))
        assertNotNull(repo.peekCached("trk-3"))
        assertNotNull(repo.peekCached("trk-4"))

        // Advance past cooldown -> primary becomes healthy again
        now += 305_000L
        assertTrue(repo.isSourceHealthy("audius"))
    }

    @Test
    fun onlineMixFloorAndPerSourceExposureCapAndOfflineFallbackWork() {
        val local = (1..20).map { Candidate("l$it", "Local$it", source = Source.LOCAL, catalogId = "local") }
        val audius = (1..15).map { Candidate("au$it", "Aud$it", source = Source.CC, catalogId = "audius") }
        val jamendo = (1..10).map { Candidate("jm$it", "Jam$it", source = Source.CC, catalogId = "jamendo") }
        val ccmixter = (1..10).map { Candidate("cc$it", "Mix$it", source = Source.CC, catalogId = "ccmixter") }
        val lb = (1..10).map { Candidate("lb$it", "LB$it", source = Source.LISTENBRAINZ, catalogId = "listenbrainz") }
        val all = local + audius + jamendo + ccmixter + lb

        // High onlineMix (80%) acts as a floor above the cold-start formula
        val highOnline = engine.rank(all, Context(hour = 18), size = 20, onlineMix = 0.80)
        val remoteCount = highOnline.count { it.source != Source.LOCAL }
        assertTrue("Expected at least 15 remote tracks at 80% online mix, got $remoteCount", remoteCount >= 15)

        // Per-source exposure cap prevents Audius from taking over the CC remote slots
        val audiusCount = highOnline.count { it.catalogId == "audius" }
        assertTrue("Audius should be capped so other CC catalogs get exposure (got $audiusCount)", audiusCount <= 8)

        // Offline fallback keeps only local + cached tracks
        val cachedRemote = Candidate("cached-1", "CachedArtist", source = Source.CC, catalogId = "jamendo", isCached = true)
        val offline = engine.rank(all + cachedRemote, Context(hour = 18), size = 15, onlineMix = 0.80, offlineOnly = true)
        assertTrue(offline.all { it.source == Source.LOCAL || it.isCached })
    }

    @Test
    fun skippedRemoteStreamDoesNotTrainTasteVectors() {
        val remoteCand = Candidate("rem-1", "RemoteArtist", language = "ml", source = Source.CC, catalogId = "audius")
        val skippedEvent = PlayEvent(
            trackId = remoteCand.id,
            ts = System.currentTimeMillis(),
            completion = 0.12f,
            earlySkip = true,
            replay = false,
            slot = "evening",
            features = remoteCand.features("evening"),
            prevTrackId = null,
            isRemote = true,
            listenedMs = 8_000L
        )
        dao.record(skippedEvent, Scorer().reward(0.12f, earlySkip = true, replay = false))
        assertEquals("Skipped remote stream must not count as a real play", 0, dao.totalEvents())
        assertTrue("Taste vectors must remain untouched", dao.taste(remoteCand.features("evening")).isEmpty())

        // Listening past threshold (35% completion or >= 30s) counts as a real play and trains taste vectors
        val qualifiedEvent = skippedEvent.copy(completion = 0.65f, earlySkip = false, listenedMs = 95_000L)
        dao.record(qualifiedEvent, Scorer().reward(0.65f, earlySkip = false, replay = false))
        assertEquals(1, dao.totalEvents())
        assertTrue(dao.taste(remoteCand.features("evening")).isNotEmpty())
    }

    @Test
    fun streamQualityPolicyPersistsCacheCapAndOnlineMixAndPluginsDefaultOff() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = StreamQualityPolicyStore(ctx)
        store.save(StreamQualitySettings(cacheCapMb = 2048, onlineMixPercent = 65))
        val loaded = store.load()
        assertEquals(2048, loaded.cacheCapMb)
        assertEquals(65, loaded.onlineMixPercent)
        assertEquals(0.65, loaded.onlineMixFraction, 0.001)

        val pluginStore = PluginStore(ctx)
        assertFalse("User-installed source plugins must default to off", pluginStore.isPluginRuntimeEnabled())
    }
}
