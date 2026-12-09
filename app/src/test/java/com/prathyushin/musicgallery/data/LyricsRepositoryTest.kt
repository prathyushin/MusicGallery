package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun extractsSyncedLyricsFromSingleLrcLibObject() {
        val json = """
            {
              "id": 42,
              "trackName": "Blinding Lights",
              "artistName": "The Weeknd",
              "syncedLyrics": "[00:12.50]I've been tryna call\n[00:15.00]I've been on my own for long enough",
              "plainLyrics": "I've been tryna call"
            }
        """.trimIndent()

        val raw = LyricsRepository.extractLyricsFromLrcLibJson(json)
        assertNotNull(raw)
        val lines = LyricsRepository.parseLrcOrPlain(raw!!, 200_000L)
        assertEquals(2, lines.size)
        assertEquals(12_500L, lines[0].timestampMs)
        assertEquals("I've been tryna call", lines[0].text)
    }

    @Test
    fun extractsLyricsFromSearchArrayAndFallsBackToPlain() {
        val json = """
            [
              {
                "id": 1,
                "syncedLyrics": "",
                "plainLyrics": "Line one\nLine two"
              }
            ]
        """.trimIndent()

        val raw = LyricsRepository.extractLyricsFromLrcLibSearchJson(json)
        assertNotNull(raw)
        val lines = LyricsRepository.parseLrcOrPlain(raw!!, 120_000L)
        assertEquals(2, lines.size)
        assertEquals(0L, lines[0].timestampMs)
        assertEquals(60_000L, lines[1].timestampMs)
    }
}
