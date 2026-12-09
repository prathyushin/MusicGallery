package com.prathyushin.musicgallery.radio

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

object TrackFilter {
    const val MIN_DURATION_MS = 45_000L
    const val MAX_DURATION_MS = 1_200_000L // 20 minutes

    private val excludedKeywords = listOf(
        "voicenote", "voice note", "voice_note", "voice-note",
        "call_rec", "callrec", "call recording", "call-recording",
        "ringtone", "rington", "notification", "alarm",
        "whatsapp audio", "whatsapp voice", "telegram audio",
        "/ptt/", "aud-", "ptt-"
    )

    fun isEligibleTrack(durationMs: Long, filePath: String, title: String): Boolean {
        if (durationMs < MIN_DURATION_MS || durationMs > MAX_DURATION_MS) return false
        val haystack = "$filePath $title".lowercase()
        return excludedKeywords.none { haystack.contains(it) }
    }
}

object ContentFingerprint {
    private const val CHUNK_BYTES = 64 * 1024

    fun computeContentKey(
        resolver: ContentResolver,
        contentUri: String?,
        filePath: String,
        fallbackDurationMs: Long
    ): String {
        val file = filePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.canRead() }
        if (file != null) {
            val size = file.length()
            val digest = hashFileSlices(file, size)
            return "$digest:$size"
        }

        val uri = contentUri?.let(Uri::parse)
        if (uri != null) {
            val afd = runCatching { resolver.openAssetFileDescriptor(uri, "r") }.getOrNull()
            if (afd != null) {
                afd.use { descriptor ->
                    val size = descriptor.length.coerceAtLeast(0L)
                    descriptor.createInputStream().use { stream ->
                        val digest = hashStreamHead(stream)
                        return "$digest:$size"
                    }
                }
            }
        }

        return "fallback:${filePath.substringAfterLast('/')}:$fallbackDurationMs"
    }

    fun computeFromBytes(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val size = bytes.size
        if (size <= CHUNK_BYTES * 3) {
            md.update(bytes)
        } else {
            md.update(bytes, 0, CHUNK_BYTES)
            val mid = (size / 2) - (CHUNK_BYTES / 2)
            md.update(bytes, mid, CHUNK_BYTES)
            md.update(bytes, size - CHUNK_BYTES, CHUNK_BYTES)
        }
        return "${toHexPrefix(md.digest())}:$size"
    }

    private fun hashFileSlices(file: File, size: Long): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buf = ByteArray(CHUNK_BYTES)
            if (size <= CHUNK_BYTES * 3L) {
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            } else {
                val headRead = stream.read(buf)
                if (headRead > 0) md.update(buf, 0, headRead)

                val midOffset = (size / 2L) - (CHUNK_BYTES / 2L) - headRead.coerceAtLeast(0)
                if (midOffset > 0L) skipFully(stream, midOffset)
                val midRead = stream.read(buf)
                if (midRead > 0) md.update(buf, 0, midRead)

                val tailSkip = size - CHUNK_BYTES - (size / 2L + CHUNK_BYTES / 2L)
                if (tailSkip > 0L) skipFully(stream, tailSkip)
                val tailRead = stream.read(buf)
                if (tailRead > 0) md.update(buf, 0, tailRead)
            }
        }
        return toHexPrefix(md.digest())
    }

    private fun hashStreamHead(stream: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(CHUNK_BYTES)
        val read = stream.read(buf)
        if (read > 0) md.update(buf, 0, read)
        return toHexPrefix(md.digest())
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0) break
            remaining -= skipped
        }
    }

    private fun toHexPrefix(digest: ByteArray): String {
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
