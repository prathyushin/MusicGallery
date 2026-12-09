package com.prathyushin.musicgallery.playback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class AmbientSoundMode(val label: String, val subtitle: String) {
    OFF("Off", "Pure music only"),
    MONSOON_RAIN("Monsoon Rain", "Soft rainfall & subtle drops"),
    OCEAN_WAVES("Ocean Waves", "Slow rolling coastal surf"),
    FIREPLACE("Warm Fireplace", "Cozy low crackle & warmth"),
    BROWN_NOISE("Deep Focus Noise", "Smooth brown-noise blanket")
}

object AmbientSoundscapeEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var audioJob: Job? = null

    private val _mode = MutableStateFlow(AmbientSoundMode.OFF)
    val mode: StateFlow<AmbientSoundMode> = _mode.asStateFlow()

    private val _volume = MutableStateFlow(0.32f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    @Volatile
    private var currentVolume = 0.32f

    fun setMode(newMode: AmbientSoundMode) {
        if (_mode.value == newMode) return
        _mode.value = newMode
        if (newMode == AmbientSoundMode.OFF) {
            stop()
        } else {
            start(newMode)
        }
    }

    fun setVolume(vol: Float) {
        val clamped = vol.coerceIn(0.05f, 1.0f)
        currentVolume = clamped
        _volume.value = clamped
    }

    fun stop() {
        audioJob?.cancel()
        audioJob = null
        _mode.value = AmbientSoundMode.OFF
    }

    private fun start(mode: AmbientSoundMode) {
        audioJob?.cancel()
        audioJob = scope.launch {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val buffer = ShortArray(1024)
            var brown = 0.0
            var pink = 0.0
            var lfoPhase = 0.0
            val rng = Random(System.currentTimeMillis())

            try {
                track.play()
                while (isActive) {
                    val gain = currentVolume * 0.45f
                    for (i in buffer.indices) {
                        val white = rng.nextDouble() * 2.0 - 1.0
                        brown = (brown + 0.03 * white).coerceIn(-1.0, 1.0)
                        pink = pink * 0.92 + white * 0.08

                        val sample = when (mode) {
                            AmbientSoundMode.MONSOON_RAIN -> {
                                val drop = if (rng.nextInt(900) == 0) (rng.nextDouble() - 0.5) * 0.9 else 0.0
                                (pink * 0.65 + brown * 0.35 + drop) * gain
                            }
                            AmbientSoundMode.OCEAN_WAVES -> {
                                lfoPhase += (2.0 * PI * 0.11) / sampleRate
                                val waveEnv = 0.35 + 0.65 * ((sin(lfoPhase) + 1.0) * 0.5)
                                (brown * 0.8 + pink * 0.25) * waveEnv * gain
                            }
                            AmbientSoundMode.FIREPLACE -> {
                                val crackle = if (rng.nextInt(1400) == 0) (rng.nextDouble() - 0.3) * 1.2 else 0.0
                                (brown * 0.75 + crackle) * gain
                            }
                            AmbientSoundMode.BROWN_NOISE -> {
                                brown * gain
                            }
                            AmbientSoundMode.OFF -> 0.0
                        }
                        buffer[i] = (sample.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
                    }
                    track.write(buffer, 0, buffer.size)
                }
            } finally {
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }
}
