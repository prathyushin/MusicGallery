package com.prathyushin.musicgallery.youtube.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Completely isolated temporary cache for the YouTube Explorer module.
 * Stored under cacheDir/youtube_explorer_temp so it never touches the main audio cache or OfflineDownloadManager.
 */
object YoutubeTempCache {
    private const val DIR_NAME = "youtube_explorer_temp"
    private const val MAX_AGE_MS = 30L * 60L * 1000L // 30 min metadata cache

    fun cacheDir(context: Context): File {
        val dir = File(context.applicationContext.cacheDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun readCachedSearchJson(context: Context, normalizedQuery: String): String? {
        val file = File(cacheDir(context), "q_${sha256Short(normalizedQuery)}.json")
        if (!file.exists()) return null
        val age = System.currentTimeMillis() - file.lastModified()
        if (age > MAX_AGE_MS) {
            runCatching { file.delete() }
            return null
        }
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun writeCachedSearchJson(context: Context, normalizedQuery: String, json: String) {
        val file = File(cacheDir(context), "q_${sha256Short(normalizedQuery)}.json")
        runCatching { file.writeText(json, Charsets.UTF_8) }
    }

    fun stats(context: Context): YoutubeCacheStats {
        val dir = cacheDir(context)
        val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
        val bytes = files.sumOf { it.length() }
        return YoutubeCacheStats(
            directoryPath = dir.absolutePath,
            fileCount = files.size,
            totalBytes = bytes
        )
    }

    fun clearAll(context: Context): Long {
        val dir = cacheDir(context)
        var freed = 0L
        dir.listFiles()?.forEach { file ->
            freed += file.length()
            runCatching { file.deleteRecursively() }
        }
        return freed
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
