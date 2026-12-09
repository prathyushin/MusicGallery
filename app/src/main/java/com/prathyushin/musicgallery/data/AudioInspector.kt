package com.prathyushin.musicgallery.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.prathyushin.musicgallery.model.Track
import java.io.File

data class AudioTechnicalInfo(
    val codec: String,
    val mimeType: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val channels: Int,
    val fileSizeBytes: Long,
    val filePath: String
)

object AudioInspector {
    fun inspect(context: Context, track: Track): AudioTechnicalInfo {
        var mime = ""
        var sampleRate = 0
        var channels = 0
        var bitrateBps = 0

        val uri = track.contentUri?.let(Uri::parse)
        val extractor = MediaExtractor()
        try {
            if (uri != null) {
                extractor.setDataSource(context, uri, null)
            } else if (track.filePath.isNotBlank()) {
                extractor.setDataSource(track.filePath)
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("audio/")) {
                    mime = trackMime
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        bitrateBps = format.getInteger(MediaFormat.KEY_BIT_RATE)
                    }
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
        }

        if (bitrateBps <= 0 && uri != null) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull() ?: 0
                if (mime.isBlank()) {
                    mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
                }
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }
        }

        val fileSize = if (track.filePath.isNotBlank()) {
            runCatching { File(track.filePath).length() }.getOrDefault(0L)
        } else {
            0L
        }

        return AudioTechnicalInfo(
            codec = formatCodecName(mime, track.filePath),
            mimeType = mime.ifBlank { "audio/*" },
            bitrateKbps = (bitrateBps / 1000).coerceAtLeast(0),
            sampleRateHz = sampleRate,
            channels = channels,
            fileSizeBytes = fileSize,
            filePath = track.filePath
        )
    }

    private fun formatCodecName(mime: String, path: String): String {
        val m = mime.lowercase()
        return when {
            m.contains("flac") -> "FLAC (Lossless)"
            m.contains("mpeg") -> "MP3"
            m.contains("mp4a") || m.contains("aac") -> "AAC / M4A"
            m.contains("opus") -> "Opus"
            m.contains("vorbis") -> "Ogg Vorbis"
            m.contains("wav") || m.contains("raw") -> "WAV / PCM"
            m.contains("alac") -> "ALAC (Lossless)"
            path.isNotBlank() -> path.substringAfterLast('.', "Audio").uppercase()
            else -> "Audio"
        }
    }
}
