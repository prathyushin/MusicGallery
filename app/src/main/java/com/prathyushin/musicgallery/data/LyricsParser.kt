package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.model.LyricLine
import java.io.File

object LyricsParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\](.*)""")
    private val wordTagRegex = Regex("""<(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?>""")

    data class LyricWordSpan(val timestampMs: Long, val word: String)
    data class EnhancedLyricLine(val timestampMs: Long, val text: String, val words: List<LyricWordSpan>)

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
                val rawText = match.groupValues[4].trim()
                val text = rawText.replace(wordTagRegex, "").replace(Regex("\\s+"), " ").trim()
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

    fun parseWordSynced(raw: String): List<EnhancedLyricLine> {
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<EnhancedLyricLine>()
        raw.lineSequence().forEach { line ->
            val match = lineRegex.find(line.trim()) ?: return@forEach
            val baseMs = toMillis(match.groupValues[1], match.groupValues[2], match.groupValues[3])
            val body = match.groupValues[4].trim()
            val words = mutableListOf<LyricWordSpan>()
            val tagMatches = wordTagRegex.findAll(body).toList()
            if (tagMatches.isEmpty()) {
                val clean = body.trim()
                if (clean.isNotEmpty()) out += EnhancedLyricLine(baseMs, clean, emptyList())
            } else {
                for (idx in tagMatches.indices) {
                    val m = tagMatches[idx]
                    val wMs = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                    val start = m.range.last + 1
                    val end = if (idx + 1 < tagMatches.size) tagMatches[idx + 1].range.first else body.length
                    val word = body.substring(start, end).trim()
                    if (word.isNotEmpty()) words += LyricWordSpan(wMs, word)
                }
                val cleanLine = body.replace(wordTagRegex, "").replace(Regex("\\s+"), " ").trim()
                if (cleanLine.isNotEmpty()) out += EnhancedLyricLine(baseMs, cleanLine, words)
            }
        }
        return out.sortedBy { it.timestampMs }
    }

    private fun toMillis(minStr: String, secStr: String, fracStr: String): Long {
        val minutes = minStr.toLongOrNull() ?: 0L
        val seconds = secStr.toLongOrNull() ?: 0L
        val millis = when (fracStr.length) {
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            3 -> fracStr.toLongOrNull() ?: 0L
            else -> 0L
        }
        return minutes * 60_000L + seconds * 1_000L + millis
    }
}
