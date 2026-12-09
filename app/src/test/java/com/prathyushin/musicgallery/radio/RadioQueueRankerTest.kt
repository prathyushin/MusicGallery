package com.prathyushin.musicgallery.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioQueueRankerTest {

    private fun track(
        id: Long,
        artist: String,
        album: String = "album_$id",
        durationMs: Long = 200_000L,
        energy: Float = 0.5f,
        rmsDb: Float = -12f
    ) = IndexedTrack(
        id = id,
        contentKey = "hash_$id:1024",
        mediaStoreId = id * 10,
        durationMs = durationMs,
        artistNorm = artist.lowercase(),
        albumNorm = album.lowercase(),
        rmsDb = rmsDb,
        energyProxy = energy,
        indexedAt = 1_000L
    )

    @Test
    fun enforcesMaxOneTrackPerArtistInFiveTrackWindow() {
        val seed = track(1, "SeedArtist")
        val candidates = listOf(
            track(2, "ArtistA"),
            track(3, "ArtistA"),
            track(4, "ArtistA"),
            track(5, "ArtistB"),
            track(6, "ArtistC"),
            track(7, "ArtistD"),
            track(8, "ArtistE")
        )

        val queue = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = candidates,
            embeddings = emptyMap(),
            events = emptyList(),
            sessionPenalties = emptyMap(),
            nowMs = 10_000_000L,
            limit = 6
        )

        for (i in queue.indices) {
            val windowEnd = minOf(i + 5, queue.size)
            val windowArtists = queue.subList(i, windowEnd).map { it.artistNorm }
            assertEquals(windowArtists.distinct().size, windowArtists.size)
        }
    }

    @Test
    fun earlySkipPenalizesTrackAndNearbyArtist() {
        val seed = track(1, "SeedArtist", energy = 0.5f)
        val skipped = track(2, "BadArtist", energy = 0.52f)
        val sameArtistOther = track(3, "BadArtist", energy = 0.80f)
        val neutral = track(4, "GoodArtist", energy = 0.50f)

        val penalties = mutableMapOf<Long, Float>()
        RadioQueueRanker.applyEarlySkipPenalty(
            skippedTrack = skipped,
            allTracks = listOf(seed, skipped, sameArtistOther, neutral),
            embeddings = emptyMap(),
            currentPenalties = penalties
        )

        val queue = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = listOf(skipped, sameArtistOther, neutral),
            embeddings = emptyMap(),
            events = emptyList(),
            sessionPenalties = penalties,
            nowMs = 10_000_000L,
            limit = 3
        )

        assertEquals(neutral.id, queue.first().id)
        assertEquals(skipped.id, queue.last().id)
    }

    @Test
    fun worksCleanlyWithoutEmbeddingsAndUpgradesWithEmbeddings() {
        val seed = track(1, "SeedArtist")
        val a = track(2, "ArtistA")
        val b = track(3, "ArtistB")

        val noEmbedQueue = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = listOf(a, b),
            embeddings = emptyMap(),
            events = emptyList(),
            sessionPenalties = emptyMap(),
            nowMs = 10_000_000L,
            limit = 2
        )
        assertEquals(2, noEmbedQueue.size)

        val embeddings = mapOf(
            seed.id to floatArrayOf(1f, 0f, 0f),
            a.id to floatArrayOf(0f, 1f, 0f),
            b.id to floatArrayOf(0.99f, 0.1f, 0f)
        )
        val withEmbedQueue = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = listOf(a, b),
            embeddings = embeddings,
            events = emptyList(),
            sessionPenalties = emptyMap(),
            nowMs = 10_000_000L,
            limit = 2
        )
        assertEquals(b.id, withEmbedQueue.first().id)
    }

    @Test
    fun renamedOrMovedFileKeepsContentKey() {
        val sampleAudioBytes = ByteArray(256 * 1024) { (it % 127).toByte() }
        val keyOriginal = ContentFingerprint.computeFromBytes(sampleAudioBytes)
        val keyMovedAndRenamed = ContentFingerprint.computeFromBytes(sampleAudioBytes)
        assertEquals(keyOriginal, keyMovedAndRenamed)
        assertTrue(keyOriginal.endsWith(":${sampleAudioBytes.size}"))
    }

    @Test
    fun timeDecayReducesWeightOfOlderPlays() {
        val now = 100L * 86_400_000L
        val seed = track(1, "SeedArtist", durationMs = 200_000L)
        val staleFav = track(2, "OldArtist", durationMs = 200_000L)
        val freshFav = track(3, "FreshArtist", durationMs = 200_000L)

        val events = listOf(
            PlaybackEventRecord(staleFav.id, now - 60L * 86_400_000L, RadioEventType.REPEAT, 200_000L),
            PlaybackEventRecord(freshFav.id, now - 1L * 86_400_000L, RadioEventType.REPEAT, 200_000L)
        )

        val queue = RadioQueueRanker.rankRadioQueue(
            seed = seed,
            candidates = listOf(staleFav, freshFav),
            embeddings = emptyMap(),
            events = events,
            sessionPenalties = emptyMap(),
            nowMs = now,
            limit = 2
        )
        assertEquals(freshFav.id, queue.first().id)
    }
}
