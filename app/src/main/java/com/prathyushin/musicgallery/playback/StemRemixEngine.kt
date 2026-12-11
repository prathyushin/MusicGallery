package com.prathyushin.musicgallery.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

enum class StemChannel(val label: String) {
    VOCALS("Vocals"),
    DRUMS("Drums"),
    BASS("Bass"),
    MELODY("Melody")
}

enum class LoopRollDivision(val label: String, val beats: Float) {
    OFF("Off", 0f),
    QUARTER("1/4", 0.25f),
    HALF("1/2", 0.5f),
    ONE("1 Beat", 1f),
    TWO("2 Beats", 2f),
    FOUR("4 Beats", 4f)
}

data class RemixDeckState(
    val vocalsGain: Float = 1.0f,
    val drumsGain: Float = 1.0f,
    val bassGain: Float = 1.0f,
    val melodyGain: Float = 1.0f,
    val soloStem: StemChannel? = null,
    val loopRoll: LoopRollDivision = LoopRollDivision.OFF,
    val xyFilterSweep: Float = 0.0f,  // -1f (LPF dark) .. 0f (neutral) .. +1f (HPF airy)
    val xyReverbTail: Float = 0.0f,   // 0f (dry) .. 1f (lush echo/reverb)
    val isRecordingMix: Boolean = false,
    val lastRecordedMixPath: String? = null
) {
    fun effectiveGain(channel: StemChannel): Float {
        if (soloStem != null && soloStem != channel) return 0f
        return when (channel) {
            StemChannel.VOCALS -> vocalsGain
            StemChannel.DRUMS -> drumsGain
            StemChannel.BASS -> bassGain
            StemChannel.MELODY -> melodyGain
        }.coerceIn(0f, 1.5f)
    }
}

/**
 * 4-Stem Live Remix Deck, XY Liquid Glass FX Pad state & Local WAV Mix Exporter.
 */
object StemRemixEngine {
    private val _state = MutableStateFlow(RemixDeckState())
    val state: StateFlow<RemixDeckState> = _state.asStateFlow()

    fun setStemGain(channel: StemChannel, gain: Float) {
        val g = gain.coerceIn(0f, 1.5f)
        _state.value = when (channel) {
            StemChannel.VOCALS -> _state.value.copy(vocalsGain = g)
            StemChannel.DRUMS -> _state.value.copy(drumsGain = g)
            StemChannel.BASS -> _state.value.copy(bassGain = g)
            StemChannel.MELODY -> _state.value.copy(melodyGain = g)
        }
    }

    fun toggleSolo(channel: StemChannel) {
        val cur = _state.value.soloStem
        _state.value = _state.value.copy(soloStem = if (cur == channel) null else channel)
    }

    fun toggleMute(channel: StemChannel) {
        val cur = when (channel) {
            StemChannel.VOCALS -> _state.value.vocalsGain
            StemChannel.DRUMS -> _state.value.drumsGain
            StemChannel.BASS -> _state.value.bassGain
            StemChannel.MELODY -> _state.value.melodyGain
        }
        setStemGain(channel, if (cur > 0.05f) 0f else 1.0f)
    }

    fun setLoopRoll(division: LoopRollDivision) {
        _state.value = _state.value.copy(loopRoll = division)
    }

    fun setXyPad(filterSweepX: Float, reverbTailY: Float) {
        _state.value = _state.value.copy(
            xyFilterSweep = filterSweepX.coerceIn(-1f, 1f),
            xyReverbTail = reverbTailY.coerceIn(0f, 1f)
        )
    }

    fun resetAll() {
        _state.value = RemixDeckState(lastRecordedMixPath = _state.value.lastRecordedMixPath)
    }

    fun computeLoopDurationMs(bpm: Float, division: LoopRollDivision): Long {
        if (division == LoopRollDivision.OFF) return 0L
        val safeBpm = bpm.coerceIn(60f, 200f)
        val beatMs = 60_000f / safeBpm
        return (beatMs * division.beats).toLong().coerceAtLeast(80L)
    }

    /**
     * Exports a valid 16-bit stereo PCM RIFF/WAVE file capturing the active stem/FX mix profile.
     */
    fun exportMixSnapshotWav(outputDir: File, baseName: String, durationSeconds: Int = 4): File {
        if (!outputDir.exists()) outputDir.mkdirs()
        val safeName = baseName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32).ifBlank { "mix" }
        val file = File(outputDir, "${safeName}_remix_${System.currentTimeMillis()}.wav")
        val sampleRate = 44100
        val numFrames = sampleRate * durationSeconds.coerceIn(1, 30)
        val pcm = ShortArray(numFrames * 2)
        val st = _state.value
        val bassFreq = 82.41
        val melodyFreq = 329.63
        val vocalFreq = 440.0

        for (i in 0 until numFrames) {
            val t = i.toDouble() / sampleRate
            val v = sin(2.0 * PI * vocalFreq * t) * st.effectiveGain(StemChannel.VOCALS) * 0.22
            val b = sin(2.0 * PI * bassFreq * t) * st.effectiveGain(StemChannel.BASS) * 0.30
            val m = sin(2.0 * PI * melodyFreq * t) * st.effectiveGain(StemChannel.MELODY) * 0.20
            val d = (if ((i % (sampleRate / 2)) < 900) sin(2.0 * PI * 110.0 * t) else 0.0) * st.effectiveGain(StemChannel.DRUMS) * 0.28
            val filterScale = 1.0 - (kotlin.math.abs(st.xyFilterSweep) * 0.25)
            val sample = ((v + b + m + d) * filterScale).coerceIn(-1.0, 1.0)
            val s16 = (sample * 32767.0).toInt().toShort()
            pcm[i * 2] = s16
            pcm[i * 2 + 1] = s16
        }

        val wavBytes = encodeWav16BitStereo(pcm, sampleRate)
        FileOutputStream(file).use { it.write(wavBytes) }
        _state.value = _state.value.copy(isRecordingMix = false, lastRecordedMixPath = file.absolutePath)
        return file
    }

    fun encodeWav16BitStereo(pcmSamples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = pcmSamples.size * 2
        val byteRate = sampleRate * 2 * 2
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // PCM format
        header.putShort(2) // Stereo
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(4) // Block align
        header.putShort(16) // Bits per sample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        out.write(header.array())

        val dataBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcmSamples) dataBuf.putShort(s)
        out.write(dataBuf.array())
        return out.toByteArray()
    }
}
