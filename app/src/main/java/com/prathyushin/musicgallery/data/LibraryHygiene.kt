package com.prathyushin.musicgallery.data

import android.content.Context
import android.net.Uri
import com.prathyushin.musicgallery.model.Track
import java.io.File

data class DuplicateGroup(
    val key: String,
    val title: String,
    val artist: String,
    val tracks: List<Track>,
    val reclaimableBytes: Long
)

object LibraryHygiene {

    fun findDuplicateTracks(tracks: List<Track>): List<DuplicateGroup> {
        if (tracks.size < 2) return emptyList()
        val grouped = tracks.groupBy { t ->
            val normTitle = t.title.trim().lowercase()
            val normArtist = t.artist.trim().lowercase()
            val durBucket = t.durationMs / 2000L
            "$normTitle|$normArtist|$durBucket"
        }
        return grouped.entries
            .filter { it.value.size > 1 }
            .map { (key, list) ->
                val first = list.first()
                val sizes = list.drop(1).sumOf { track ->
                    runCatching { File(track.filePath).length() }.getOrDefault(0L)
                }
                DuplicateGroup(
                    key = key,
                    title = first.title,
                    artist = first.artist,
                    tracks = list,
                    reclaimableBytes = sizes
                )
            }
            .sortedByDescending { it.tracks.size }
    }

    fun formatM3u8(playlistName: String, tracks: List<Track>): String {
        val sb = StringBuilder()
        sb.append("#EXTM3U\n")
        sb.append("#PLAYLIST:").append(playlistName).append("\n")
        for (t in tracks) {
            val sec = (t.durationMs / 1000L).coerceAtLeast(0L)
            sb.append("#EXTINF:").append(sec).append(",").append(t.artist).append(" - ").append(t.title).append("\n")
            sb.append(t.filePath.ifBlank { t.contentUri }).append("\n")
        }
        return sb.toString()
    }

    fun exportM3u8ToUri(
        context: Context,
        uri: Uri,
        playlistName: String,
        tracks: List<Track>
    ): Result<Int> = runCatching {
        val content = formatM3u8(playlistName, tracks)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("Unable to open export file")
        tracks.size
    }
}
