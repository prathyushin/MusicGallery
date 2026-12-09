package com.prathyushin.musicgallery.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeNormalizerTest {

    @Test
    fun attenuatesLoudTracksAndCapsQuietTracksAtUnity() {
        val loudGain = VolumeNormalizer.computeGainForRmsDb(-6.0f)
        val quietGain = VolumeNormalizer.computeGainForRmsDb(-22.0f)
        val unknownGain = VolumeNormalizer.computeGainForRmsDb(null)

        assertTrue(loudGain in 0.45f..0.60f)
        assertEquals(1.0f, quietGain, 0.001f)
        assertEquals(1.0f, unknownGain, 0.001f)
    }

    @Test
    fun clampsExtremeLoudnessToMinimumFloor() {
        val extremeGain = VolumeNormalizer.computeGainForRmsDb(0.0f)
        assertEquals(0.45f, extremeGain, 0.001f)
    }
}
