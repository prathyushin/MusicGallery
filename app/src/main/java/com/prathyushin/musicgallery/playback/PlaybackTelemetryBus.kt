package com.prathyushin.musicgallery.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared reactive telemetry bus synchronized directly from MusicPlaybackService:
 * - livePeakAmplitude: real-time PCM peak from TeeAudioProcessor (0f..1f)
 * - liveIcyTitle: live ICY stream title from Internet Radio / HLS streams
 * - liveAudioStats: real-time codec, sample rate, bitrate, channels, and bit depth from ExoPlayer
 */
object PlaybackTelemetryBus {
    private val _livePeakAmplitude = MutableStateFlow(0f)
    val livePeakAmplitude: StateFlow<Float> = _livePeakAmplitude.asStateFlow()

    private val _liveIcyTitle = MutableStateFlow<String?>(null)
    val liveIcyTitle: StateFlow<String?> = _liveIcyTitle.asStateFlow()

    private val _liveAudioStats = MutableStateFlow<AudioStats?>(null)
    val liveAudioStats: StateFlow<AudioStats?> = _liveAudioStats.asStateFlow()

    fun updatePeakAmplitude(amplitude: Float) {
        _livePeakAmplitude.value = amplitude.coerceIn(0f, 1f)
    }

    fun updateIcyTitle(title: String?) {
        _liveIcyTitle.value = title?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun updateAudioStats(stats: AudioStats?) {
        _liveAudioStats.value = stats
    }

    fun reset() {
        _livePeakAmplitude.value = 0f
        _liveIcyTitle.value = null
        _liveAudioStats.value = null
    }
}
