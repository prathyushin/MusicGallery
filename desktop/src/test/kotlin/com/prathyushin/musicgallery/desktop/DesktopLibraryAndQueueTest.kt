package com.prathyushin.musicgallery.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class DesktopLibraryAndQueueTest {

    @Test
    fun parsesArtistDashTitleAndStripsTrackNumber() {
        val (title, artist) = DesktopLibraryScanner.parseTitleAndArtist(
            rawName = "04 - A. R. Rahman - Kun Faya Kun",
            fallbackFolder = "Rockstar"
        )
        assertEquals("A. R. Rahman", artist)
        assertEquals("Kun Faya Kun", title)
    }

    @Test
    fun scansSupportedAudioFormatsAndFlagsLossless() {
        val dir = Files.createTempDirectory("mg-desktop-test")
        try {
            Files.write(dir.resolve("01 - Artist One - Morning Raga.flac"), ByteArray(16))
            Files.write(dir.resolve("02 - Artist Two - Night Drive.mp3"), ByteArray(16))
            Files.write(dir.resolve("notes.txt"), "ignore".toByteArray())

            val tracks = DesktopLibraryScanner.scanFolder(dir)
            assertEquals(2, tracks.size)
            val flac = tracks.first { it.format == "FLAC" }
            val mp3 = tracks.first { it.format == "MP3" }
            assertTrue(flac.isLossless)
            assertFalse(mp3.isLossless)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun queueRepeatAndAdvanceLogicWorks() {
        assertEquals(1, DesktopAudioEngine.computeNextIndex(0, 3, false, DesktopRepeatMode.OFF))
        assertEquals(-1, DesktopAudioEngine.computeNextIndex(2, 3, false, DesktopRepeatMode.OFF))
        assertEquals(0, DesktopAudioEngine.computeNextIndex(2, 3, false, DesktopRepeatMode.ALL))
        assertEquals(2, DesktopAudioEngine.computeNextIndex(2, 3, false, DesktopRepeatMode.ONE))
    }
}
