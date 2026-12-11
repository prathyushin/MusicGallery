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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class SpatialOrbType(val label: String, val colorHex: Long) {
    MONSOON_RAIN("Monsoon Rain", 0xFF38BDF8),
    FIREPLACE("Fireplace", 0xFFF97316),
    VINYL_CRACKLE("Vinyl Crackle", 0xFFEAB308),
    DISTANT_TRAIN("Distant Train", 0xFFA855F7),
    COZY_CAFE("Cozy Cafe", 0xFF34D399)
}

data class SpatialAmbientOrb(
    val type: SpatialOrbType,
    val x: Float, // -1f (far left) .. +1f (far right)
    val y: Float, // -1f (front) .. +1f (behind)
    val enabled: Boolean = false
)

/**
 * 2D Binaural Spatial Ambient Soundscape Stage.
 * Renders up to 5 simultaneous procedural sound orbs in real stereo PCM:
 * distance from center controls volume, horizontal X controls equal-power L/R panning.
 */
object SpatialAmbientStageEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var renderJob: Job? = null

    private val _orbs = MutableStateFlow(defaultOrbs())
    val orbs: StateFlow<List<SpatialAmbientOrb>> = _orbs.asStateFlow()

    @Volatile
    private var snapshotOrbs: List<SpatialAmbientOrb> = _orbs.value

    fun defaultOrbs(): List<SpatialAmbientOrb> = listOf(
        SpatialAmbientOrb(SpatialOrbType.MONSOON_RAIN, x = -0.55f, y = -0.45f, enabled = false),
        SpatialAmbientOrb(SpatialOrbType.FIREPLACE, x = 0.50f, y = -0.35f, enabled = false),
        SpatialAmbientOrb(SpatialOrbType.VINYL_CRACKLE, x = -0.35f, y = 0.50f, enabled = false),
        SpatialAmbientOrb(SpatialOrbType.DISTANT_TRAIN, x = 0.65f, y = 0.55f, enabled = false),
        SpatialAmbientOrb(SpatialOrbType.COZY_CAFE, x = 0.0f, y = -0.70f, enabled = false)
    )

    fun toggleOrb(type: SpatialOrbType) {
        updateOrbs { list ->
            list.map { if (it.type == type) it.copy(enabled = !it.enabled) else it }
        }
    }

    fun moveOrb(type: SpatialOrbType, x: Float, y: Float) {
        val cx = x.coerceIn(-1f, 1f)
        val cy = y.coerceIn(-1f, 1f)
        updateOrbs { list ->
            list.map { if (it.type == type) it.copy(x = cx, y = cy, enabled = true) else it }
        }
    }

    fun stopAll() {
        updateOrbs { list -> list.map { it.copy(enabled = false) } }
    }

    private fun updateOrbs(transform: (List<SpatialAmbientOrb>) -> List<SpatialAmbientOrb>) {
        val updated = transform(_orbs.value)
        _orbs.value = updated
        snapshotOrbs = updated
        if (updated.any { it.enabled }) {
            ensureRunning()
        } else {
            renderJob?.cancel()
            renderJob = null
        }
    }

    /** Equal-power stereo panning + radial distance attenuation for a 2D orb position. */
    fun computeStereoGains(x: Float, y: Float): Pair<Float, Float> {
        val dist = hypot(x.toDouble(), y.toDouble()).toFloat().coerceIn(0f, 1.42f)
        val proximityGain = (1f - (dist / 1.45f)).coerceIn(0.08f, 1f)
        val panNorm = ((x.coerceIn(-1f, 1f) + 1f) * 0.5f) // 0 = left, 1 = right
        val angle = panNorm * (PI / 2.0)
        val left = (cos(angle) * proximityGain).toFloat()
        val right = (sin(angle) * proximityGain).toFloat()
        return left to right
    }

    private fun ensureRunning() {
        if (renderJob?.isActive == true) return
        renderJob = scope.launch {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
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
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val frames = 512
            val stereoBuf = ShortArray(frames * 2)
            val rng = Random(System.currentTimeMillis())
            var brown = 0.0
            var pink = 0.0
            var trainPhase = 0.0
            var cafeMod = 0.0

            try {
                track.play()
                while (isActive) {
                    val active = snapshotOrbs.filter { it.enabled }
                    if (active.isEmpty()) break
                    val gains = active.map { it.type to computeStereoGains(it.x, it.y) }

                    for (f in 0 until frames) {
                        val white = rng.nextDouble() * 2.0 - 1.0
                        brown = (brown + 0.03 * white).coerceIn(-1.0, 1.0)
                        pink = pink * 0.91 + white * 0.09
                        trainPhase += (2.0 * PI * 1.6) / sampleRate
                        cafeMod += (2.0 * PI * 0.35) / sampleRate

                        var mixL = 0.0
                        var mixR = 0.0

                        for ((type, lr) in gains) {
                            val raw = when (type) {
                                SpatialOrbType.MONSOON_RAIN -> {
                                    val drop = if (rng.nextInt(850) == 0) (rng.nextDouble() - 0.5) * 0.85 else 0.0
                                    pink * 0.65 + brown * 0.3 + drop
                                }
                                SpatialOrbType.FIREPLACE -> {
                                    val pop = if (rng.nextInt(1300) == 0) (rng.nextDouble() - 0.25) * 1.1 else 0.0
                                    brown * 0.7 + pop
                                }
                                SpatialOrbType.VINYL_CRACKLE -> {
                                    val tick = if (rng.nextInt(520) == 0) (rng.nextDouble() - 0.5) * 0.95 else 0.0
                                    pink * 0.12 + tick
                                }
                                SpatialOrbType.DISTANT_TRAIN -> {
                                    val clack = if (sin(trainPhase) > 0.92) 0.45 else 0.15
                                    brown * (0.55 + clack)
                                }
                                SpatialOrbType.COZY_CAFE -> {
                                    val murmur = 0.5 + 0.35 * sin(cafeMod)
                                    (pink * 0.45 + brown * 0.35) * murmur
                                }
                            }
                            mixL += raw * lr.first * 0.35
                            mixR += raw * lr.second * 0.35
                        }
                        stereoBuf[f * 2] = (mixL.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
                        stereoBuf[f * 2 + 1] = (mixR.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
                    }
                    track.write(stereoBuf, 0, stereoBuf.size)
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
