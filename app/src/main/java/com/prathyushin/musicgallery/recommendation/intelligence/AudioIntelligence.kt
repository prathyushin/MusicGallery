package com.prathyushin.musicgallery.recommendation.intelligence

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Versioned acoustic DSP feature representation extracted from real decoded PCM audio slices.
 *
 * Covers the four core signal-processing groups from the Recommendation Intelligence spec:
 * - Dynamics (RMS loudness, dynamic range, crest factor, loudness variance)
 * - Rhythm (onset rate, beat regularity, tempo proxy)
 * - Timbre (zero-crossing rate, spectral centroid proxy, spectral flux, 3-band energy ratios)
 * - Structure (cross-slice segment contrast and extraction confidence)
 *
 * Missing values remain null rather than being fabricated as zero.
 */
data class AcousticDspFeatures(
    val rmsDb: Float,
    val energyProxy: Float,
    val dynamicRangeDb: Float?,
    val crestFactor: Float?,
    val onsetRate: Float?,
    val beatRegularity: Float?,
    val zeroCrossingRate: Float?,
    val spectralCentroidProxy: Float?,
    val spectralFlux: Float?,
    val lowBandRatio: Float?,
    val midBandRatio: Float?,
    val highBandRatio: Float?,
    val segmentContrast: Float?,
    val extractionConfidence: Float,
    val preprocessingVersion: Int = AudioEmbeddingEngine.PREPROCESSING_VERSION,
    val extractedAtMs: Long = System.currentTimeMillis()
)

data class VersionedEmbedding(
    val modelName: String,
    val modelVersion: Int,
    val preprocessingVersion: Int,
    val vector: FloatArray,
    val confidence: Float,
    val extractedAtMs: Long
) {
    val dimension: Int get() = vector.size
}

/**
 * Extracts interpretable multi-segment DSP features directly from decoded PCM mono/interleaved frames.
 * Designed to run fast on background Android workers and be 100% deterministic in JVM unit tests.
 */
object AudioFeatureExtractor {

    private const val SILENCE_THRESHOLD = 0.0005

    /**
     * Extracts [AcousticDspFeatures] from one or more representative PCM slices (normalized to [-1, 1]).
     */
    fun extractFromPcmSlices(
        slices: List<FloatArray>,
        sampleRateHz: Int = 44_100,
        nowMs: Long = System.currentTimeMillis()
    ): AcousticDspFeatures? {
        val nonEmpty = slices.filter { it.size >= 64 }
        if (nonEmpty.isEmpty()) return null

        val frameSize = 512
        var totalSamples = 0L
        var totalSumSq = 0.0
        var totalAbsDelta = 0.0
        var totalZeroCrossings = 0L
        var peakAbs = 0.0

        val frameEnergies = ArrayList<Double>()
        val sliceRmsValues = ArrayList<Double>()

        // Simple 1-pole low-pass / high-pass filter states for 3-band timbre energy split
        val lowAlpha = (2.0 * Math.PI * 250.0 / sampleRateHz.coerceAtLeast(8000)).coerceIn(0.01, 0.45)
        val highAlpha = (2.0 * Math.PI * 2500.0 / sampleRateHz.coerceAtLeast(8000)).coerceIn(0.05, 0.85)
        var lowEnergySum = 0.0
        var midEnergySum = 0.0
        var highEnergySum = 0.0

        for (slice in nonEmpty) {
            var sliceSumSq = 0.0
            var sliceActiveSamples = 0L
            var lpLow = 0.0
            var lpMid = 0.0
            var prev = 0.0

            var idx = 0
            while (idx < slice.size) {
                val end = (idx + frameSize).coerceAtMost(slice.size)
                var frameSumSq = 0.0
                val n = end - idx
                for (i in idx until end) {
                    val s = slice[i].toDouble().coerceIn(-1.0, 1.0)
                    val absS = abs(s)
                    if (absS > peakAbs) peakAbs = absS
                    frameSumSq += s * s
                    totalAbsDelta += abs(s - prev)
                    if ((s >= 0.0 && prev < 0.0) || (s < 0.0 && prev >= 0.0)) {
                        totalZeroCrossings++
                    }

                    // 3-band crossover approximation (Low < 250Hz, Mid 250–2500Hz, High > 2500Hz)
                    lpLow += lowAlpha * (s - lpLow)
                    lpMid += highAlpha * (s - lpMid)
                    val low = lpLow
                    val mid = lpMid - lpLow
                    val high = s - lpMid
                    lowEnergySum += low * low
                    midEnergySum += mid * mid
                    highEnergySum += high * high

                    prev = s
                }
                val frameRms = sqrt(frameSumSq / n.coerceAtLeast(1))
                if (frameRms > SILENCE_THRESHOLD) {
                    frameEnergies.add(frameRms)
                    sliceSumSq += frameSumSq
                    sliceActiveSamples += n
                    totalSumSq += frameSumSq
                    totalSamples += n
                }
                idx = end
            }

            if (sliceActiveSamples > 0L) {
                sliceRmsValues.add(sqrt(sliceSumSq / sliceActiveSamples))
            }
        }

        if (totalSamples <= 0L || frameEnergies.isEmpty()) {
            return AcousticDspFeatures(
                rmsDb = -60f,
                energyProxy = 0f,
                dynamicRangeDb = null,
                crestFactor = null,
                onsetRate = null,
                beatRegularity = null,
                zeroCrossingRate = null,
                spectralCentroidProxy = null,
                spectralFlux = null,
                lowBandRatio = null,
                midBandRatio = null,
                highBandRatio = null,
                segmentContrast = null,
                extractionConfidence = 0.1f,
                extractedAtMs = nowMs
            )
        }

        val rms = sqrt(totalSumSq / totalSamples).coerceAtLeast(1e-6)
        val rmsDb = (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f)
        val avgDelta = (totalAbsDelta / totalSamples).toFloat().coerceIn(0f, 1f)
        val energyProxy = ((rms * 1.4).toFloat() + avgDelta * 0.6f).coerceIn(0f, 1f)
        val zcr = (totalZeroCrossings.toDouble() / totalSamples).toFloat().coerceIn(0f, 1f)

        // Dynamics: dynamic range (p95 vs p15 frame energy in dB) & crest factor
        val sortedFrames = frameEnergies.sorted()
        val p15 = sortedFrames[(sortedFrames.size * 0.15).toInt().coerceIn(0, sortedFrames.lastIndex)].coerceAtLeast(1e-6)
        val p95 = sortedFrames[(sortedFrames.size * 0.95).toInt().coerceIn(0, sortedFrames.lastIndex)].coerceAtLeast(1e-6)
        val dynamicRangeDb = (20.0 * log10(p95 / p15)).toFloat().coerceIn(0f, 48f)
        val crestFactor = (peakAbs / rms).toFloat().coerceIn(1f, 20f)

        // Rhythm: spectral/energy flux & onset density
        var fluxSum = 0.0
        var onsetCount = 0
        val meanFrameEnergy = frameEnergies.average().coerceAtLeast(1e-6)
        for (i in 1 until frameEnergies.size) {
            val diff = (frameEnergies[i] - frameEnergies[i - 1]).coerceAtLeast(0.0)
            fluxSum += diff
            if (diff > meanFrameEnergy * 0.25) onsetCount++
        }
        val spectralFlux = (fluxSum / frameEnergies.size.coerceAtLeast(1) / meanFrameEnergy).toFloat().coerceIn(0f, 2f)
        val totalSeconds = (totalSamples.toDouble() / sampleRateHz.coerceAtLeast(8000)).coerceAtLeast(0.25)
        val onsetRate = (onsetCount / totalSeconds).toFloat().coerceIn(0f, 20f)

        // Beat regularity: normalized lag autocorrelation of frame energy envelope
        val beatRegularity = computeEnvelopeRegularity(frameEnergies)

        // 3-band timbre ratios & centroid proxy
        val bandTotal = (lowEnergySum + midEnergySum + highEnergySum).coerceAtLeast(1e-9)
        val lowRatio = (lowEnergySum / bandTotal).toFloat().coerceIn(0f, 1f)
        val midRatio = (midEnergySum / bandTotal).toFloat().coerceIn(0f, 1f)
        val highRatio = (highEnergySum / bandTotal).toFloat().coerceIn(0f, 1f)
        val centroidProxy = (lowRatio * 0.15f + midRatio * 0.50f + highRatio * 0.95f).coerceIn(0f, 1f)

        // Structure: contrast between loudest & quietest analysed segment
        val segmentContrast = if (sliceRmsValues.size >= 2) {
            val minS = sliceRmsValues.min().coerceAtLeast(1e-6)
            val maxS = sliceRmsValues.max().coerceAtLeast(1e-6)
            (20.0 * log10(maxS / minS)).toFloat().coerceIn(0f, 36f)
        } else {
            null
        }

        val confidence = ((nonEmpty.size / 3f) * 0.5f + (totalSamples.coerceAtMost(200_000L) / 200_000f) * 0.5f)
            .coerceIn(0.2f, 1.0f)

        return AcousticDspFeatures(
            rmsDb = rmsDb,
            energyProxy = energyProxy,
            dynamicRangeDb = dynamicRangeDb,
            crestFactor = crestFactor,
            onsetRate = onsetRate,
            beatRegularity = beatRegularity,
            zeroCrossingRate = zcr,
            spectralCentroidProxy = centroidProxy,
            spectralFlux = spectralFlux,
            lowBandRatio = lowRatio,
            midBandRatio = midRatio,
            highBandRatio = highRatio,
            segmentContrast = segmentContrast,
            extractionConfidence = confidence,
            extractedAtMs = nowMs
        )
    }

    private fun computeEnvelopeRegularity(energies: List<Double>): Float? {
        if (energies.size < 16) return null
        val mean = energies.average()
        val centered = DoubleArray(energies.size) { energies[it] - mean }
        var variance = 0.0
        for (v in centered) variance += v * v
        if (variance < 1e-12) return 0f

        var bestCorr = 0.0
        val minLag = 4
        val maxLag = (energies.size / 2).coerceAtMost(48)
        for (lag in minLag..maxLag) {
            var num = 0.0
            val count = energies.size - lag
            for (i in 0 until count) {
                num += centered[i] * centered[i + lag]
            }
            val corr = (num / variance).coerceIn(-1.0, 1.0)
            if (corr > bestCorr) bestCorr = corr
        }
        return bestCorr.toFloat().coerceIn(0f, 1f)
    }
}

/**
 * Generates L2-normalized, strictly versioned 16-dimensional acoustic embeddings from DSP features.
 * Never silently mixes incompatible model versions during similarity computation.
 */
object AudioEmbeddingEngine {

    const val MODEL_NAME = "mg-dsp-acoustic-v2"
    const val MODEL_VERSION = 2
    const val PREPROCESSING_VERSION = 2
    const val EMBEDDING_DIM = 16

    fun buildEmbedding(features: AcousticDspFeatures): VersionedEmbedding {
        val normRms = ((features.rmsDb + 60f) / 60f).coerceIn(0f, 1f)
        val normEnergy = features.energyProxy.coerceIn(0f, 1f)
        val normDynRange = ((features.dynamicRangeDb ?: 12f) / 36f).coerceIn(0f, 1f)
        val normCrest = (ln((features.crestFactor ?: 4f).toDouble().coerceAtLeast(1.0)) / ln(20.0)).toFloat().coerceIn(0f, 1f)
        val normOnset = ((features.onsetRate ?: 3f) / 12f).coerceIn(0f, 1f)
        val normBeatReg = (features.beatRegularity ?: 0.35f).coerceIn(0f, 1f)
        val normZcr = ((features.zeroCrossingRate ?: 0.08f) * 3.5f).coerceIn(0f, 1f)
        val normCentroid = (features.spectralCentroidProxy ?: 0.45f).coerceIn(0f, 1f)
        val normFlux = ((features.spectralFlux ?: 0.4f) / 1.5f).coerceIn(0f, 1f)
        val low = (features.lowBandRatio ?: 0.33f).coerceIn(0f, 1f)
        val mid = (features.midBandRatio ?: 0.34f).coerceIn(0f, 1f)
        val high = (features.highBandRatio ?: 0.33f).coerceIn(0f, 1f)
        val contrast = ((features.segmentContrast ?: 6f) / 24f).coerceIn(0f, 1f)

        // Derived perceptual interaction coordinates (warmth, punch, brightness)
        val warmth = (low * (1f - high)).coerceIn(0f, 1f)
        val punch = (normOnset * normEnergy).coerceIn(0f, 1f)
        val brightness = (high * 0.6f + normZcr * 0.4f).coerceIn(0f, 1f)

        val raw = floatArrayOf(
            normRms, normEnergy, normDynRange, normCrest,
            normOnset, normBeatReg, normZcr, normCentroid,
            normFlux, low, mid, high,
            contrast, warmth, punch, brightness
        )
        return VersionedEmbedding(
            modelName = MODEL_NAME,
            modelVersion = MODEL_VERSION,
            preprocessingVersion = features.preprocessingVersion,
            vector = l2Normalize(raw),
            confidence = features.extractionConfidence,
            extractedAtMs = features.extractedAtMs
        )
    }

    /**
     * Strictly enforces version compatibility before computing cosine similarity.
     * Returns null if vectors come from different model versions or dimensions.
     */
    fun safeCosineSimilarity(a: VersionedEmbedding, b: VersionedEmbedding): Float? {
        if (a.modelVersion != b.modelVersion || a.preprocessingVersion != b.preprocessingVersion) {
            return null
        }
        if (a.vector.size != b.vector.size || a.vector.isEmpty()) return null
        return cosineSimilarity(a.vector, b.vector)
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-8) (dot / denom).toFloat().coerceIn(-1f, 1f) else 0f
    }

    fun l2Normalize(vector: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vector) sumSq += v * v
        val norm = sqrt(sumSq)
        if (norm < 1e-8) return FloatArray(vector.size)
        return FloatArray(vector.size) { (vector[it] / norm).toFloat() }
    }
}
