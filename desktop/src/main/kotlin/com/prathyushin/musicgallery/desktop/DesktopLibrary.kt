package com.prathyushin.musicgallery.desktop

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import javax.sound.sampled.AudioSystem
import kotlin.io.path.extension
import kotlin.io.path.fileSize
import kotlin.io.path.isRegularFile
import kotlin.io.path.nameWithoutExtension

data class DesktopTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val path: Path,
    val format: String,
    val durationMs: Long,
    val fileSizeBytes: Long
) {
    val isLossless: Boolean
        get() = format in LOSSLESS_FORMATS

    companion object {
        val SUPPORTED_EXTENSIONS = setOf(
            "flac", "alac", "wav", "aiff", "aif", "au",
            "mp3", "m4a", "mp4", "aac", "ogg", "opus", "webm", "wma"
        )
        val LOSSLESS_FORMATS = setOf("FLAC", "ALAC", "WAV", "AIFF", "AIF")
    }
}

object DesktopLibraryScanner {

    fun defaultMusicDirectories(): List<Path> {
        val home = System.getProperty("user.home") ?: return emptyList()
        val candidates = listOf(
            File(home, "Music"),
            File(home, "Audio"),
            File(home, "Downloads")
        )
        return candidates.filter { it.exists() && it.isDirectory }.map { it.toPath() }
    }

    fun scanFolder(root: Path, maxTracks: Int = 5000): List<DesktopTrack> {
        if (!Files.exists(root) || !Files.isDirectory(root)) return emptyList()
        val results = ArrayList<DesktopTrack>()
        Files.walk(root).use { stream ->
            val iter = stream.iterator()
            while (iter.hasNext() && results.size < maxTracks) {
                val path = iter.next()
                if (!path.isRegularFile()) continue
                val ext = path.extension.lowercase()
                if (ext !in DesktopTrack.SUPPORTED_EXTENSIONS) continue
                results += buildTrack(path, ext)
            }
        }
        return results.sortedWith(compareBy<DesktopTrack> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
    }

    internal fun parseTitleAndArtist(rawName: String, fallbackFolder: String): Pair<String, String> {
        val cleaned = rawName
            .replace(Regex("^\\d{1,3}\\s*[-._)]\\s*"), "")
            .trim()
        val dashIdx = cleaned.indexOf(" - ")
        return if (dashIdx > 0 && dashIdx < cleaned.length - 3) {
            val artist = cleaned.substring(0, dashIdx).trim()
            val title = cleaned.substring(dashIdx + 3).trim()
            title to artist
        } else {
            cleaned.ifBlank { rawName } to fallbackFolder.ifBlank { "Unknown Artist" }
        }
    }

    private fun buildTrack(path: Path, ext: String): DesktopTrack {
        val parentName = path.parent?.fileName?.toString().orEmpty()
        val (title, artist) = parseTitleAndArtist(path.nameWithoutExtension, parentName)
        val durationMs = if (ext in setOf("wav", "aiff", "aif", "au")) {
            probeJavaSoundDurationMs(path.toFile())
        } else {
            0L
        }
        val size = runCatching { path.fileSize() }.getOrDefault(0L)
        return DesktopTrack(
            id = path.toAbsolutePath().normalize().toString(),
            title = title,
            artist = artist,
            album = parentName.ifBlank { "Local Folder" },
            path = path.toAbsolutePath().normalize(),
            format = ext.uppercase(),
            durationMs = durationMs,
            fileSizeBytes = size
        )
    }

    private fun probeJavaSoundDurationMs(file: File): Long = runCatching {
        AudioSystem.getAudioFileFormat(file).let { fmt ->
            val frames = fmt.frameLength
            val rate = fmt.format.frameRate
            if (frames > 0 && rate > 0f) ((frames.toDouble() / rate.toDouble()) * 1000.0).toLong() else 0L
        }
    }.getOrDefault(0L)
}

fun formatDesktopDuration(ms: Long): String {
    if (ms <= 0L) return "--:--"
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
