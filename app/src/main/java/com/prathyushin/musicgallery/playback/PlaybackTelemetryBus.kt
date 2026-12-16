package com.prathyushin.musicgallery.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared reactive telemetry bus synchronized directly from MusicPlaybackService:
 * - livePeakAmplitude: real-time PCM peak from TeeAudioProcessor (0f..1f)
 * - liveIcyTitle: live ICY stream title from Internet Radio / HLS streams
 */
object PlaybackTelemetryBus {
    private val _livePeakAmplitude = MutableStateFlow(0f)
    val livePeakAmplitude: StateFlow<Float> = _livePeakAmplitude.asStateFlow()

    private val _liveIcyTitle = MutableStateFlow<String?>(null)
    val liveIcyTitle: StateFlow<String?> = _liveIcyTitle.asStateFlow()

    fun updatePeakAmplitude(amplitude: Float) {
        _livePeakAmplitude.value = amplitude.coerceIn(0f, 1f)
    }

    fun updateIcyTitle(title: String?) {
        _liveIcyTitle.value = title?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun reset() {
        _livePeakAmplitude.value = 0f
        _liveIcyTitle.value = null
    }
}
