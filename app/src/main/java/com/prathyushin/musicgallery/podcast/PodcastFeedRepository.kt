package com.prathyushin.musicgallery.podcast

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.prathyushin.musicgallery.data.DownloadSecurityGuard
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.model.PodcastEpisode
import com.prathyushin.musicgallery.model.PodcastShow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class PodcastFeedRepository {
    suspend fun load(feedUrl: String): Result<PodcastFeed> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = InputSanitizer.openSafePublicHttpsConnection(
                rawUrl = feedUrl,
                allowHttpStream = false,
                connectTimeoutMs = 10_000,
                readTimeoutMs = 15_000,
                headers = mapOf("User-Agent" to "MusicGallery/6.1")
            )
            try {
                if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
                val xml = connection.inputStream.use { input ->
                    InputSanitizer.readBoundedUtf8(input, maxBytes = 5 * 1024 * 1024)
                }
                parse(xml.byteInputStream(Charsets.UTF_8), feedUrl)
            } finally {
                connection.disconnect()
            }
        }
    }

    fun getDownloadedFile(context: Context, episode: PodcastEpisode): File? {
        val file = File(podcastsDir(context), "${sanitizeId(episode.id)}.mp3")
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    fun getDownloadedEpisodeIds(context: Context): Set<String> {
        val dir = podcastsDir(context)
        return dir.listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.name.endsWith(".mp3") && it.length() > 0L }
            ?.map { it.name.removeSuffix(".mp3") }
            ?.toSet()
            ?: emptySet()
    }

    fun getTotalDownloadBytes(context: Context): Long {
        return podcastsDir(context).listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }

    fun resolvePlayableEpisode(context: Context, episode: PodcastEpisode): PodcastEpisode {
        val localFile = getDownloadedFile(context, episode) ?: return episode
        return episode.copy(audioUrl = Uri.fromFile(localFile).toString())
    }

    suspend fun downloadEpisode(context: Context, episode: PodcastEpisode): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawUrl = episode.audioUrl ?: error("Episode has no audio URL")
                val url = DownloadSecurityGuard.validatePodcastDownloadUrl(rawUrl).getOrThrow()
                DownloadSecurityGuard.acquireDownloadSlot(context).getOrThrow()

                val dir = podcastsDir(context)
                val target = File(dir, "${sanitizeId(episode.id)}.mp3")
                val temp = File(dir, "${sanitizeId(episode.id)}.tmp")

                try {
                    val connection = InputSanitizer.openSafePublicHttpsConnection(
                        rawUrl = url,
                        allowHttpStream = false,
                        connectTimeoutMs = 15_000,
                        readTimeoutMs = 60_000,
                        headers = mapOf("User-Agent" to "MusicGallery/6.1")
                    )
                    val bytesWritten: Long = try {
                        if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
                        DownloadSecurityGuard.validatePodcastDownloadUrl(connection.url.toString()).getOrThrow()
                        DownloadSecurityGuard.validateAudioContentType(connection.contentType).getOrThrow()
                        connection.inputStream.use { input ->
                            FileOutputStream(temp).use { output ->
                                DownloadSecurityGuard.copyVerifiedAudioStream(
                                    input = input,
                                    output = output,
                                    maxBytes = DownloadSecurityGuard.MAX_PODCAST_BYTES
                                )
                            }
                        }
                    } finally {
                        connection.disconnect()
                    }
                    if (target.exists()) target.delete()
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                        temp.delete()
                    }
                    DownloadSecurityGuard.recordDownloadSuccess(context, bytesWritten)
                    target
                } catch (e: Throwable) {
                    if (temp.exists()) runCatching { temp.delete() }
                    throw e
                } finally {
                    DownloadSecurityGuard.releaseDownloadSlot()
                }
            }
        }

    fun deleteDownload(context: Context, episode: PodcastEpisode): Boolean {
        val file = File(podcastsDir(context), "${sanitizeId(episode.id)}.mp3")
        return !file.exists() || file.delete()
    }

    private fun podcastsDir(context: Context): File =
        File(context.filesDir, "podcasts").apply { mkdirs() }

    private fun sanitizeId(id: String): String =
        id.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun parse(input: java.io.InputStream, feedUrl: String): PodcastFeed {
        val parser = Xml.newPullParser().apply { setInput(input, "UTF-8") }
        var event = parser.eventType
        var inChannel = false
        var inItem = false
        var channelTitle = "Podcast"
        var channelAuthor = ""
        var channelDescription = ""
        var channelImage: String? = null
        var currentTitle = ""
        var currentDescription = ""
        var currentAudio: String? = null
        var currentPublished = 0L
        var currentDuration = 0L
        val episodes = mutableListOf<PodcastEpisode>()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                    "channel" -> inChannel = true
                    "item", "entry" -> {
                        inItem = true
                        currentTitle = ""
                        currentDescription = ""
                        currentAudio = null
                        currentPublished = 0L
                        currentDuration = 0L
                    }
                    "title" -> {
                        val value = parser.nextText().trim()
                        if (inItem) currentTitle = value else if (inChannel) channelTitle = value
                    }
                    "description", "summary", "content:encoded" -> {
                        val value = parser.nextText().trim()
                        if (inItem) currentDescription = value else if (inChannel) channelDescription = value
                    }
                    "author", "itunes:author", "dc:creator" -> {
                        val value = parser.nextText().trim()
                        if (!inItem && inChannel) channelAuthor = value
                    }
                    "image", "itunes:image" -> if (!inItem) {
                        val href = parser.getAttributeValue(null, "href")
                        if (!href.isNullOrBlank()) channelImage = href
                    }
                    "url" -> if (!inItem && inChannel && channelImage.isNullOrBlank()) {
                        val candidate = parser.nextText().trim()
                        if (candidate.startsWith("http")) channelImage = candidate
                    }
                    "enclosure" -> if (inItem) {
                        currentAudio = parser.getAttributeValue(null, "url")
                    }
                    "link" -> if (inItem && currentAudio == null) {
                        val rel = parser.getAttributeValue(null, "rel")
                        val type = parser.getAttributeValue(null, "type")
                        if (rel == "enclosure" || type?.startsWith("audio/") == true) currentAudio = parser.getAttributeValue(null, "href") ?: parser.getAttributeValue(null, "url")
                    }
                    "pubdate", "published", "updated" -> if (inItem) {
                        currentPublished = parseDate(parser.nextText())
                    }
                    "itunes:duration" -> if (inItem) currentDuration = parseDuration(parser.nextText())
                }
                XmlPullParser.END_TAG -> when (parser.name.lowercase()) {
                    "item", "entry" -> {
                        if (currentAudio != null && currentTitle.isNotBlank()) {
                            episodes += PodcastEpisode(
                                id = "$feedUrl#$currentTitle".hashCode().toString(),
                                showId = feedUrl,
                                title = currentTitle,
                                description = currentDescription,
                                audioUrl = currentAudio,
                                publishedAt = currentPublished,
                                durationMs = currentDuration,
                                artworkUrl = channelImage
                            )
                        }
                        inItem = false
                    }
                    "channel" -> inChannel = false
                }
            }
            event = parser.next()
        }

        val show = PodcastShow(
            id = feedUrl,
            title = channelTitle,
            author = channelAuthor,
            artworkUrl = channelImage,
            feedUrl = feedUrl,
            description = channelDescription
        )
        return PodcastFeed(show, episodes)
    }

    private fun parseDuration(value: String): Long {
        val parts = value.trim().split(":")
        return when (parts.size) {
            3 -> (parts[0].toLongOrNull() ?: 0) * 3_600_000 + (parts[1].toLongOrNull() ?: 0) * 60_000 + (parts[2].toLongOrNull() ?: 0) * 1_000
            2 -> (parts[0].toLongOrNull() ?: 0) * 60_000 + (parts[1].toLongOrNull() ?: 0) * 1_000
            else -> (value.toLongOrNull() ?: 0) * 1_000
        }
    }

    private fun parseDate(value: String): Long = 0L
}

data class PodcastFeed(val show: PodcastShow, val episodes: List<PodcastEpisode>)
