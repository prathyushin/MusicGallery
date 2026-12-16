package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.FreesoundClient
import com.prathyushin.musicgallery.data.JspfPlaylistResolver
import com.prathyushin.musicgallery.data.JspfResolutionSource
import com.prathyushin.musicgallery.data.JspfTrackEntry
import com.prathyushin.musicgallery.data.MusicLinkResolver
import com.prathyushin.musicgallery.data.OpenverseAudioClient
import com.prathyushin.musicgallery.data.WorldSoundscapeCatalog
import com.prathyushin.musicgallery.data.XenoCantoClient
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CreativeStudioEnginesTest {

    @Test
    fun openverse_parsesAudioResultsAndNormalizedAttribution() {
        val sampleJson = """
            {
              "results": [
                {
                  "id": "ov-101",
                  "title": "Kerala Monsoon Rain",
                  "creator": "Field Recordist",
                  "source": "freesound",
                  "url": "https://cdn.example.org/rain.mp3",
                  "thumbnail": "https://cdn.example.org/rain.png",
                  "waveform": "https://cdn.example.org/rain_wave.png",
                  "license": "cc0",
                  "license_version": "1.0",
                  "license_url": "https://creativecommons.org/publicdomain/zero/1.0/",
                  "attribution": "\"Kerala Monsoon Rain\" by Field Recordist (CC0)",
                  "duration": 185000,
                  "bit_rate": 192000,
                  "sample_rate": 48000,
                  "genres": ["ambient", "nature"]
                },
                {
                  "id": "ov-unsafe",
                  "title": "Blocked Localhost",
                  "url": "http://127.0.0.1/evil.mp3"
                }
              ]
            }
        """.trimIndent()

        val items = OpenverseAudioClient.parseResponseJson(sampleJson)
        assertEquals(1, items.size)
        val first = items.first()
        assertEquals("ov-101", first.id)
        assertEquals("CC0 · Public Domain", first.normalizedLicenseBadge)
        assertEquals(185000L, first.durationMs)
        assertEquals("https://cdn.example.org/rain_wave.png", first.waveformUrl)

        val catalogTrack = first.toLegalCatalogTrack()
        assertEquals("Openverse", catalogTrack.provider)
        assertTrue(catalogTrack.downloadAllowed)
        assertTrue(catalogTrack.attributionText.contains("Kerala Monsoon Rain"))
    }

    @Test
    fun freesoundAndXenoCanto_parseDirectStreamsSafely() {
        val freesoundJson = """
            {
              "results": [
                {
                  "id": "5542",
                  "name": "Night Forest Cricket Chorus",
                  "username": "nature_sound",
                  "duration": 62.5,
                  "license": "https://creativecommons.org/publicdomain/zero/1.0/",
                  "previews": {
                    "preview-hq-ogg": "https://freesound.org/data/previews/5/5542-hq.ogg"
                  },
                  "images": {
                    "waveform_l": "https://freesound.org/data/displays/5/5542_wave_L.png"
                  }
                }
              ]
            }
        """.trimIndent()

        val fs = FreesoundClient.parseSearchJson(freesoundJson)
        assertEquals(1, fs.size)
        assertEquals("CC0 · Freesound", fs.first().licenseBadge)
        assertEquals(62500L, fs.first().durationMs)

        val xcJson = """
            {
              "recordings": [
                {
                  "id": "88210",
                  "en": "Malabar Whistling Thrush",
                  "rec": "A. Nair",
                  "loc": "Wayanad",
                  "cnt": "India",
                  "lic": "//creativecommons.org/licenses/by-nc-sa/4.0/",
                  "file": "//xeno-canto.org/88210/download"
                }
              ]
            }
        """.trimIndent()

        val xc = XenoCantoClient.parseRecordingsJson(xcJson)
        assertEquals(1, xc.size)
        assertEquals("https://xeno-canto.org/88210/download", xc.first().streamUrl)
        assertTrue(xc.first().attributionText.contains("Wayanad"))
    }

    @Test
    fun sonicGlobeAndWeatherSoundscapes_coverAllSeasonsAndValidCoordinates() {
        ActiveSeason.entries.forEach { season ->
            val suggestion = WorldSoundscapeCatalog.suggestForSeason(season, "Kochi")
            assertTrue(suggestion.openverseQuery.isNotBlank())
            assertTrue(suggestion.subtitle.isNotBlank())
        }

        val hotspots = WorldSoundscapeCatalog.SONIC_GLOBE_HOTSPOTS
        assertTrue(hotspots.size >= 10)
        assertTrue(hotspots.any { it.city == "Kochi" })
        hotspots.forEach { spot ->
            assertTrue(spot.xFraction in 0.0f..1.0f)
            assertTrue(spot.yFraction in 0.0f..1.0f)
            assertTrue(spot.radioQuery.isNotBlank())
            assertTrue(spot.soundscapeQuery.isNotBlank())
        }
    }

    @Test
    fun jspfPlaylistResolver_parsesTracksAndPrefersLocalLibrary() = runBlocking {
        val jspfJson = """
            {
              "playlist": {
                "title": "Weekly Exploration",
                "creator": "listenbrainz",
                "identifier": "https://listenbrainz.org/playlist/abc-123",
                "track": [
                  {
                    "title": "Mazha Paattu (Acoustic)",
                    "creator": "Local Artist",
                    "album": "Monsoon Tapes",
                    "duration": 210000,
                    "identifier": ["https://musicbrainz.org/recording/mbid-1"]
                  },
                  {
                    "title": "Unmatched Rare Track",
                    "creator": "Unknown Band",
                    "duration": 180000
                  }
                ]
              }
            }
        """.trimIndent()

        val playlist = JspfPlaylistResolver.parseJspfPlaylist(jspfJson)
        assertEquals("Weekly Exploration", playlist.title)
        assertEquals(2, playlist.tracks.size)
        assertEquals("mbid-1", playlist.tracks.first().recordingMbid)

        val localTracks = listOf(
            Track(
                id = 77L,
                title = "Mazha Paattu",
                artist = "Local Artist",
                album = "Monsoon Tapes",
                albumId = 1L,
                durationMs = 210000L,
                filePath = "/music/mazha.flac",
                folderName = "Music",
                year = 2025,
                contentUri = "content://media/external/audio/media/77"
            )
        )

        val resolved = JspfPlaylistResolver.resolvePlaylistTracks(
            entries = playlist.tracks,
            localTracks = localTracks,
            resolveOpenCatalog = false
        )
        assertEquals(JspfResolutionSource.LOCAL_LIBRARY, resolved[0].source)
        assertEquals(77L, resolved[0].playableTrack?.id)
        assertEquals(JspfResolutionSource.UNRESOLVED, resolved[1].source)
    }

    @Test
    fun musicLinkResolver_parsesSonglinkAndMusicBrainzMetadata() {
        val songlinkJson = """
            {
              "entityUniqueId": "TRACK::42",
              "pageUrl": "https://song.link/s/example",
              "entitiesByUniqueId": {
                "TRACK::42": {
                  "title": "Midnight Raga",
                  "artistName": "Kochi Ensemble",
                  "thumbnailUrl": "https://cdn.example.org/cover.jpg"
                }
              }
            }
        """.trimIndent()

        val parsed = MusicLinkResolver.parseSonglinkJson(songlinkJson)
        assertNotNull(parsed)
        assertEquals("Midnight Raga", parsed!!.title)
        assertEquals("Kochi Ensemble", parsed.artist)
        assertEquals("https://song.link/s/example", parsed.pageUrl)

        val mbJson = """
            {
              "resource": "https://example.org/track/99",
              "relations": [
                {
                  "recording": {
                    "title": "Raga Yaman Live"
                  }
                }
              ]
            }
        """.trimIndent()
        val mbParsed = MusicLinkResolver.parseMusicBrainzUrlJson(mbJson)
        assertNotNull(mbParsed)
        assertEquals("Raga Yaman Live", mbParsed!!.title)
    }
}
