package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackResolverStoreTest {

    private fun localTrack(id: Long, title: String, artist: String, album: String = "Album"): Track =
        Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            albumId = id,
            durationMs = 210_000L,
            contentUri = "content://media/external/audio/media/$id",
            filePath = "/storage/emulated/0/Music/$id.flac"
        )

    @Test
    fun versionsStayDistinct() {
        assertNotEquals(
            TrackResolverStore.identityKey("Song", "A"),
            TrackResolverStore.identityKey("Song (Live)", "A")
        )
    }

    @Test
    fun migrationIsRepeatableAndGhostUpgradesInPlace() {
        TrackResolverStore(RuntimeEnvironment.getApplication(), null).use { store ->
            val rows = listOf(ImportRow("പ്രണയം", "A", null))
            store.migrateWanted(rows)
            store.migrateWanted(rows)
            val id = store.allTracks().single().id
            store.setPlaylistEntry(1L, 0, id)
            assertTrue(store.playlist(1L).single().isGhost)
            store.addSource(id, TrackResolverStore.SOURCE_LOCAL, "content://media/1")
            assertFalse(store.playlist(1L).single().isGhost)
            assertEquals(id, store.upsert(rows[0]))
        }
    }

    @Test
    fun autoFulfillFromLocalUpgradesIndicAndLatinGhostsInPlace() {
        TrackResolverStore(RuntimeEnvironment.getApplication(), null).use { store ->
            val malayalamId = store.upsert(ImportRow("പ്രണയം", "Vidyasagar", "Classic"))
            val latinId = store.upsert(ImportRow("Midnight Rain (Remastered)", "Taylor Swift", "Midnights"))
            val stillMissingId = store.upsert(ImportRow("Unheard Demo", "Indie Band", null))
            store.recordPlaylistEntries(42L, listOf(malayalamId, latinId, stillMissingId))

            assertEquals(3, store.ghostTracks().size)

            val fulfilled = store.autoFulfillFromLocal(
                listOf(
                    localTrack(101L, "പ്രണയം", "Vidyasagar"),
                    localTrack(102L, "Midnight Rain", "Taylor Swift")
                )
            )

            assertEquals(2, fulfilled.size)
            assertEquals(listOf(stillMissingId), store.ghostTracks().map { it.id })

            val playlist = store.playlist(42L)
            assertEquals(listOf(malayalamId, latinId, stillMissingId), playlist.map { it.id })
            assertFalse(playlist[0].isGhost)
            assertFalse(playlist[1].isGhost)
            assertTrue(playlist[2].isGhost)
            assertEquals(
                "content://media/external/audio/media/101",
                store.sourcesFor(malayalamId).single().uri
            )
        }
    }

    @Test
    fun clearGhostsRemovesOnlyUnresolvedTracks() {
        TrackResolverStore(RuntimeEnvironment.getApplication(), null).use { store ->
            val resolvedId = store.upsert(ImportRow("Resolved Track", "Artist A", null))
            val ghostId = store.upsert(ImportRow("Ghost Track", "Artist B", null))
            store.addSource(resolvedId, TrackResolverStore.SOURCE_CC_CATALOG, "https://archive.org/download/demo/1.mp3")
            store.recordPlaylistEntries(7L, listOf(resolvedId, ghostId))

            val deleted = store.clearGhosts()
            assertEquals(1, deleted)
            assertTrue(store.ghostTracks().isEmpty())
            assertEquals(listOf(resolvedId), store.allTracks().map { it.id })
            assertEquals(listOf(resolvedId), store.playlist(7L).map { it.id })
        }
    }
}
