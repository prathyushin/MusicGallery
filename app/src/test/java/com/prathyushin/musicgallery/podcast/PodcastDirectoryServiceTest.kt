package com.prathyushin.musicgallery.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastDirectoryServiceTest {

    @Test
    fun parsesItunesPodcastSearchJsonCleanlyAndDeduplicatesFeeds() {
        val sampleJson = """
            {
              "resultCount": 3,
              "results": [
                {
                  "collectionId": 1001,
                  "collectionName": "Song Exploder",
                  "artistName": "Hrishikesh Hirway",
                  "artworkUrl600": "https://cdn.example.com/art1.jpg",
                  "feedUrl": "https://feeds.prx.org/songexploder",
                  "primaryGenreName": "Music",
                  "trackCount": 280
                },
                {
                  "collectionId": 1002,
                  "collectionName": "Song Exploder Duplicate",
                  "artistName": "Duplicate",
                  "artworkUrl600": "https://cdn.example.com/art1.jpg",
                  "feedUrl": "http://feeds.prx.org/songexploder",
                  "primaryGenreName": "Music",
                  "trackCount": 280
                },
                {
                  "collectionId": 1003,
                  "collectionName": "Malayalam Stories",
                  "artistName": "Kerala Voices",
                  "artworkUrl100": "https://cdn.example.com/art3.jpg",
                  "feedUrl": "https://feeds.example.com/malayalam.xml",
                  "primaryGenreName": "Arts",
                  "trackCount": 42
                },
                {
                  "collectionId": 1004,
                  "collectionName": "Missing Feed Show",
                  "artistName": "No RSS"
                }
              ]
            }
        """.trimIndent()

        val items = PodcastDirectoryService.parseItunesSearchResponse(sampleJson)
        assertEquals(2, items.size)
        assertEquals("Song Exploder", items[0].title)
        assertEquals("https://feeds.prx.org/songexploder", items[0].feedUrl)
        assertEquals("https://cdn.example.com/art1.jpg", items[0].artworkUrl)
        assertEquals(280, items[0].episodeCount)

        assertEquals("Malayalam Stories", items[1].title)
        assertEquals("https://feeds.example.com/malayalam.xml", items[1].feedUrl)
        assertEquals("https://cdn.example.com/art3.jpg", items[1].artworkUrl)
        assertEquals(42, items[1].episodeCount)
    }

    @Test
    fun curatedStarterShowsAreNonEmptyWithValidHttpsFeeds() {
        assertTrue(PodcastDirectoryService.curatedStarterShows.size >= 6)
        PodcastDirectoryService.curatedStarterShows.forEach { show ->
            assertTrue("Feed must be HTTPS: ${show.feedUrl}", show.feedUrl.startsWith("https://"))
            assertTrue(show.title.isNotBlank())
        }
    }
}
