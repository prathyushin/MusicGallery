package com.prathyushin.musicgallery.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer

data class EqBandState(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int
)

data class AudioEffectsState(
    val enabled: Boolean = false,
    val presetIndex: Int = 0,
    val presetNames: List<String> = listOf("Flat", "Bass Boost", "Pop", "Rock", "Jazz", "Classical", "Vocal", "Custom"),
    val bands: List<EqBandState> = emptyList(),
    val minBandLevelMb: Int = -1500,
    val maxBandLevelMb: Int = 1500,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val crossfadeSeconds: Int = 0
)

class AudioEffectsEngine {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var attachedSessionId: Int = 0

    var state: AudioEffectsState = AudioEffectsState()
        private set

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId
        runCatching {
            val eq = Equalizer(0, audioSessionId).apply { enabled = state.enabled }
            val bandCount = eq.numberOfBands.toInt().coerceAtMost(8)
            val range = eq.bandLevelRange
            val minMb = range.getOrNull(0)?.toInt() ?: -1500
            val maxMb = range.getOrNull(1)?.toInt() ?: 1500
            val bands = List(bandCount) { idx ->
                val band = idx.toShort()
                val existing = state.bands.getOrNull(idx)?.levelMb ?: eq.getBandLevel(band).toInt()
                val clamped = existing.coerceIn(minMb, maxMb)
                eq.setBandLevel(band, clamped.toShort())
                EqBandState(
                    index = idx,
                    centerFreqHz = eq.getCenterFreq(band) / 1000,
                    levelMb = clamped
                )
            }
            equalizer = eq

            bassBoost = runCatching {
                BassBoost(0, audioSessionId).apply {
                    enabled = state.enabled && state.bassBoostStrength > 0
                    if (strengthSupported) {
                        setStrength(state.bassBoostStrength.coerceIn(0, 1000).toShort())
                    }
                }
            }.getOrNull()

            virtualizer = runCatching {
                Virtualizer(0, audioSessionId).apply {
                    enabled = state.enabled && state.virtualizerStrength > 0
                    if (strengthSupported) {
                        setStrength(state.virtualizerStrength.coerceIn(0, 1000).toShort())
                    }
                }
            }.getOrNull()

            state = state.copy(
                bands = bands,
                minBandLevelMb = minMb,
                maxBandLevelMb = maxMb
            )
        }
    }

    fun setEnabled(enabled: Boolean) {
        state = state.copy(enabled = enabled)
        runCatching { equalizer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled && state.bassBoostStrength > 0 }
        runCatching { virtualizer?.enabled = enabled && state.virtualizerStrength > 0 }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val clamped = levelMb.coerceIn(state.minBandLevelMb, state.maxBandLevelMb)
        runCatching { equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort()) }
        val updated = state.bands.map {
            if (it.index == bandIndex) it.copy(levelMb = clamped) else it
        }
        state = state.copy(
            bands = updated,
            presetIndex = state.presetNames.lastIndex
        )
    }

    fun applyPreset(presetIndex: Int) {
        val curves = mapOf(
            0 to listOf(0, 0, 0, 0, 0),
            1 to listOf(650, 450, 100, 0, 100),
            2 to listOf(-150, 250, 450, 200, -100),
            3 to listOf(500, 300, -100, 350, 550),
            4 to listOf(350, 200, -150, 250, 400),
            5 to listOf(450, 300, -50, 300, 500),
            6 to listOf(-200, 100, 500, 400, 100)
        )
        val curve = curves[presetIndex] ?: return
        val updatedBands = state.bands.mapIndexed { idx, band ->
            val target = curve.getOrElse(idx) { 0 }.coerceIn(state.minBandLevelMb, state.maxBandLevelMb)
            runCatching { equalizer?.setBandLevel(idx.toShort(), target.toShort()) }
            band.copy(levelMb = target)
        }
        state = state.copy(presetIndex = presetIndex, bands = updatedBands)
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        state = state.copy(bassBoostStrength = clamped)
        runCatching {
            bassBoost?.enabled = state.enabled && clamped > 0
            if (bassBoost?.strengthSupported == true) {
                bassBoost?.setStrength(clamped.toShort())
            }
        }
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        state = state.copy(virtualizerStrength = clamped)
        runCatching {
            virtualizer?.enabled = state.enabled && clamped > 0
            if (virtualizer?.strengthSupported == true) {
                virtualizer?.setStrength(clamped.toShort())
            }
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        state = state.copy(crossfadeSeconds = seconds.coerceIn(0, 12))
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        attachedSessionId = 0
    }
}
