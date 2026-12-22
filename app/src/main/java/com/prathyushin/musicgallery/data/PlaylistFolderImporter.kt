package com.prathyushin.musicgallery.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.prathyushin.musicgallery.model.Track
import kotlin.math.abs

data class ImportedPlaylistResult(
    val playlistName: String,
    val matchedTracks: List<Track>,
    val scannedFolderHint: String
)

object PlaylistFolderImporter {

    /**
     * Resolves a SAF OpenDocumentTree URI (including huge folders with nested subfolders)
     * into a clean playlist name and matches all local library tracks under that folder.
     */
    fun importFolderUriAsPlaylist(
        context: Context,
        treeUri: Uri,
        libraryTracks: List<Track>
    ): ImportedPlaylistResult {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrDefault("")
        val relativePath = extractRelativePathFromTreeId(treeDocId)
        val folderName = relativePath.trimEnd('/').substringAfterLast('/').ifBlank { "Imported Folder" }

        // 1. Fast path: match any library track whose filePath or folderPath contains the relative folder path
        val normalizedRel = relativePath.trim('/').lowercase()
        val pathMatches = if (normalizedRel.isNotBlank()) {
            libraryTracks.filter { track ->
                val fp = track.filePath.replace('\\', '/').lowercase()
                val dp = track.folderPath.replace('\\', '/').lowercase()
                fp.contains("/$normalizedRel/") ||
                    dp.endsWith("/$normalizedRel") ||
                    dp == normalizedRel ||
                    dp.contains("/$normalizedRel/")
            }
        } else emptyList()

        if (pathMatches.isNotEmpty()) {
            return ImportedPlaylistResult(
                playlistName = folderName,
                matchedTracks = pathMatches.sortedBy { it.filePath.lowercase() },
                scannedFolderHint = relativePath
            )
        }

        // 2. Fallback: walk SAF child audio filenames (supports SD cards & non-standard OEM paths)
        val discoveredNames = collectAudioFilenamesInTree(context, treeUri, treeDocId, maxDepth = 3)
        val byFileName = libraryTracks.groupBy {
            it.filePath.replace('\\', '/').substringAfterLast('/').lowercase()
        }
        val matched = discoveredNames.flatMap { name -> byFileName[name.lowercase()].orEmpty() }
            .distinctBy { it.id }

        return ImportedPlaylistResult(
            playlistName = folderName,
            matchedTracks = matched,
            scannedFolderHint = relativePath.ifBlank { folderName }
        )
    }

    /**
     * Parses a standard .m3u / .m3u8 playlist file and matches tracks against the local library.
     */
    fun importM3u8UriAsPlaylist(
        context: Context,
        uri: Uri,
        libraryTracks: List<Track>
    ): ImportedPlaylistResult {
        val rawText = context.contentResolver.openInputStream(uri)?.use {
            InputSanitizer.readBoundedUtf8(it, maxBytes = 5 * 1024 * 1024)
        }.orEmpty()
        val fallbackName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.substringBeforeLast('.')
            ?.ifBlank { "Imported Playlist" }
            ?: "Imported Playlist"

        return parseM3u8Content(rawText, fallbackName, libraryTracks)
    }

    fun parseM3u8Content(
        rawText: String,
        fallbackName: String,
        libraryTracks: List<Track>
    ): ImportedPlaylistResult {
        var playlistName = fallbackName
        val pathEntries = mutableListOf<String>()
        rawText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    val headerName = trimmed.substringAfter(":").trim()
                    if (headerName.isNotBlank()) playlistName = headerName
                }
                trimmed.isNotEmpty() && !trimmed.startsWith("#") -> {
                    pathEntries += trimmed
                }
            }
        }

        val byFullPath = libraryTracks.associateBy { it.filePath.replace('\\', '/').lowercase() }
        val byFileName = libraryTracks.associateBy {
            it.filePath.replace('\\', '/').substringAfterLast('/').lowercase()
        }
        val matched = pathEntries.mapNotNull { entry ->
            val norm = entry.replace('\\', '/').lowercase()
            byFullPath[norm] ?: byFileName[norm.substringAfterLast('/')]
        }.distinctBy { it.id }

        return ImportedPlaylistResult(
            playlistName = playlistName,
            matchedTracks = matched,
            scannedFolderHint = "${pathEntries.size} entries"
        )
    }

    fun extractRelativePathFromTreeId(treeDocId: String): String {
        val afterColon = treeDocId.substringAfter(':', treeDocId)
        return afterColon.replace('\\', '/').trim('/')
    }

    private fun collectAudioFilenamesInTree(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        maxDepth: Int
    ): Set<String> {
        if (parentDocId.isBlank() || maxDepth < 0) return emptySet()
        val out = linkedSetOf<String>()
        val childrenUri = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        }.getOrNull() ?: return out

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0).orEmpty()
                    val name = cursor.getString(1).orEmpty()
                    val mime = cursor.getString(2).orEmpty()
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (maxDepth > 0) {
                            out.addAll(collectAudioFilenamesInTree(context, treeUri, docId, maxDepth - 1))
                        }
                    } else if (mime.startsWith("audio/") || isAudioExtension(name)) {
                        out.add(name)
                    }
                }
            }
        }
        return out
    }

    private fun isAudioExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("mp3", "flac", "m4a", "mp4", "aac", "ogg", "opus", "wav", "alac", "aiff", "aif", "webm", "wma")
    }

    /**
     * Phase 3 Harmonic / Energy Smart Reorder: sequences any playlist along a smooth DJ energy arc
     * (warm-up -> peak -> cool-down) while minimizing consecutive same-artist repeats.
     */
    fun smartReorderByEnergyArc(
        tracks: List<Track>,
        energyByTrackId: Map<Long, Float>
    ): List<Track> {
        if (tracks.size <= 2) return tracks
        val remaining = tracks.toMutableList()
        val ordered = mutableListOf<Track>()
        val total = remaining.size

        for (step in 0 until total) {
            val t = step.toFloat() / (total - 1).coerceAtLeast(1).toFloat()
            val targetEnergy = if (t <= 0.65f) {
                0.30f + (t / 0.65f) * 0.55f
            } else {
                0.85f - ((t - 0.65f) / 0.35f) * 0.45f
            }
            val prevArtist = ordered.lastOrNull()?.artist?.trim()?.lowercase()
            val bestIdx = remaining.indices.minByOrNull { idx ->
                val tr = remaining[idx]
                val energy = energyByTrackId[tr.id] ?: 0.5f
                val artistPenalty = if (prevArtist != null && tr.artist.trim().lowercase() == prevArtist) 0.45f else 0f
                abs(energy - targetEnergy) + artistPenalty
            } ?: 0
            ordered += remaining.removeAt(bestIdx)
        }
        return ordered
    }
}
