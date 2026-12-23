package com.prathyushin.musicgallery.recommendation.ondevice

import android.database.sqlite.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecommendationEngineTest {

    private lateinit var db: SQLiteDatabase
    private lateinit var dao: RecoDao
    private lateinit var engine: RecommendationEngine

    private fun c(
        id: String,
        artist: String,
        lang: String = "ml",
        e: Float = 0.5f,
        s: Source = Source.LOCAL
    ) = Candidate(id, artist, null, lang, null, e, s)

    @Before
    fun setUp() {
        db = SQLiteDatabase.create(null)
        dao = RecoDao(db).also { it.ensureSchema() }
        engine = RecommendationEngine(dao)
    }

    @After
    fun tearDown() = db.close()

    private fun play(
        t: Candidate,
        comp: Float,
        skip: Boolean,
        prev: String? = null,
        tsOffsetMs: Long = 7_200_000L
    ) {
        val r = Scorer().reward(comp, skip, false)
        dao.record(
            PlayEvent(
                trackId = t.id,
                ts = System.currentTimeMillis() - tsOffsetMs,
                completion = comp,
                earlySkip = skip,
                replay = false,
                slot = "evening",
                features = t.features("evening"),
                prevTrackId = prev
            ),
            r
        )
    }

    @Test
    fun likedArtistOutranksSkippedArtist() {
        val liked = c("1", "A")
        val hated = c("2", "B")
        repeat(5) {
            play(liked, 1f, false)
            play(hated, 0.05f, true)
        }
        val r = engine.rank(listOf(hated, liked), Context(hour = 18), size = 2)
        assertEquals("1", r.first().id)
    }

    @Test
    fun artistWindowSeparatesSameArtist() {
        val cands = (1..4).map { c("a$it", "A") } + (1..4).map { c("b$it", "B") }
        val r = engine.rank(cands, Context(hour = 12), size = 8)
        r.windowed(2).forEach { assertNotEquals(it[0].artist, it[1].artist) }
    }

    @Test
    fun skipStreakDemotesSkippedArtist() {
        val a = listOf(c("a1", "A"), c("a2", "A"))
        val b = listOf(c("b1", "B"), c("b2", "B"))
        val session = SessionState(skipStreak = 2, skipped = listOf(c("x", "A")))
        val r = engine.rerankTail(a + b, Context(hour = 12), session, keep = 0)
        assertTrue(r.take(2).all { it.artist == "B" })
    }

    @Test
    fun coldStartIncludesRemoteShare() {
        val local = (1..20).map { c("l$it", "L$it") }
        val lb = (1..10).map { c("b$it", "LB$it", s = Source.LISTENBRAINZ) }
        val cc = (1..10).map { c("c$it", "CC$it", s = Source.CC) }
        val r = engine.rank(local + lb + cc, Context(hour = 9), size = 20)
        assertTrue(r.count { it.source != Source.LOCAL } >= 6)
        assertTrue(r.any { it.source == Source.LISTENBRAINZ } && r.any { it.source == Source.CC })
    }

    @Test
    fun rewardOrdering() {
        val s = Scorer()
        assertTrue(s.reward(1f, false, true) > s.reward(1f, false, false))
        assertTrue(s.reward(0.05f, true, false) < 0)
    }

    @Test
    fun cooccurrenceAndMaintenanceWorkOnWithoutRowIdTable() {
        val t1 = c("t1", "A")
        val t2 = c("t2", "B")
        play(t2, 0.9f, false, prev = t1.id)
        assertEquals(1, dao.coocFrom(t1.id)[t2.id])

        // Old event (>180 days) should be pruned cleanly by maintain()
        play(t1, 0.8f, false, tsOffsetMs = 200L * 86_400_000L)
        assertEquals(2, dao.totalEvents())
        dao.maintain(System.currentTimeMillis())
        assertEquals(1, dao.totalEvents())
    }
}
