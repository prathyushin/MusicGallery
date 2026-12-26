package com.prathyushin.musicgallery.data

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
            store.addSource(id, "LOCAL", "content://media/1")
            assertFalse(store.playlist(1L).single().isGhost)
            assertEquals(id, store.upsert(rows[0]))
        }
    }
}
