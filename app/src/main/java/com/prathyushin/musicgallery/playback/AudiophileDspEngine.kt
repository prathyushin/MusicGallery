package com.prathyushin.musicgallery.playback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class EarSide { LEFT, RIGHT }

data class EarCalibrationPoint(
    val freqHz: Int,
    val leftThresholdDb: Float,  // 0f (acute) .. 30f (mild attenuation)
    val rightThresholdDb: Float
)

data class PersonalizedEqProfile(
    val points: List<EarCalibrationPoint>,
    val bandGainDb: Map<Int, Float>, // freqHz -> recommended compensation dB (-6..+6)
    val balanceOffset: Float         // -0.25f (left boost) .. +0.25f (right boost)
)

enum class BuiltInIrProfile(val label: String, val subtitle: String, val decaySeconds: Float, val damping: Float) {
    BYPASS("Bypass", "Direct bit-transparent output", 0f, 1f),
    NEARFIELD_MONITOR("Nearfield Studio", "Tight, neutral reference room", 0.12f, 0.85f),
    WARM_TUBE_AMP("Warm Tube Amp", "Even-order harmonic warmth", 0.08f, 0.72f),
    CONCERT_HALL("Symphony Hall", "Lush 1.4s acoustic reflections", 1.40f, 0.45f),
    VINTAGE_CLUB("Jazz Club", "Intimate wood-paneled stage", 0.48f, 0.62f)
}

sealed interface MidiAction {
    data object TogglePlayPause : MidiAction
    data object NextTrack : MidiAction
    data object PrevTrack : MidiAction
    data class SetXyFilter(val normalizedX: Float) : MidiAction
    data class SetXyReverb(val normalizedY: Float) : MidiAction
    data class ToggleStemMute(val stem: StemChannel) : MidiAction
}

/**
 * Audiophile DSP Engine:
 * 1) Stereo Hearing & Ear-Canal Sweep Test (Left/Right independently) -> Personalized EQ Curve
 * 2) Pure-Kotlin .wav Impulse Response (IR) Convolution Engine + Built-in Studio Profiles
 * 3) Plug-and-play USB / Bluetooth MIDI Controller message parser
 */
object AudiophileDspEngine {
    val CALIBRATION_FREQUENCIES = listOf(250, 500, 1000, 2000, 4000, 8000)

    /** Plays a clean 650ms stereo sine-wave calibration tone isolated to the left or right ear. */
    suspend fun playCalibrationTone(
        freqHz: Int,
        ear: EarSide,
        levelLinear: Float = 0.25f,
        durationMs: Int = 650
    ) = withContext(Dispatchers.Default) {
        val sampleRate = 44100
        val frames = (sampleRate * durationMs) / 1000
        val pcm = ShortArray(frames * 2)
        val gain = levelLinear.coerceIn(0.02f, 0.65f)
        val fadeSamples = (sampleRate * 0.025).toInt().coerceAtLeast(1)

        for (i in 0 until frames) {
            val env = when {
                i < fadeSamples -> i.toFloat() / fadeSamples
                i > frames - fadeSamples -> (frames - i).toFloat() / fadeSamples
                else -> 1f
            }
            val s = (sin(2.0 * PI * freqHz * i / sampleRate) * gain * env * 32767.0).toInt().toShort()
            pcm[i * 2] = if (ear == EarSide.LEFT) s else 0
            pcm[i * 2 + 1] = if (ear == EarSide.RIGHT) s else 0
        }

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
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            kotlinx.coroutines.delay(durationMs.toLong() + 50L)
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
        }
    }

    /**
     * Converts independent Left/Right ear hearing thresholds into a safe, musical
     * personalized Parametric EQ compensation curve (-6dB..+6dB) and L/R stereo balance offset.
     */
    fun computePersonalizedEq(points: List<EarCalibrationPoint>): PersonalizedEqProfile {
        if (points.isEmpty()) {
            return PersonalizedEqProfile(emptyList(), emptyMap(), 0f)
        }
        val avgThresholds = points.map { (it.leftThresholdDb + it.rightThresholdDb) * 0.5f }
        val baseline = avgThresholds.average().toFloat()
        val gains = points.associate { pt ->
            val meanPt = (pt.leftThresholdDb + pt.rightThresholdDb) * 0.5f
            val delta = ((meanPt - baseline) * 0.45f).coerceIn(-6.0f, 6.0f)
            pt.freqHz to delta
        }
        val leftMean = points.map { it.leftThresholdDb }.average().toFloat()
        val rightMean = points.map { it.rightThresholdDb }.average().toFloat()
        // Positive balanceOffset shifts slightly toward right ear if right threshold is higher
        val balance = ((rightMean - leftMean) / 40f).coerceIn(-0.25f, 0.25f)
        return PersonalizedEqProfile(points = points, bandGainDb = gains, balanceOffset = balance)
    }

    /** Generates a normalized synthetic impulse response kernel for built-in acoustic rooms. */
    fun generateBuiltInIrKernel(profile: BuiltInIrProfile, kernelSize: Int = 256): FloatArray {
        if (profile == BuiltInIrProfile.BYPASS || kernelSize <= 1) return floatArrayOf(1f)
        val ir = FloatArray(kernelSize)
        ir[0] = 1.0f
        val decayRate = (1.0 / (profile.decaySeconds.coerceAtLeast(0.05f) * 20.0)).toFloat()
        for (i in 1 until kernelSize) {
            val env = exp((-i * decayRate).toDouble()).toFloat()
            val mod = sin(i * (1.0 - profile.damping) * 0.65).toFloat()
            ir[i] = env * mod * 0.28f
        }
        return normalizeKernel(ir)
    }

    /** Parses a 16-bit PCM .wav file into a normalized impulse response kernel (max 512 taps). */
    fun loadWavIrKernel(file: File, maxTaps: Int = 512): FloatArray? {
        if (!file.exists() || file.length() < 44L) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.size < 44) return null
        val header = String(bytes, 0, 4, Charsets.US_ASCII)
        if (header != "RIFF") return null
        val dataBytes = bytes.size - 44
        val sampleCount = (dataBytes / 2).coerceAtMost(maxTaps)
        if (sampleCount <= 0) return null
        val buf = ByteBuffer.wrap(bytes, 44, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        val taps = FloatArray(sampleCount) { buf.short / 32768f }
        return normalizeKernel(taps)
    }

    /** Performs clean time-domain FIR convolution with wet/dry blend. */
    fun convolveMono(input: FloatArray, kernel: FloatArray, wetMix: Float = 0.35f): FloatArray {
        if (input.isEmpty() || kernel.isEmpty()) return input
        val wet = wetMix.coerceIn(0f, 1f)
        val dry = 1f - wet
        val out = FloatArray(input.size)
        for (i in input.indices) {
            var acc = 0f
            val limit = minOf(i + 1, kernel.size)
            for (k in 0 until limit) {
                acc += input[i - k] * kernel[k]
            }
            out[i] = (input[i] * dry + acc * wet).coerceIn(-1f, 1f)
        }
        return out
    }

    private fun normalizeKernel(ir: FloatArray): FloatArray {
        var energy = 0f
        for (v in ir) energy += kotlin.math.abs(v)
        if (energy <= 1e-6f) return floatArrayOf(1f)
        return FloatArray(ir.size) { ir[it] / energy }
    }

    /**
     * Parses standard 3-byte USB/Bluetooth MIDI messages into Music Gallery transport/remix actions.
     * - Note On (0x90..0x9F, velocity > 0): 36=Play/Pause, 37=Prev, 38=Next, 40..43=Stem Mutes
     * - Control Change (0xB0..0xBF): CC 1/16=XY Filter Sweep, CC 2/17=XY Reverb Tail
     */
    fun parseMidiMessage(bytes: ByteArray): MidiAction? {
        if (bytes.size < 3) return null
        val status = bytes[0].toInt() and 0xF0
        val data1 = bytes[1].toInt() and 0x7F
        val data2 = bytes[2].toInt() and 0x7F

        return when (status) {
            0x90 -> {
                if (data2 == 0) return null
                when (data1) {
                    36 -> MidiAction.TogglePlayPause
                    37 -> MidiAction.PrevTrack
                    38 -> MidiAction.NextTrack
                    40 -> MidiAction.ToggleStemMute(StemChannel.VOCALS)
                    41 -> MidiAction.ToggleStemMute(StemChannel.DRUMS)
                    42 -> MidiAction.ToggleStemMute(StemChannel.BASS)
                    43 -> MidiAction.ToggleStemMute(StemChannel.MELODY)
                    else -> null
                }
            }
            0xB0 -> {
                val norm = data2 / 127f
                when (data1) {
                    1, 16 -> MidiAction.SetXyFilter(norm * 2f - 1f)
                    2, 17 -> MidiAction.SetXyReverb(norm)
                    else -> null
                }
            }
            else -> null
        }
    }
}
