package com.prathyushin.musicgallery.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import java.util.Locale

/**
 * Live audio stream/file technical telemetry extracted directly from Media3 ExoPlayer's
 * active [Format] for the expandable "Audio Info" (Stats for Nerds) panel in Now Playing.
 */
data class AudioStats(
    val format: String,
    val sampleRate: String,
    val bitrate: String,
    val channels: String,
    val bitDepth: String? = null,
    val compactBadge: String = format
)

object AudioStatsExtractor {

    @OptIn(UnstableApi::class)
    fun fromExoFormat(format: Format?, fallbackMimeType: String? = null): AudioStats? {
        if (format == null && fallbackMimeType.isNullOrBlank()) return null

        val mime = format?.sampleMimeType
            ?.takeIf { it.isNotBlank() }
            ?: format?.containerMimeType?.takeIf { it.isNotBlank() }
            ?: fallbackMimeType.orEmpty()

        val codecLabel = formatCodecName(mime, format?.codecs)
        val sampleRateLabel = formatSampleRate(format?.sampleRate ?: Format.NO_VALUE)
        val rawBitrate = when {
            (format?.bitrate ?: Format.NO_VALUE) > 0 -> format!!.bitrate
            (format?.averageBitrate ?: Format.NO_VALUE) > 0 -> format!!.averageBitrate
            (format?.peakBitrate ?: Format.NO_VALUE) > 0 -> format!!.peakBitrate
            else -> Format.NO_VALUE
        }
        val bitrateLabel = formatBitrate(rawBitrate)
        val channelsLabel = formatChannels(format?.channelCount ?: Format.NO_VALUE)
        val bitDepthLabel = formatBitDepth(format?.pcmEncoding ?: Format.NO_VALUE)

        val badgeParts = buildList {
            if (codecLabel != "—") add(codecLabel)
            if (bitDepthLabel != null) add(bitDepthLabel)
            if (sampleRateLabel != "—") add(sampleRateLabel)
            else if (bitrateLabel != "—" && bitrateLabel != "Variable") add(bitrateLabel)
        }

        return AudioStats(
            format = codecLabel,
            sampleRate = sampleRateLabel,
            bitrate = bitrateLabel,
            channels = channelsLabel,
            bitDepth = bitDepthLabel,
            compactBadge = badgeParts.joinToString(" · ").ifBlank { "Audio" }
        )
    }

    fun formatCodecName(mimeType: String?, codecs: String? = null): String {
        val m = mimeType?.lowercase(Locale.US)?.trim().orEmpty()
        val c = codecs?.lowercase(Locale.US)?.trim().orEmpty()
        return when {
            m == MimeTypes.AUDIO_FLAC || m.contains("flac") -> "FLAC"
            m == MimeTypes.AUDIO_OPUS || m.contains("opus") || c.contains("opus") -> "Opus"
            m == MimeTypes.AUDIO_ALAC || m.contains("alac") -> "ALAC"
            m == MimeTypes.AUDIO_AAC || m.contains("mp4a") || m.contains("aac") -> "AAC"
            m == MimeTypes.AUDIO_MPEG || m.contains("mpeg") || m.contains("mp3") -> "MP3"
            m == MimeTypes.AUDIO_VORBIS || m.contains("vorbis") -> "Vorbis"
            m == MimeTypes.AUDIO_WAV || m == MimeTypes.AUDIO_RAW || m.contains("wav") || m.contains("pcm") -> "PCM / WAV"
            m == MimeTypes.AUDIO_E_AC3 || m == MimeTypes.AUDIO_E_AC3_JOC -> "Dolby Digital+"
            m == MimeTypes.AUDIO_AC3 -> "Dolby Digital"
            m == MimeTypes.AUDIO_AC4 -> "Dolby AC-4"
            m.contains("/") -> m.substringAfter("/").uppercase(Locale.US)
            m.isNotBlank() -> m.uppercase(Locale.US)
            else -> "—"
        }
    }

    fun formatSampleRate(sampleRateHz: Int): String {
        if (sampleRateHz <= 0) return "—"
        val khz = sampleRateHz / 1000.0
        return String.format(Locale.US, "%.1f kHz", khz)
    }

    fun formatBitrate(bitrateBps: Int): String {
        if (bitrateBps <= 0) return "Variable"
        val kbps = (bitrateBps + 500) / 1000
        return "$kbps kbps"
    }

    fun formatChannels(channelCount: Int): String {
        return when {
            channelCount <= 0 -> "—"
            channelCount == 1 -> "Mono"
            channelCount == 2 -> "Stereo"
            channelCount == 6 -> "5.1 Surround"
            channelCount == 8 -> "7.1 Surround"
            else -> "$channelCount ch"
        }
    }

    @OptIn(UnstableApi::class)
    fun formatBitDepth(pcmEncoding: Int): String? {
        return when (pcmEncoding) {
            C.ENCODING_PCM_8BIT -> "8-bit"
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> "16-bit"
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> "24-bit"
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> "32-bit"
            C.ENCODING_PCM_FLOAT -> "32-bit float"
            else -> null
        }
    }
}
