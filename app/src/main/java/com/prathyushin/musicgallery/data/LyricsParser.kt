package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.LyricLine
import java.io.File

object LyricsParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")

    fun loadLocalLrc(audioFilePath: String): List<LyricLine> {
        if (audioFilePath.isBlank()) return emptyList()
        val audioFile = File(audioFilePath)
        val baseName = audioFile.nameWithoutExtension
        val parent = audioFile.parentFile ?: return emptyList()
        val lrcFile = File(parent, "$baseName.lrc")
        if (!lrcFile.exists() || !lrcFile.canRead()) return emptyList()
        return runCatching { parse(lrcFile.readText()) }.getOrDefault(emptyList())
    }

    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val parsed = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val match = lineRegex.find(line.trim())
            if (match != null) {
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    parsed += LyricLine(
                        timestampMs = minutes * 60_000L + seconds * 1_000L + millis,
                        text = text
                    )
                }
            }
        }
        return parsed.sortedBy { it.timestampMs }
    }
}
