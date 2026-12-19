package com.prathyushin.musicgallery.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryAudioFilterTest {

    @Test
    fun `rejects offline tracks under 15 seconds and accepts 15 seconds or longer`() {
        assertFalse(LibraryAudioFilter.isValidOfflineTrack(0L, "/storage/emulated/0/Music"))
        assertFalse(LibraryAudioFilter.isValidOfflineTrack(14_999L, "/storage/emulated/0/Music"))
        assertTrue(LibraryAudioFilter.isValidOfflineTrack(15_000L, "/storage/emulated/0/Music"))
        assertTrue(LibraryAudioFilter.isValidOfflineTrack(215_000L, "/storage/emulated/0/Download"))
    }

    @Test
    fun `automatically excludes WhatsApp Telegram social media voice notes and call recordings`() {
        val blockedPaths = listOf(
            "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/202650",
            "/storage/emulated/0/WhatsApp/Media/WhatsApp Audio",
            "/storage/emulated/0/Android/media/org.telegram.messenger/Telegram/Telegram Audio",
            "/storage/emulated/0/Telegram/Telegram Voice",
            "/storage/emulated/0/Android/media/com.instagram.android/audio",
            "/storage/emulated/0/Recordings/Call Recordings",
            "/storage/emulated/0/MIUI/sound_recorder/call_rec",
            "/storage/emulated/0/Ringtones",
            "/storage/emulated/0/Notifications",
            "/storage/emulated/0/Alarms"
        )
        for (path in blockedPaths) {
            assertTrue("Expected excluded: $path", LibraryAudioFilter.isExcludedSocialOrVoiceFolder(path))
            assertFalse("Expected rejected: $path", LibraryAudioFilter.isValidOfflineTrack(180_000L, path))
        }
    }

    @Test
    fun `allows normal music folders`() {
        val allowedPaths = listOf(
            "/storage/emulated/0/Music",
            "/storage/emulated/0/Music/Malayalam Hits",
            "/storage/emulated/0/Download",
            "/storage/emulated/0/Audio/FLAC"
        )
        for (path in allowedPaths) {
            assertFalse("Expected allowed: $path", LibraryAudioFilter.isExcludedSocialOrVoiceFolder(path))
            assertTrue("Expected valid: $path", LibraryAudioFilter.isValidOfflineTrack(180_000L, path))
        }
    }

    @Test
    fun `online tracks reject clips under 15 seconds while allowing live radio and full tracks`() {
        assertTrue(LibraryAudioFilter.isValidOnlineTrack(0L)) // live radio stream
        assertFalse(LibraryAudioFilter.isValidOnlineTrack(1_000L))
        assertFalse(LibraryAudioFilter.isValidOnlineTrack(14_999L))
        assertTrue(LibraryAudioFilter.isValidOnlineTrack(15_000L))
        assertTrue(LibraryAudioFilter.isValidOnlineTrack(240_000L))
    }

    @Test
    fun `identifies stream tracks by negative id or http url`() {
        assertTrue(LibraryAudioFilter.isStreamTrack(-12345L, null))
        assertTrue(LibraryAudioFilter.isStreamTrack(42L, "https://stream.example.org/track.mp3"))
        assertFalse(LibraryAudioFilter.isStreamTrack(42L, "content://media/external/audio/media/42"))
    }
}
