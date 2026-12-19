package com.prathyushin.musicgallery.radio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.prathyushin.musicgallery.recommendation.intelligence.AcousticDspFeatures
import com.prathyushin.musicgallery.recommendation.intelligence.AudioFeatureExtractor
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class AcousticSummary(
    val rmsDb: Float,
    val energyProxy: Float,
    val dspFeatures: AcousticDspFeatures? = null
)

object AudioSliceAnalyzer {
    private const val SLICE_DURATION_US = 3_500_000L // 3.5s per slice (~32k samples @ 11kHz, 65% less CPU)
    private const val SILENCE_THRESHOLD = 0.0005
    private const val TARGET_DSP_SAMPLE_RATE = 11_025
    private const val MAX_DSP_SAMPLES_PER_SLICE = 32_768

    fun analyzeMiddleSlices(
        context: Context,
        contentUri: String,
        durationMs: Long
    ): AcousticSummary? {
        if (durationMs <= 0L) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, Uri.parse(contentUri), null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val rawSampleRate = runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }
                .getOrDefault(44_100)
                .coerceAtLeast(8_000)
            val channelCount = runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }
                .getOrDefault(1)
                .coerceIn(1, 8)
            val downsampleStride = (rawSampleRate / TARGET_DSP_SAMPLE_RATE).coerceAtLeast(1)
            val effectiveSampleRate = (rawSampleRate / downsampleStride).coerceAtLeast(8_000)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val sliceOffsetsUs = listOf(0.25, 0.50, 0.75).map { frac ->
                (durationMs * 1000L * frac).toLong()
            }

            var sumSquares = 0.0
            var sumDelta = 0.0
            var sampleCount = 0L
            var prevSample = 0.0
            val capturedSlices = mutableListOf<FloatArray>()

            val bufferInfo = MediaCodec.BufferInfo()
            for (startUs in sliceOffsetsUs) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()
                val endUs = startUs + SLICE_DURATION_US
                var inputDone = false
                val sliceSamples = FloatArray(MAX_DSP_SAMPLES_PER_SLICE)
                var sliceSampleCount = 0
                var frameCounter = 0

                while (true) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(5_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                            val sampleTime = extractor.sampleTime
                            if (sampleSize < 0 || sampleTime > endUs) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shorts = outBuf.asShortBuffer()
                            var frameSumSq = 0.0
                            val n = shorts.remaining()
                            var chAcc = 0.0
                            var chIdx = 0
                            for (i in 0 until n) {
                                val s = shorts.get() / 32768.0
                                frameSumSq += s * s
                                sumDelta += abs(s - prevSample)
                                prevSample = s

                                chAcc += s
                                chIdx++
                                if (chIdx >= channelCount) {
                                    if (sliceSampleCount < MAX_DSP_SAMPLES_PER_SLICE &&
                                        frameCounter % downsampleStride == 0
                                    ) {
                                        sliceSamples[sliceSampleCount++] = (chAcc / channelCount).toFloat()
                                    }
                                    frameCounter++
                                    chAcc = 0.0
                                    chIdx = 0
                                }
                            }
                            if (n > 0) {
                                val frameRms = sqrt(frameSumSq / n)
                                if (frameRms > SILENCE_THRESHOLD) {
                                    sumSquares += frameSumSq
                                    sampleCount += n
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                            sliceSampleCount >= MAX_DSP_SAMPLES_PER_SLICE
                        ) {
                            break
                        }
                    } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                        break
                    }
                }
                if (sliceSampleCount >= 64) {
                    capturedSlices += sliceSamples.copyOf(sliceSampleCount)
                }
            }

            if (sampleCount <= 0L) return AcousticSummary(-60f, 0f, dspFeatures = null)
            val rms = sqrt(sumSquares / sampleCount).coerceAtLeast(1e-6)
            val rmsDb = (20.0 * log10(rms)).toFloat().coerceIn(-60f, 0f)
            val avgDelta = (sumDelta / sampleCount).toFloat().coerceIn(0f, 1f)
            val energyProxy = ((rms * 1.4).toFloat() + avgDelta * 0.6f).coerceIn(0f, 1f)

            val dspFeatures = AudioFeatureExtractor.extractFromPcmSlices(
                slices = capturedSlices,
                sampleRateHz = effectiveSampleRate
            )

            AcousticSummary(
                rmsDb = dspFeatures?.rmsDb ?: rmsDb,
                energyProxy = dspFeatures?.energyProxy ?: energyProxy,
                dspFeatures = dspFeatures
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
