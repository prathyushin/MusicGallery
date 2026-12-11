package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderImportAndBlendTest {

    private fun track(id: Long, artist: String, title: String, path: String) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        albumId = id,
        durationMs = 200_000L,
        contentUri = "content://media/external/audio/media/$id",
        artworkUri = null,
        trackNumber = 1,
        year = 2025,
        dateAdded = 1000L,
        folderName = "RoadTrip",
        folderPath = "/storage/emulated/0/Music/RoadTrip",
        filePath = path
    )

    @Test
    fun extractRelativePathFromSafTreeIdParsesPrimaryStoragePath() {
        val rel = PlaylistFolderImporter.extractRelativePathFromTreeId("primary:Music/Large Kerala Mix")
        assertEquals("Music/Large Kerala Mix", rel)
    }

    @Test
    fun parseM3u8ContentMatchesTracksByPathOrFilenameAndExtractsName() {
        val t1 = track(1L, "A", "Song One", "/storage/emulated/0/Music/RoadTrip/one.mp3")
        val t2 = track(2L, "B", "Song Two", "/storage/emulated/0/Music/RoadTrip/two.flac")
        val m3u = """
            #EXTM3U
            #PLAYLIST:Weekend Drive
            #EXTINF:200,A - Song One
            /other/device/path/one.mp3
            #EXTINF:200,B - Song Two
            /storage/emulated/0/Music/RoadTrip/two.flac
        """.trimIndent()

        val result = PlaylistFolderImporter.parseM3u8Content(m3u, "Fallback", listOf(t1, t2))
        assertEquals("Weekend Drive", result.playlistName)
        assertEquals(2, result.matchedTracks.size)
    }

    @Test
    fun smartReorderSpacesConsecutiveArtistsAlongEnergyArc() {
        val t1 = track(1L, "Artist A", "Calm", "/a.mp3")
        val t2 = track(2L, "Artist A", "Mid", "/b.mp3")
        val t3 = track(3L, "Artist B", "Peak", "/c.mp3")
        val t4 = track(4L, "Artist C", "Cool", "/d.mp3")

        val ordered = PlaylistFolderImporter.smartReorderByEnergyArc(
            tracks = listOf(t1, t2, t3, t4),
            energyByTrackId = mapOf(1L to 0.30f, 2L to 0.60f, 3L to 0.85f, 4L to 0.40f)
        )
        assertEquals(4, ordered.size)
        assertEquals(1L, ordered.first().id)
    }

    @Test
    fun tasteBlendRoundTripAndCompatibilityScore() {
        val me = TasteCard("Prathyush", listOf("AR Rahman", "Anirudh", "Coldplay"), 0.62f, "Evening Listener")
        val friend = TasteCard("Alex", listOf("AR Rahman", "Coldplay", "Daft Punk"), 0.66f, "Late-Night Listener")

        val json = TasteBlendEngine.serializeTasteCard(friend)
        val parsed = TasteBlendEngine.parseTasteCard(json)
        assertNotNull(parsed)
        assertEquals("Alex", parsed!!.userName)

        val tracks = listOf(
            track(1L, "AR Rahman", "Kun Faya Kun", "/1.mp3"),
            track(2L, "Coldplay", "Yellow", "/2.mp3")
        )
        val blend = TasteBlendEngine.computeBlend(me, parsed, tracks)
        assertTrue(blend.compatibilityPercent in 50..99)
        assertEquals(2, blend.sharedArtists.size)
        assertEquals(2, blend.blendTracks.size)
    }
}
