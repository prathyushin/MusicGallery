package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VibeLockedMasterConductorTest {

    private fun makeTrack(
        id: Long,
        title: String,
        artist: String,
        album: String = "",
        uri: String = "content://media/external/audio/media/$id",
        stableKey: String = ""
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumId = id,
        durationMs = 210_000L,
        filePath = uri,
        folderName = "Music",
        year = 2025,
        artworkUri = null,
        contentUri = uri,
        stableTrackKey = stableKey
    )

    @Test
    fun highEnergyYtSeedBlocksSadBalladsAcrossAllThreeSources() {
        val ytHypeSeed = makeTrack(
            id = -8001L,
            title = "Illuminati (Fast Mass Trap Remix)",
            artist = "Sushin Shyam, Dabzee",
            album = "Aavesham",
            uri = "ytclient://illum123456",
            stableKey = "youtube_music:illum123456"
        )
        val localSad = makeTrack(
            id = 101L,
            title = "Heartbreak Rain Sad Acoustic Piano",
            artist = "Slow Artist",
            album = "Melancholy Ballads"
        )
        val openSleep = makeTrack(
            id = -201L,
            title = "Deep Sleep Ambient Piano Meditation",
            artist = "Calm Collective",
            uri = "https://archive.org/download/sleep/piano.mp3",
            stableKey = "open:sleep1"
        )
        val ytSad = makeTrack(
            id = -8002L,
            title = "Lonely Tears Sad Ballad",
            artist = "Ballad Singer",
            uri = "ytclient://sad98765432",
            stableKey = "youtube_music:sad98765432"
        )

        assertFalse(VibeLockedMasterConductor.passesHardVibeGate(ytHypeSeed, localSad))
        assertFalse(VibeLockedMasterConductor.passesHardVibeGate(ytHypeSeed, openSleep))
        assertFalse(VibeLockedMasterConductor.passesHardVibeGate(ytHypeSeed, ytSad))

        val queue = VibeLockedMasterConductor.buildVibeLockedMixedQueue(
            seed = ytHypeSeed,
            localPool = listOf(localSad),
            openPool = listOf(openSleep),
            ytPool = listOf(ytSad)
        )
        assertEquals(listOf(ytHypeSeed.id), queue.map { it.id })
    }

    @Test
    fun mixesMatchingHighEnergyTracksAcrossYtLocalAndOpenWithoutSadDistractors() {
        val ytSeed = makeTrack(
            id = -9001L,
            title = "Armadham High BPM Party Anthem",
            artist = "Sushin Shyam",
            album = "Aavesham Malayalam",
            uri = "ytclient://armad123456",
            stableKey = "youtube_music:armad123456"
        )
        val localHypeMatch = makeTrack(
            id = 201L,
            title = "Jaada Fast Club Beat",
            artist = "Sushin Shyam",
            album = "Malayalam Party Hits"
        )
        val localSadDistractor = makeTrack(
            id = 202L,
            title = "Sad Crying Heartbreak Lullaby",
            artist = "Sad Singer",
            album = "Sleep Acoustic"
        )
        val openHypeMatch = makeTrack(
            id = -301L,
            title = "Kochi Bass Trap Workout Beat",
            artist = "Malayalam DJ",
            album = "Party Energy",
            uri = "https://archive.org/download/kochi/beat.mp3",
            stableKey = "open:kochi_beat"
        )
        val ytNextHype = makeTrack(
            id = -9002L,
            title = "Galatta Fast Dance Anthem",
            artist = "Dabzee",
            album = "Aavesham Malayalam",
            uri = "ytclient://galat654321",
            stableKey = "youtube_music:galat654321"
        )

        val queue = VibeLockedMasterConductor.buildVibeLockedMixedQueue(
            seed = ytSeed,
            localPool = listOf(localHypeMatch, localSadDistractor),
            openPool = listOf(openHypeMatch),
            ytPool = listOf(ytNextHype),
            favoriteIds = setOf(201L)
        )

        assertEquals(ytSeed.id, queue.first().id)
        assertTrue("Expected matching Local hype track in mixed queue", queue.any { it.id == localHypeMatch.id })
        assertTrue("Expected matching Open hype track in mixed queue", queue.any { it.id == openHypeMatch.id })
        assertTrue("Expected matching YT next track in mixed queue", queue.any { it.id == ytNextHype.id })
        assertFalse("Sad distractor must NEVER enter high-energy queue", queue.any { it.id == localSadDistractor.id })
    }
}
