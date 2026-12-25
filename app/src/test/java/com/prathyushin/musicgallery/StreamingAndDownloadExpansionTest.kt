package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.OfflineDownloadManager
import com.prathyushin.musicgallery.data.OfflineDownloadStatus
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.HomeSection
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.OfflineDownloadTask
import com.prathyushin.musicgallery.data.StreamingQualityFilter
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.model.SourceCapability
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.ui.screens.LibraryTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingAndDownloadExpansionTest {

    @Test
    fun musicSourceRegistryIncludesAllPriorityOpenAndSelfHostedProviders() {
        val archive = MusicSourceRegistry.get("archive")
        val fma = MusicSourceRegistry.get("fma")
        val openverse = MusicSourceRegistry.get("openverse")
        val audius = MusicSourceRegistry.get("audius")
        val funkwhale = MusicSourceRegistry.get("funkwhale")
        val subsonic = MusicSourceRegistry.get("opensubsonic")
        val jellyfin = MusicSourceRegistry.get("jellyfin")
        val somafm = MusicSourceRegistry.get("somafm")

        assertNotNull("Internet Archive provider must be registered", archive)
        assertNotNull("Free Music Archive provider must be registered", fma)
        assertNotNull("Openverse provider must be registered", openverse)
        assertNotNull("Audius provider must be registered", audius)
        assertNotNull("Funkwhale provider must be registered", funkwhale)
        assertNotNull("OpenSubsonic/Navidrome provider must be registered", subsonic)
        assertNotNull("Jellyfin provider must be registered", jellyfin)

        assertTrue(archive!!.supportsDownload())
        assertTrue(fma!!.supportsDownload())
        assertTrue(openverse!!.supportsDownload())
        assertTrue(audius!!.supportsDownload())
        assertTrue(subsonic!!.supportsDownload())
        assertTrue(jellyfin!!.supportsDownload())
        assertTrue(SourceCapability.DOWNLOAD in fma.capabilities)
        assertFalse("Live radio should not advertise offline downloads", somafm!!.supportsDownload())
    }

    @Test
    fun offlineDownloadTaskEffectiveTrackSupportsPlayWhileDownloadingAndLocalSwitch() {
        val remoteTrack = Track(
            id = -101L,
            title = "Midnight Lo-Fi",
            artist = "Open Artist",
            album = "CC-BY 4.0",
            durationMs = 195_000L,
            artworkUri = "https://archive.org/services/img/midnight_lofi",
            contentUri = "https://archive.org/download/midnight_lofi/track.mp3",
            folderName = "Free Music Archive",
            stableTrackKey = "open:fma:midnight_lofi"
        )

        val downloading = OfflineDownloadTask(
            taskId = OfflineDownloadManager.taskIdFor(remoteTrack),
            track = remoteTrack,
            sourceName = "Free Music Archive",
            status = OfflineDownloadStatus.DOWNLOADING,
            progress = 0.42f,
            bytesDownloaded = 2_100_000L,
            totalBytes = 5_000_000L
        )
        val streamWhileDownloading = downloading.effectiveTrack()
        assertEquals(
            "Should play remote stream while download is still in progress",
            "https://archive.org/download/midnight_lofi/track.mp3",
            streamWhileDownloading.contentUri
        )

        val completed = downloading.copy(
            status = OfflineDownloadStatus.COMPLETED,
            progress = 1f,
            bytesDownloaded = 5_000_000L,
            localUri = "content://media/external/audio/media/9001"
        )
        val localTrack = completed.effectiveTrack()
        assertEquals("content://media/external/audio/media/9001", localTrack.contentUri)
        assertTrue(localTrack.source is TrackSource.LocalFile)
    }

    @Test
    fun offlineDownloadTasksSerializeAndDeserializeCleanly() {
        val track = Track(
            id = -202L,
            title = "Acoustic Breeze",
            artist = "Creative Artist",
            album = "CC0 Public Domain",
            durationMs = 160_000L,
            artworkUri = "https://openverse.org/art/202.jpg",
            contentUri = "https://archive.org/download/breeze/breeze.mp3",
            folderName = "Openverse",
            stableTrackKey = "open:openverse:202"
        )
        val original = listOf(
            OfflineDownloadTask(
                taskId = "dl_202",
                track = track,
                sourceName = "Openverse",
                status = OfflineDownloadStatus.WAITING_WIFI,
                progress = 0.25f,
                bytesDownloaded = 512_000L,
                totalBytes = 2_048_000L,
                retryCount = 1
            )
        )

        val json = OfflineDownloadManager.serializeTasks(original)
        val restored = OfflineDownloadManager.deserializeTasks(json)

        assertEquals(1, restored.size)
        assertEquals("dl_202", restored[0].taskId)
        assertEquals("Acoustic Breeze", restored[0].track.title)
        assertEquals("Openverse", restored[0].sourceName)
        assertEquals(OfflineDownloadStatus.WAITING_WIFI, restored[0].status)
        assertEquals(0.25f, restored[0].progress, 0.001f)
        assertEquals(512_000L, restored[0].bytesDownloaded)
        assertEquals(1, restored[0].retryCount)
    }

    @Test
    fun sourceBadgesAndDownloadedLibraryTabAreClean() {
        assertEquals("Free Music Archive", OfflineDownloadManager.normalizeSourceBadge("fma"))
        assertEquals("Internet Archive", OfflineDownloadManager.normalizeSourceBadge("Archive & Live"))
        assertEquals("Openverse", OfflineDownloadManager.normalizeSourceBadge("Openverse CC"))
        assertEquals("Audius", OfflineDownloadManager.normalizeSourceBadge("Audius Open Audio"))
        assertEquals("My Server", OfflineDownloadManager.normalizeSourceBadge("OpenSubsonic / Navidrome"))
        assertEquals("2.5 MB", OfflineDownloadManager.formatDownloadBytes(2_621_440L))
        assertTrue("LibraryTab must include DOWNLOADED", LibraryTab.DOWNLOADED in LibraryTab.entries)
    }

    @Test
    fun streamingQualityFilterRejectsShortClipsAndReligiousContent() {
        assertFalse(
            "2-second clip must be rejected",
            StreamingQualityFilter.isEligibleStreamingSong(
                title = "Quick Beat",
                artist = "Loop Maker",
                durationMs = 2_000L
            )
        )
        assertFalse(
            "3-second clip must be rejected",
            StreamingQualityFilter.isEligibleStreamingSong(
                title = "Intro Drop",
                artist = "Producer",
                durationMs = 3_000L
            )
        )
        assertFalse(
            "Religious / devotional track must be rejected",
            StreamingQualityFilter.isEligibleStreamingSong(
                title = "Morning Temple Bhajan",
                artist = "Devotional Choir",
                durationMs = 210_000L
            )
        )
        assertFalse(
            "Sermon / Gospel track must be rejected",
            StreamingQualityFilter.isEligibleStreamingSong(
                title = "Sunday Gospel Worship",
                artist = "Church Ensemble",
                durationMs = 240_000L
            )
        )
        assertTrue(
            "Full-length secular song must be accepted",
            StreamingQualityFilter.isEligibleStreamingSong(
                title = "Midnight Skyline",
                artist = "Neon Pulse",
                album = "Night Drive",
                durationMs = 215_000L
            )
        )
    }

    @Test
    fun homeFeaturedStreamingRequiresArtworkFullLengthAndRanksByEngagement() {
        val noArt = LegalCatalogTrack(
            id = "1",
            provider = "Audius",
            title = "Great Song",
            artist = "Indie Band",
            durationMs = 200_000L,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/1/stream",
            artworkUrl = "",
            playCount = 50_000L,
            favoriteCount = 2_000L
        )
        val popularWithArt = noArt.copy(
            id = "2",
            artworkUrl = "https://creatornode.audius.co/art/2.jpg",
            playCount = 45_000L,
            favoriteCount = 1_800L,
            repostCount = 420L
        )
        val quietWithArt = popularWithArt.copy(
            id = "3",
            playCount = 120L,
            favoriteCount = 4L,
            repostCount = 0L
        )

        assertFalse(StreamingQualityFilter.isEligibleHomeFeaturedStreamingTrack(noArt))
        assertTrue(StreamingQualityFilter.isEligibleHomeFeaturedStreamingTrack(popularWithArt))
        assertTrue(
            StreamingQualityFilter.homeCuratedScore(popularWithArt) >
                StreamingQualityFilter.homeCuratedScore(quietWithArt)
        )
        assertEquals(
            "45.0K plays · 1.8K likes",
            StreamingQualityFilter.formatEngagementLabel(45_000L, 1_800L)
        )
        assertTrue(HomeSection.TRENDING_ONLINE in HomeSection.entries)
        assertTrue(AppCustomization().isSectionEnabled(HomeSection.TRENDING_ONLINE))
    }
}
