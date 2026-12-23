package com.prathyushin.musicgallery.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.DataLine
import javax.sound.sampled.FloatControl
import javax.sound.sampled.SourceDataLine
import kotlin.math.log10

enum class DesktopRepeatMode { OFF, ALL, ONE }

data class DesktopPlaybackState(
    val queue: List<DesktopTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: DesktopRepeatMode = DesktopRepeatMode.OFF,
    val statusMessage: String? = null
) {
    val currentTrack: DesktopTrack?
        get() = queue.getOrNull(currentIndex)
}

/**
 * Local desktop audio engine:
 * - Native JVM AudioSystem Clip for PCM formats (WAV, AIFF, AU) with instant seek & pause.
 * - Automatic ffmpeg PCM decode pipe to SourceDataLine for FLAC, MP3, M4A, OGG, OPUS, AAC.
 */
class DesktopAudioEngine : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(DesktopPlaybackState())
    val state: StateFlow<DesktopPlaybackState> = _state.asStateFlow()

    @Volatile private var activeClip: Clip? = null
    @Volatile private var activeProcess: Process? = null
    @Volatile private var activeLine: SourceDataLine? = null
    private var streamJob: Job? = null
    private var tickerJob: Job? = null
    private val pausedFlag = AtomicBoolean(false)

    fun playQueue(tracks: List<DesktopTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        _state.value = _state.value.copy(
            queue = tracks,
            currentIndex = safeIdx,
            statusMessage = null
        )
        startTrackAt(safeIdx)
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.currentTrack == null) return
        val clip = activeClip
        if (clip != null) {
            if (clip.isRunning) {
                clip.stop()
                _state.value = current.copy(isPlaying = false)
            } else {
                clip.start()
                _state.value = current.copy(isPlaying = true)
            }
            return
        }
        val line = activeLine
        if (line != null) {
            if (current.isPlaying) {
                pausedFlag.set(true)
                line.stop()
                _state.value = current.copy(isPlaying = false)
            } else {
                pausedFlag.set(false)
                line.start()
                _state.value = current.copy(isPlaying = true)
            }
        } else {
            startTrackAt(current.currentIndex)
        }
    }

    fun next() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val nextIdx = computeNextIndex(s.currentIndex, s.queue.size, s.shuffleEnabled, s.repeatMode)
        if (nextIdx >= 0) {
            _state.value = s.copy(currentIndex = nextIdx)
            startTrackAt(nextIdx)
        } else {
            stopHardware()
            _state.value = s.copy(isPlaying = false, positionMs = 0L)
        }
    }

    fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val prevIdx = if (s.positionMs > 3000L) s.currentIndex else (s.currentIndex - 1).coerceAtLeast(0)
        _state.value = s.copy(currentIndex = prevIdx)
        startTrackAt(prevIdx)
    }

    fun seekTo(positionMs: Long) {
        val clip = activeClip ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        clip.microsecondPosition = clamped * 1000L
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volume = clamped)
        applyGain(activeClip, clamped)
        applyGain(activeLine, clamped)
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(shuffleEnabled = !_state.value.shuffleEnabled)
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            DesktopRepeatMode.OFF -> DesktopRepeatMode.ALL
            DesktopRepeatMode.ALL -> DesktopRepeatMode.ONE
            DesktopRepeatMode.ONE -> DesktopRepeatMode.OFF
        }
        _state.value = _state.value.copy(repeatMode = next)
    }

    private fun startTrackAt(index: Int) {
        stopHardware()
        val track = _state.value.queue.getOrNull(index) ?: return
        pausedFlag.set(false)

        val ext = track.format.lowercase()
        if (ext in setOf("wav", "aiff", "aif", "au")) {
            startJavaSoundClip(track)
        } else {
            startFfmpegStream(track)
        }
    }

    private fun startJavaSoundClip(track: DesktopTrack) {
        scope.launch {
            runCatching {
                val ais = AudioSystem.getAudioInputStream(track.path.toFile())
                val baseFormat = ais.format
                val decodedFormat = AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    baseFormat.sampleRate,
                    16,
                    baseFormat.channels,
                    baseFormat.channels * 2,
                    baseFormat.sampleRate,
                    false
                )
                val decodedStream = AudioSystem.getAudioInputStream(decodedFormat, ais)
                val clip = AudioSystem.getClip()
                clip.open(decodedStream)
                applyGain(clip, _state.value.volume)
                activeClip = clip
                val durMs = (clip.microsecondLength / 1000L).coerceAtLeast(track.durationMs)
                clip.start()
                _state.value = _state.value.copy(
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = durMs,
                    statusMessage = null
                )
                startTicker(clip)
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isPlaying = false,
                    statusMessage = "Playback error: ${err.message ?: "Unsupported PCM stream"}"
                )
            }
        }
    }

    private fun startFfmpegStream(track: DesktopTrack) {
        streamJob = scope.launch {
            runCatching {
                val pb = ProcessBuilder(
                    "ffmpeg", "-v", "error",
                    "-i", track.path.toAbsolutePath().toString(),
                    "-f", "s16le", "-acodec", "pcm_s16le", "-ar", "44100", "-ac", "2",
                    "pipe:1"
                )
                val proc = pb.start()
                activeProcess = proc

                val format = AudioFormat(44100f, 16, 2, true, false)
                val info = DataLine.Info(SourceDataLine::class.java, format)
                val line = AudioSystem.getLine(info) as SourceDataLine
                line.open(format, 16384)
                applyGain(line, _state.value.volume)
                line.start()
                activeLine = line

                _state.value = _state.value.copy(
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = track.durationMs,
                    statusMessage = null
                )

                val buf = ByteArray(8192)
                var bytesWritten = 0L
                val bytesPerMs = (44100.0 * 2.0 * 2.0) / 1000.0
                proc.inputStream.use { input ->
                    while (isActive) {
                        if (pausedFlag.get()) {
                            delay(40)
                            continue
                        }
                        val read = input.read(buf)
                        if (read < 0) break
                        line.write(buf, 0, read)
                        bytesWritten += read
                        _state.value = _state.value.copy(
                            positionMs = (bytesWritten / bytesPerMs).toLong()
                        )
                    }
                }
                line.drain()
                line.close()
                if (isActive && activeProcess === proc) {
                    next()
                }
            }.onFailure {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    statusMessage = "Install FFmpeg on PATH to play ${track.format} files (WAV/AIFF play natively)."
                )
            }
        }
    }

    private fun startTicker(clip: Clip) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && activeClip === clip) {
                val posMs = clip.microsecondPosition / 1000L
                val durMs = clip.microsecondLength / 1000L
                _state.value = _state.value.copy(positionMs = posMs)
                if (!clip.isRunning && durMs > 0 && posMs >= durMs - 100L && _state.value.isPlaying) {
                    next()
                    break
                }
                delay(250)
            }
        }
    }

    private fun applyGain(line: javax.sound.sampled.Line?, volume: Float) {
        if (line == null || !line.isControlSupported(FloatControl.Type.MASTER_GAIN)) return
        runCatching {
            val ctrl = line.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
            val db = if (volume <= 0.001f) ctrl.minimum else (20f * log10(volume.toDouble()).toFloat())
            ctrl.value = db.coerceIn(ctrl.minimum, ctrl.maximum)
        }
    }

    private fun stopHardware() {
        tickerJob?.cancel()
        tickerJob = null
        streamJob?.cancel()
        streamJob = null
        runCatching {
            activeClip?.stop()
            activeClip?.close()
        }
        activeClip = null
        runCatching {
            activeLine?.stop()
            activeLine?.close()
        }
        activeLine = null
        runCatching { activeProcess?.destroyForcibly() }
        activeProcess = null
    }

    override fun close() {
        stopHardware()
        scope.cancel()
    }

    companion object {
        internal fun computeNextIndex(
            currentIndex: Int,
            queueSize: Int,
            shuffleEnabled: Boolean,
            repeatMode: DesktopRepeatMode
        ): Int {
            if (queueSize <= 0) return -1
            if (repeatMode == DesktopRepeatMode.ONE) return currentIndex.coerceIn(0, queueSize - 1)
            if (shuffleEnabled && queueSize > 1) {
                val candidates = (0 until queueSize).filter { it != currentIndex }
                return candidates.random()
            }
            val next = currentIndex + 1
            return when {
                next < queueSize -> next
                repeatMode == DesktopRepeatMode.ALL -> 0
                else -> -1
            }
        }
    }
}
