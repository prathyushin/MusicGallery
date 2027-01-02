package com.prathyushin.musicgallery.data

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

enum class OfflineDownloadStatus(val label: String) {
    QUEUED("Queued"),
    WAITING_WIFI("Waiting for Wi-Fi"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    COMPLETED("Downloaded"),
    FAILED("Failed")
}

data class OfflineDownloadTask(
    val taskId: String,
    val track: Track,
    val sourceName: String,
    val status: OfflineDownloadStatus = OfflineDownloadStatus.QUEUED,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val localUri: String? = null,
    val localArtworkPath: String? = null,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val addedAtEpochMs: Long = System.currentTimeMillis()
) {
    /**
     * Returns a playable [Track] in every state:
     * - While queued, paused, or downloading: returns the live stream track ("play while downloading").
     * - Once completed: returns the saved local offline track with cached artwork.
     */
    fun effectiveTrack(): Track {
        val savedUri = localUri?.takeIf { it.isNotBlank() }
        val savedArt = localArtworkPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { "file://$it" }
            ?: track.artworkUri
        return if (status == OfflineDownloadStatus.COMPLETED && savedUri != null) {
            track.copy(
                contentUri = savedUri,
                filePath = savedUri,
                artworkUri = savedArt,
                folderName = sourceName.ifBlank { "Downloaded" },
                source = TrackSource.LocalFile(
                    contentUri = savedUri,
                    filePath = savedUri,
                    fileSizeBytes = bytesDownloaded.coerceAtLeast(0L)
                )
            )
        } else {
            track.copy(
                artworkUri = savedArt,
                folderName = sourceName.ifBlank { track.folderName }
            )
        }
    }
}

/**
 * Queue-based offline download manager for legal open-license music tracks.
 *
 * Features:
 * - Multi-track offline queue with pause, resume, retry, and cancel controls
 * - Real-time per-track progress updates via [StateFlow]
 * - Dedicated local artwork caching + MediaStore metadata saving (`Music/MusicGallery`)
 * - Play-while-downloading support via [OfflineDownloadTask.effectiveTrack]
 * - Wi-Fi-only / auto-download-on-Wi-Fi policy with live [ConnectivityManager] listener
 * - Strict [DownloadSecurityGuard] validation (legal allowlist, MIME & magic-byte checks, caps)
 */
object OfflineDownloadManager {
    private const val PREFS_NAME = "music_gallery_offline_downloads_v1"
    private const val KEY_TASKS_JSON = "tasks_json"
    private const val KEY_WIFI_ONLY = "wifi_only_downloads"
    private const val TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 25_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)
    private val processingLock = AtomicBoolean(false)

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activeTaskId: String? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var onDownloadCompletedCallback: ((OfflineDownloadTask) -> Unit)? = null

    @Volatile
    private var onDownloadFailedCallback: ((OfflineDownloadTask, String) -> Unit)? = null

    private val _tasks = MutableStateFlow<List<OfflineDownloadTask>>(emptyList())
    val tasks: StateFlow<List<OfflineDownloadTask>> = _tasks.asStateFlow()

    private val _wifiOnlyDownloads = MutableStateFlow(true)
    val wifiOnlyDownloads: StateFlow<Boolean> = _wifiOnlyDownloads.asStateFlow()

    fun initialize(
        context: Context,
        onCompleted: ((OfflineDownloadTask) -> Unit)? = null,
        onFailed: ((OfflineDownloadTask, String) -> Unit)? = null
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        if (onCompleted != null) onDownloadCompletedCallback = onCompleted
        if (onFailed != null) onDownloadFailedCallback = onFailed
        if (!initialized.compareAndSet(false, true)) return

        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _wifiOnlyDownloads.value = prefs.getBoolean(KEY_WIFI_ONLY, true)
        val restored = deserializeTasks(prefs.getString(KEY_TASKS_JSON, null))
            .map { task ->
                // Any in-flight task from a previous process resumes cleanly as QUEUED
                if (task.status == OfflineDownloadStatus.DOWNLOADING) {
                    task.copy(status = OfflineDownloadStatus.QUEUED)
                } else {
                    task
                }
            }
        _tasks.value = restored
        registerWifiCallback(ctx)
        kickQueue(ctx)
    }

    fun setWifiOnly(context: Context, enabled: Boolean) {
        val ctx = context.applicationContext
        appContext = ctx
        _wifiOnlyDownloads.value = enabled
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WIFI_ONLY, enabled)
            .apply()
        if (!enabled) {
            // Release any tasks waiting for Wi-Fi
            _tasks.update { list ->
                list.map {
                    if (it.status == OfflineDownloadStatus.WAITING_WIFI) {
                        it.copy(status = OfflineDownloadStatus.QUEUED, errorMessage = null)
                    } else it
                }
            }
            persist(ctx)
            kickQueue(ctx)
        }
    }

    /**
     * Enqueues a remote track into the offline download queue.
     * If already completed, returns the existing completed task without re-downloading.
     */
    fun enqueue(
        context: Context,
        track: Track,
        sourceName: String = normalizeSourceBadge(track.folderName.ifBlank { track.album })
    ): OfflineDownloadTask {
        val ctx = context.applicationContext
        initialize(ctx)
        val id = taskIdFor(track)
        val existing = _tasks.value.firstOrNull { it.taskId == id }
        if (existing != null) {
            if (existing.status == OfflineDownloadStatus.FAILED || existing.status == OfflineDownloadStatus.PAUSED) {
                resume(ctx, id)
            }
            return _tasks.value.firstOrNull { it.taskId == id } ?: existing
        }

        val initialStatus = if (_wifiOnlyDownloads.value && !isOnUnmeteredWifi(ctx)) {
            OfflineDownloadStatus.WAITING_WIFI
        } else {
            OfflineDownloadStatus.QUEUED
        }
        val task = OfflineDownloadTask(
            taskId = id,
            track = track,
            sourceName = normalizeSourceBadge(sourceName),
            status = initialStatus
        )
        _tasks.update { listOf(task) + it }
        persist(ctx)
        kickQueue(ctx)
        return task
    }

    fun pause(context: Context, taskId: String) {
        val ctx = context.applicationContext
        if (activeTaskId == taskId) {
            activeJob?.cancel()
        }
        _tasks.update { list ->
            list.map {
                if (it.taskId == taskId && it.status != OfflineDownloadStatus.COMPLETED) {
                    it.copy(status = OfflineDownloadStatus.PAUSED, errorMessage = null)
                } else it
            }
        }
        persist(ctx)
    }

    fun resume(context: Context, taskId: String) {
        val ctx = context.applicationContext
        val nextStatus = if (_wifiOnlyDownloads.value && !isOnUnmeteredWifi(ctx)) {
            OfflineDownloadStatus.WAITING_WIFI
        } else {
            OfflineDownloadStatus.QUEUED
        }
        _tasks.update { list ->
            list.map {
                if (it.taskId == taskId && it.status != OfflineDownloadStatus.COMPLETED) {
                    it.copy(status = nextStatus, errorMessage = null)
                } else it
            }
        }
        persist(ctx)
        kickQueue(ctx)
    }

    fun retry(context: Context, taskId: String) {
        val ctx = context.applicationContext
        _tasks.update { list ->
            list.map {
                if (it.taskId == taskId) {
                    it.copy(
                        status = OfflineDownloadStatus.QUEUED,
                        progress = 0f,
                        bytesDownloaded = 0L,
                        errorMessage = null,
                        retryCount = it.retryCount + 1
                    )
                } else it
            }
        }
        persist(ctx)
        kickQueue(ctx)
    }

    fun removeTask(context: Context, taskId: String) {
        val ctx = context.applicationContext
        if (activeTaskId == taskId) {
            activeJob?.cancel()
        }
        val target = _tasks.value.firstOrNull { it.taskId == taskId }
        target?.localArtworkPath?.let { path ->
            runCatching { File(path).delete() }
        }
        _tasks.update { list -> list.filterNot { it.taskId == taskId } }
        persist(ctx)
        kickQueue(ctx)
    }

    fun taskForTrack(track: Track): OfflineDownloadTask? {
        val id = taskIdFor(track)
        return _tasks.value.firstOrNull { it.taskId == id }
    }

    fun taskIdFor(track: Track): String {
        val key = track.stableTrackKey.ifBlank {
            "${track.title.trim().lowercase()}|${track.artist.trim().lowercase()}|${track.contentUri.orEmpty()}"
        }
        return "dl_${abs(key.hashCode())}"
    }

    fun normalizeSourceBadge(raw: String): String {
        val lower = raw.trim().lowercase()
        return when {
            lower.contains("free music archive") || lower == "fma" -> "Free Music Archive"
            lower.contains("archive") -> "Internet Archive"
            lower.contains("openverse") -> "Openverse"
            lower.contains("audius") -> "Audius"
            lower.contains("funkwhale") -> "Funkwhale"
            lower.contains("ccmixter") -> "ccMixter"
            lower.contains("musopen") -> "Musopen"
            lower.contains("jamendo") -> "Jamendo"
            lower.contains("librivox") -> "LibriVox"
            lower.contains("podcast") -> "Podcast"
            lower.contains("subsonic") || lower.contains("navidrome") || lower.contains("jellyfin") -> "My Server"
            raw.isBlank() -> "Open Music"
            else -> raw.trim().take(28)
        }
    }

    fun formatDownloadBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) "%.1f MB".format(mb) else "%d KB".format(kb.toLong().coerceAtLeast(1L))
    }

    internal fun isOnUnmeteredWifi(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching true
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(true)

    private fun registerWifiCallback(context: Context) {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val hasWaiting = _tasks.value.any { it.status == OfflineDownloadStatus.WAITING_WIFI }
                    if (hasWaiting) {
                        _tasks.update { list ->
                            list.map {
                                if (it.status == OfflineDownloadStatus.WAITING_WIFI) {
                                    it.copy(status = OfflineDownloadStatus.QUEUED, errorMessage = null)
                                } else it
                            }
                        }
                        persist(context)
                        kickQueue(context)
                    }
                }
            })
        }
    }

    private fun kickQueue(context: Context) {
        if (!processingLock.compareAndSet(false, true)) return
        scope.launch {
            try {
                while (isActive) {
                    val next = _tasks.value.lastOrNull { it.status == OfflineDownloadStatus.QUEUED }
                        ?: break
                    if (_wifiOnlyDownloads.value && !isOnUnmeteredWifi(context)) {
                        _tasks.update { list ->
                            list.map {
                                if (it.status == OfflineDownloadStatus.QUEUED) {
                                    it.copy(status = OfflineDownloadStatus.WAITING_WIFI)
                                } else it
                            }
                        }
                        persist(context)
                        break
                    }
                    activeTaskId = next.taskId
                    val job = scope.launch { executeTask(context, next) }
                    activeJob = job
                    job.join()
                    activeJob = null
                    activeTaskId = null
                }
            } finally {
                processingLock.set(false)
                // Re-check in case a new task arrived while releasing the lock
                if (_tasks.value.any { it.status == OfflineDownloadStatus.QUEUED } &&
                    (!_wifiOnlyDownloads.value || isOnUnmeteredWifi(context))
                ) {
                    kickQueue(context)
                }
            }
        }
    }

    private suspend fun executeTask(context: Context, task: OfflineDownloadTask) = withContext(Dispatchers.IO) {
        updateTask(task.taskId) {
            it.copy(status = OfflineDownloadStatus.DOWNLOADING, errorMessage = null)
        }
        val track = task.track
        val rawUrl = track.contentUri?.trim().orEmpty()
        var slotAcquired = false
        val safeTitle = track.title.replace(Regex("[^A-Za-z0-9_\\- ]"), "").trim().ifBlank { "OpenMusicTrack" }
        val fileName = "${safeTitle.take(64)}.mp3"
        val stagingFile = File(context.cacheDir, "mg_dl_${System.currentTimeMillis()}_${abs(fileName.hashCode())}.part")

        try {
            val streamUrl = DownloadSecurityGuard.validateMusicDownloadUrl(rawUrl).getOrThrow()
            if (!DownloadSecurityGuard.isPermittedOpenLicense(track.album)) {
                throw SecurityException("Track license does not permit offline download")
            }
            DownloadSecurityGuard.acquireDownloadSlot(context).getOrThrow()
            slotAcquired = true

            val conn = InputSanitizer.openSafePublicHttpsConnection(
                rawUrl = streamUrl,
                allowHttpStream = false,
                connectTimeoutMs = TIMEOUT_MS,
                readTimeoutMs = READ_TIMEOUT_MS,
                headers = mapOf("User-Agent" to AppVersion.USER_AGENT)
            )
            var bytesWritten = 0L
            var contentLength = -1L
            try {
                if (conn.responseCode !in 200..299) {
                    error("Server returned HTTP ${conn.responseCode}")
                }
                DownloadSecurityGuard.validateMusicDownloadUrl(conn.url.toString()).getOrThrow()
                DownloadSecurityGuard.validateAudioContentType(conn.contentType).getOrThrow()
                contentLength = conn.contentLengthLong

                stagingFile.outputStream().use { out ->
                    conn.inputStream.use { input ->
                        val headerBuf = ByteArray(64)
                        val headerRead = input.read(headerBuf)
                        if (headerRead < 4 || !DownloadSecurityGuard.isValidAudioMagicBytes(headerBuf, headerRead)) {
                            throw SecurityException("Downloaded file is not a valid audio format")
                        }
                        out.write(headerBuf, 0, headerRead)
                        bytesWritten += headerRead

                        val buffer = ByteArray(16 * 1024)
                        var lastUiEmitMs = System.currentTimeMillis()
                        while (true) {
                            if (!isActive) throw CancellationException("Paused or cancelled")
                            val n = input.read(buffer)
                            if (n == -1) break
                            bytesWritten += n
                            if (bytesWritten > DownloadSecurityGuard.MAX_TRACK_BYTES) {
                                throw SecurityException("File exceeds maximum offline track size")
                            }
                            out.write(buffer, 0, n)
                            val now = System.currentTimeMillis()
                            if (now - lastUiEmitMs >= 160L) {
                                lastUiEmitMs = now
                                val pct = if (contentLength > 0L) {
                                    (bytesWritten.toFloat() / contentLength.toFloat()).coerceIn(0f, 0.99f)
                                } else {
                                    (bytesWritten.toFloat() / (6f * 1024f * 1024f)).coerceIn(0.05f, 0.95f)
                                }
                                updateTask(task.taskId) {
                                    it.copy(
                                        progress = pct,
                                        bytesDownloaded = bytesWritten,
                                        totalBytes = contentLength
                                    )
                                }
                            }
                        }
                    }
                }
                if (bytesWritten < DownloadSecurityGuard.MIN_AUDIO_BYTES) {
                    throw SecurityException("Downloaded audio file was incomplete")
                }
            } finally {
                conn.disconnect()
            }

            // Save verified audio atomically to MediaStore / Music/MusicGallery
            val savedUri = commitToMediaStore(context, stagingFile, fileName, track)
            // Cache track artwork locally so Downloaded library displays covers offline
            val cachedArtPath = cacheArtworkLocally(context, task.taskId, track.artworkUri)

            DownloadSecurityGuard.recordDownloadSuccess(context, bytesWritten)

            val completedTask = updateTask(task.taskId) {
                it.copy(
                    status = OfflineDownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesDownloaded = bytesWritten,
                    totalBytes = if (contentLength > 0L) contentLength else bytesWritten,
                    localUri = savedUri,
                    localArtworkPath = cachedArtPath,
                    errorMessage = null
                )
            }
            persist(context)
            if (completedTask != null) {
                onDownloadCompletedCallback?.invoke(completedTask)
            }
        } catch (ce: CancellationException) {
            // Respect user pause/cancel without marking FAILED
            val current = _tasks.value.firstOrNull { it.taskId == task.taskId }
            if (current != null && current.status == OfflineDownloadStatus.DOWNLOADING) {
                updateTask(task.taskId) { it.copy(status = OfflineDownloadStatus.PAUSED) }
                persist(context)
            }
            throw ce
        } catch (t: Throwable) {
            val reason = t.message?.take(140) ?: "Download failed"
            val failedTask = updateTask(task.taskId) {
                it.copy(
                    status = OfflineDownloadStatus.FAILED,
                    errorMessage = reason
                )
            }
            persist(context)
            if (failedTask != null) {
                onDownloadFailedCallback?.invoke(failedTask, reason)
            }
        } finally {
            if (stagingFile.exists()) runCatching { stagingFile.delete() }
            if (slotAcquired) DownloadSecurityGuard.releaseDownloadSlot()
        }
    }

    private fun commitToMediaStore(
        context: Context,
        stagingFile: File,
        fileName: String,
        track: Track
    ): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.TITLE, track.title)
                put(MediaStore.Audio.Media.ARTIST, track.artist)
                put(MediaStore.Audio.Media.ALBUM, track.album)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/MusicGallery")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to save download to Music/MusicGallery")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    stagingFile.inputStream().use { verifiedIn -> verifiedIn.copyTo(out) }
                } ?: error("Unable to write audio output")
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "MusicGallery"
            )
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            stagingFile.copyTo(outFile, overwrite = true)
            outFile.toURI().toString()
        }
    }

    internal fun resolveSafeArtworkFile(artDir: File, taskId: String): File? {
        val safeId = taskId.trim()
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .trim('_')
            .take(96)
        if (safeId.isBlank()) return null
        val baseCanonical = runCatching { artDir.canonicalPath }.getOrNull() ?: return null
        val candidate = File(artDir, "$safeId.jpg")
        val candidateCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        if (!candidateCanonical.startsWith(baseCanonical + File.separator)) return null
        return candidate
    }

    internal fun readBoundedArtworkBytes(
        input: java.io.InputStream,
        minBytes: Int = 256,
        maxBytes: Int = 4 * 1024 * 1024
    ): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return if (total >= minBytes) out.toByteArray() else null
    }

    private fun cacheArtworkLocally(context: Context, taskId: String, artworkUrl: String?): String? {
        val clean = artworkUrl?.trim().orEmpty()
        if (clean.isBlank() || !InputSanitizer.isSafePublicHttpsUrl(clean, allowHttpStream = false)) return null
        return runCatching {
            val artDir = File(context.filesDir, "downloaded_art").apply { if (!exists()) mkdirs() }
            val outFile = resolveSafeArtworkFile(artDir, taskId) ?: return@runCatching null
            val conn = InputSanitizer.openSafePublicHttpsConnection(
                rawUrl = clean,
                allowHttpStream = false,
                connectTimeoutMs = 5_000,
                readTimeoutMs = 8_000,
                headers = mapOf("User-Agent" to AppVersion.USER_AGENT)
            )
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val bytes = conn.inputStream.use { readBoundedArtworkBytes(it) } ?: return@runCatching null
                outFile.writeBytes(bytes)
                outFile.absolutePath
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun updateTask(
        taskId: String,
        transform: (OfflineDownloadTask) -> OfflineDownloadTask
    ): OfflineDownloadTask? {
        var updated: OfflineDownloadTask? = null
        _tasks.update { list ->
            list.map { item ->
                if (item.taskId == taskId) {
                    transform(item).also { updated = it }
                } else item
            }
        }
        return updated
    }

    private fun persist(context: Context) {
        val json = serializeTasks(_tasks.value)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TASKS_JSON, json)
            .apply()
    }

    private fun encField(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")

    private fun decField(value: String): String =
        runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    internal fun serializeTasks(tasks: List<OfflineDownloadTask>): String {
        return tasks.take(150).joinToString("\n") { task ->
            val t = task.track
            listOf(
                encField(task.taskId),
                encField(task.sourceName),
                task.status.name,
                task.progress.toString(),
                task.bytesDownloaded.toString(),
                task.totalBytes.toString(),
                encField(task.localUri.orEmpty()),
                encField(task.localArtworkPath.orEmpty()),
                encField(task.errorMessage.orEmpty()),
                task.retryCount.toString(),
                task.addedAtEpochMs.toString(),
                t.id.toString(),
                encField(t.title),
                encField(t.artist),
                encField(t.album),
                t.durationMs.toString(),
                encField(t.artworkUri.orEmpty()),
                encField(t.contentUri.orEmpty()),
                encField(t.folderName),
                encField(t.stableTrackKey)
            ).joinToString("|")
        }
    }

    internal fun deserializeTasks(raw: String?): List<OfflineDownloadTask> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size < 20) return@mapNotNull null
                val taskId = decField(parts[0]).trim()
                val title = decField(parts[12]).trim()
                if (taskId.isEmpty() || title.isEmpty()) return@mapNotNull null
                val status = runCatching {
                    OfflineDownloadStatus.valueOf(parts[2])
                }.getOrDefault(OfflineDownloadStatus.QUEUED)
                val contentUri = decField(parts[17]).takeIf { it.isNotBlank() }
                val track = Track(
                    id = parts[11].toLongOrNull() ?: -abs(taskId.hashCode().toLong()),
                    title = title,
                    artist = decField(parts[13]).ifBlank { "Unknown Artist" },
                    album = decField(parts[14]).ifBlank { "Open Music" },
                    durationMs = parts[15].toLongOrNull() ?: 0L,
                    artworkUri = decField(parts[16]).takeIf { it.isNotBlank() },
                    contentUri = contentUri,
                    folderName = decField(parts[18]).ifBlank { "Open Music" },
                    filePath = contentUri.orEmpty(),
                    stableTrackKey = decField(parts[19])
                )
                OfflineDownloadTask(
                    taskId = taskId,
                    track = track,
                    sourceName = decField(parts[1]).ifBlank { "Open Music" },
                    status = status,
                    progress = parts[3].toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f,
                    bytesDownloaded = parts[4].toLongOrNull() ?: 0L,
                    totalBytes = parts[5].toLongOrNull() ?: -1L,
                    localUri = decField(parts[6]).takeIf { it.isNotBlank() },
                    localArtworkPath = decField(parts[7]).takeIf { it.isNotBlank() },
                    errorMessage = decField(parts[8]).takeIf { it.isNotBlank() },
                    retryCount = parts[9].toIntOrNull() ?: 0,
                    addedAtEpochMs = parts[10].toLongOrNull() ?: System.currentTimeMillis()
                )
            }
            .toList()
    }

    internal fun resetForTest() {
        activeJob?.cancel()
        activeJob = null
        activeTaskId = null
        processingLock.set(false)
        initialized.set(false)
        _tasks.value = emptyList()
        _wifiOnlyDownloads.value = true
    }
}
