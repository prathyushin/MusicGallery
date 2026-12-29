package com.prathyushin.musicgallery.playback

import com.prathyushin.musicgallery.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartAudioOutputEngineTest {

    @Test
    fun classifyBluetoothName_distinguishesEarbudsSpeakersAndCarAudio() {
        assertEquals(
            AudioOutputCategory.EARBUDS_HEADPHONES,
            SmartAudioOutputEngine.classifyBluetoothName("AirPods Pro")
        )
        assertEquals(
            AudioOutputCategory.EARBUDS_HEADPHONES,
            SmartAudioOutputEngine.classifyBluetoothName("OnePlus Buds 3")
        )
        assertEquals(
            AudioOutputCategory.BLUETOOTH_SPEAKER,
            SmartAudioOutputEngine.classifyBluetoothName("JBL Flip 6")
        )
        assertEquals(
            AudioOutputCategory.BLUETOOTH_SPEAKER,
            SmartAudioOutputEngine.classifyBluetoothName("Marshall Emberton II")
        )
        assertEquals(
            AudioOutputCategory.CAR_AUDIO,
            SmartAudioOutputEngine.classifyBluetoothName("Suzuki SmartPlay")
        )
        assertEquals(
            AudioOutputCategory.CAR_AUDIO,
            SmartAudioOutputEngine.classifyBluetoothName("Hyundai BT Audio")
        )
    }

    @Test
    fun outputVibeAffinityBoost_rewardsContextMatchedTracks() {
        val upbeatTrack = Track(
            id = 1L,
            title = "High Energy Party Dance Mix",
            artist = "DJ Pulse",
            album = "Club",
            durationMs = 210_000L,
            contentUri = "content://media/1",
            albumId = 1L
        )
        assertTrue(
            SmartAudioOutputEngine.outputVibeAffinityBoost(upbeatTrack, AudioOutputCategory.BLUETOOTH_SPEAKER) > 0.0
        )
    }
}
