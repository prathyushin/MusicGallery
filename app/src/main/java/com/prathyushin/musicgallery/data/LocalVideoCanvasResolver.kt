package com.prathyushin.musicgallery.data

import java.io.File

/**
 * Resolves local looping `.mp4` / `.webm` motion canvas sidecars stored next to an audio file
 * (e.g., `TrackName.mp4`, `TrackName.webm`, or folder-level `canvas.mp4`).
 */
object LocalVideoCanvasResolver {
    private val VIDEO_EXTENSIONS = listOf("mp4", "webm")

    fun resolveSidecarVideoPath(audioFilePath: String): String? {
        if (audioFilePath.isBlank()) return null
        val audioFile = File(audioFilePath)
        val parent = audioFile.parentFile ?: return null
        val base = audioFile.nameWithoutExtension

        for (ext in VIDEO_EXTENSIONS) {
            val exact = File(parent, "$base.$ext")
            if (exact.exists() && exact.isFile && exact.length() > 0L) {
                return exact.absolutePath
            }
        }
        for (ext in VIDEO_EXTENSIONS) {
            val folderCanvas = File(parent, "canvas.$ext")
            if (folderCanvas.exists() && folderCanvas.isFile && folderCanvas.length() > 0L) {
                return folderCanvas.absolutePath
            }
        }
        return null
    }
}
