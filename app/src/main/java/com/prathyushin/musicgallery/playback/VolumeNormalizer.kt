package com.prathyushin.musicgallery.playback

import kotlin.math.pow

object VolumeNormalizer {
    private const val TARGET_RMS_DB = -14.0f
    private const val MIN_GAIN = 0.45f
    private const val MAX_GAIN = 1.0f

    /**
     * Converts a track's measured RMS loudness (in dBFS) into a gentle attenuation factor
     * so loud masters and quiet acoustic tracks play at a consistent perceived level.
     */
    fun computeGainForRmsDb(rmsDb: Float?): Float {
        if (rmsDb == null || rmsDb.isNaN() || rmsDb.isInfinite()) return 1.0f
        val deltaDb = TARGET_RMS_DB - rmsDb
        val linear = 10.0.pow((deltaDb / 20.0)).toFloat()
        return linear.coerceIn(MIN_GAIN, MAX_GAIN)
    }
}
