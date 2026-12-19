package com.prathyushin.musicgallery.data

import android.content.Context
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Enforces anti-bulk download caps, legal open-catalog source allowlists,
 * and binary/MIME security verification on all offline audio downloads.
 */
object DownloadSecurityGuard {

    // Strict anti-bulk rate & storage caps
    const val MAX_CONCURRENT_DOWNLOADS = 1
    const val MIN_COOLDOWN_MS = 15_000L
    const val MAX_DOWNLOADS_PER_HOUR = 5
    const val MAX_DOWNLOADS_PER_DAY = 15
    const val MAX_TRACK_BYTES = 150L * 1024 * 1024
    const val MAX_PODCAST_BYTES = 250L * 1024 * 1024
    const val MAX_TOTAL_OFFLINE_BYTES = 1_500L * 1024 * 1024 // 1.5 GB total cap
    const val MIN_AUDIO_BYTES = 1024L

    private const val ONE_HOUR_MS = 60L * 60L * 1000L
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    private const val PREFS_NAME = "music_gallery_download_guard_v1"
    private const val KEY_TIMESTAMPS = "download_timestamps_csv"
    private const val KEY_TOTAL_BYTES = "total_downloaded_bytes"

    private val activeDownloadLock = AtomicBoolean(false)

    // Verified legal Creative Commons / Public Domain / Open-License hosts for music downloads
    private val ALLOWED_MUSIC_DOWNLOAD_DOMAINS = setOf(
        "archive.org",
        "jamendo.com",
        "jamendo.org",
        "wikimedia.org",
        "musopen.org",
        "ccmixter.org",
        "librivox.org",
        "openverse.org",
        "freesound.org",
        "xeno-canto.org",
        "freemusicarchive.org",
        "loc.gov",
        "imslp.org"
    )

    // Explicitly blocked commercial DRM, stream-ripping, piracy, and non-downloadable radio hosts
    private val BLOCKED_ILLEGAL_OR_RESTRICTED_DOMAINS = setOf(
        "youtube.com",
        "youtu.be",
        "googlevideo.com",
        "music.youtube.com",
        "spotify.com",
        "scdn.co",
        "music.apple.com",
        "itunes.apple.com",
        "soundcloud.com",
        "sndcdn.com",
        "tidal.com",
        "deezer.com",
        "pandora.com",
        "amazon.com",
        "jiosaavn.com",
        "saavn.com",
        "gaana.com",
        "wynk.in",
        "hungama.com",
        "somafm.com",
        "radioparadise.com",
        "y2mate.com",
        "ytmp3.cc",
        "mp3juices.cc",
        "savefrom.net",
        "snaptube.com",
        "vidmateapp.com",
        "thepiratebay.org",
        "1337x.to"
    )

    private val BLOCKED_URL_KEYWORDS = listOf(
        "magnet:",
        ".torrent",
        ".m3u8",
        ".pls",
        "mp3juice",
        "y2mate",
        "ytmp3",
        "yt-dlp",
        "youtubedl",
        "streamrip",
        "piratebay"
    )

    private val BLOCKED_MIME_PREFIXES = listOf(
        "text/html",
        "text/javascript",
        "application/javascript",
        "application/x-javascript",
        "application/vnd.android.package-archive",
        "application/x-dex",
        "application/x-executable",
        "application/x-msdownload",
        "application/x-sh",
        "application/zip",
        "application/x-rar",
        "application/pdf",
        "text/xml",
        "application/xml"
    )

    private val FORBIDDEN_LICENSE_TOKENS = listOf(
        "all rights reserved",
        "drm",
        "proprietary",
        "no download",
        "copyrighted commercial"
    )

    data class QuotaSnapshot(
        val hourlyUsed: Int,
        val hourlyLimit: Int = MAX_DOWNLOADS_PER_HOUR,
        val dailyUsed: Int,
        val dailyLimit: Int = MAX_DOWNLOADS_PER_DAY,
        val cooldownRemainingSeconds: Long,
        val totalBytesUsed: Long,
        val totalBytesLimit: Long = MAX_TOTAL_OFFLINE_BYTES,
        val isDownloadInProgress: Boolean
    ) {
        val remainingHourly: Int get() = (hourlyLimit - hourlyUsed).coerceAtLeast(0)
        val remainingDaily: Int get() = (dailyLimit - dailyUsed).coerceAtLeast(0)
    }

    /**
     * Validates that a music download URL is a safe public HTTPS URL from a verified
     * legal Creative Commons / Public Domain open-catalog domain (blocking piracy/DRM/rip hosts).
     */
    fun validateMusicDownloadUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (!InputSanitizer.isSafePublicHttpsUrl(trimmed, allowHttpStream = false)) {
            return Result.failure(SecurityException("Blocked: download URL must be a safe public HTTPS address"))
        }
        val lower = trimmed.lowercase()
        if (BLOCKED_URL_KEYWORDS.any { lower.contains(it) }) {
            return Result.failure(SecurityException("Blocked: unsupported or restricted download format"))
        }
        val host = extractHost(trimmed)
            ?: return Result.failure(SecurityException("Blocked: invalid download host"))
        if (matchesAnyDomain(host, BLOCKED_ILLEGAL_OR_RESTRICTED_DOMAINS)) {
            return Result.failure(SecurityException("Blocked: downloading from restricted or commercial streaming hosts is not allowed"))
        }
        if (!matchesAnyDomain(host, ALLOWED_MUSIC_DOWNLOAD_DOMAINS)) {
            return Result.failure(SecurityException("Blocked: music downloads are only permitted from verified open-license catalogs"))
        }
        return Result.success(trimmed)
    }

    /**
     * Validates a podcast episode download URL against SSRF, cleartext HTTP, and piracy/rip hosts.
     */
    fun validatePodcastDownloadUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (!InputSanitizer.isSafePublicHttpsUrl(trimmed, allowHttpStream = false)) {
            return Result.failure(SecurityException("Blocked: podcast download URL must be a safe public HTTPS address"))
        }
        val lower = trimmed.lowercase()
        if (BLOCKED_URL_KEYWORDS.any { lower.contains(it) }) {
            return Result.failure(SecurityException("Blocked: unsupported or restricted download format"))
        }
        val host = extractHost(trimmed)
            ?: return Result.failure(SecurityException("Blocked: invalid podcast host"))
        if (matchesAnyDomain(host, BLOCKED_ILLEGAL_OR_RESTRICTED_DOMAINS)) {
            return Result.failure(SecurityException("Blocked: downloading from restricted or commercial streaming hosts is not allowed"))
        }
        return Result.success(trimmed)
    }

    /**
     * Ensures track license metadata does not carry a forbidden/DRM copyright restriction.
     */
    fun isPermittedOpenLicense(licenseLabel: String?): Boolean {
        val normalized = licenseLabel?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty()) return true
        return FORBIDDEN_LICENSE_TOKENS.none { normalized.contains(it) }
    }

    /**
     * Validates the HTTP Content-Type header before streaming bytes.
     * Blocks HTML error pages, scripts, APKs, and archives.
     */
    fun validateAudioContentType(contentType: String?): Result<Unit> {
        val normalized = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty() || normalized == "application/octet-stream" || normalized == "binary/octet-stream") {
            // Permitted only because copyVerifiedAudioStream enforces strict magic-byte verification
            return Result.success(Unit)
        }
        if (BLOCKED_MIME_PREFIXES.any { normalized.startsWith(it) }) {
            return Result.failure(SecurityException("Blocked: unsafe content type '$normalized' is not audio"))
        }
        if (normalized.startsWith("audio/") || normalized == "application/ogg") {
            return Result.success(Unit)
        }
        return Result.failure(SecurityException("Blocked: unexpected content type '$normalized' (audio required)"))
    }

    /**
     * Inspects file header magic bytes to ensure the downloaded payload is genuine audio
     * and not a disguised APK, ZIP, ELF binary, Windows PE, HTML page, or shell script.
     */
    fun isValidAudioMagicBytes(header: ByteArray, length: Int = header.size): Boolean {
        if (length < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF

        // Explicitly reject dangerous non-audio payloads
        // ZIP / APK / JAR: PK\x03\x04
        if (b0 == 0x50 && b1 == 0x4B && (b2 == 0x03 || b2 == 0x05 || b2 == 0x07)) return false
        // ELF binary: \x7FELF
        if (b0 == 0x7F && b1 == 0x45 && b2 == 0x4C && b3 == 0x46) return false
        // Windows PE / DOS MZ
        if (b0 == 0x4D && b1 == 0x5A) return false
        // Shell script #!
        if (b0 == 0x23 && b1 == 0x21) return false
        // HTML / XML / JSON text
        val prefixAscii = String(header, 0, length.coerceAtMost(16), Charsets.ISO_8859_1).trimStart().lowercase()
        if (prefixAscii.startsWith("<!doc") || prefixAscii.startsWith("<html") ||
            prefixAscii.startsWith("<?xml") || prefixAscii.startsWith("<script") ||
            prefixAscii.startsWith("{")
        ) {
            return false
        }

        // MP3 with ID3v2 tag ("ID3")
        if (b0 == 0x49 && b1 == 0x44 && b2 == 0x33) return true
        // Raw MP3 / ADTS AAC frame sync (11-bit sync 0xFFE0+)
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
            // Valid MPEG audio layer (01, 10, 11) OR ADTS AAC (layer 00 with 0xF0/0xF1/0xF8/0xF9)
            val isMpegLayer = (b1 and 0x06) != 0x00
            val isAdtsAac = (b1 == 0xF1 || b1 == 0xF9 || b1 == 0xF0 || b1 == 0xF8)
            if (isMpegLayer || isAdtsAac) return true
        }
        // OGG / Opus ("OggS")
        if (b0 == 0x4F && b1 == 0x67 && b2 == 0x67 && b3 == 0x53) return true
        // FLAC ("fLaC")
        if (b0 == 0x66 && b1 == 0x4C && b2 == 0x61 && b3 == 0x43) return true
        // WAV / RIFF ("RIFF....WAVE")
        if (length >= 12 &&
            b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
            (header[8].toInt() and 0xFF) == 0x57 &&
            (header[9].toInt() and 0xFF) == 0x41 &&
            (header[10].toInt() and 0xFF) == 0x56 &&
            (header[11].toInt() and 0xFF) == 0x45
        ) {
            return true
        }
        // MP4 / M4A container ("....ftyp")
        if (length >= 8 &&
            (header[4].toInt() and 0xFF) == 0x66 &&
            (header[5].toInt() and 0xFF) == 0x74 &&
            (header[6].toInt() and 0xFF) == 0x79 &&
            (header[7].toInt() and 0xFF) == 0x70
        ) {
            return true
        }
        // WebM / Matroska EBML header (0x1A 0x45 0xDF 0xA3)
        if (b0 == 0x1A && b1 == 0x45 && b2 == 0xDF && b3 == 0xA3) return true

        return false
    }

    /**
     * Streams audio with upfront magic-byte verification, minimum size validation,
     * and strict maximum byte ceiling so malicious or oversized payloads are aborted immediately.
     */
    fun copyVerifiedAudioStream(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long,
        minBytes: Long = MIN_AUDIO_BYTES
    ): Long {
        val buf = ByteArray(16 * 1024)
        val firstRead = input.read(buf)
        if (firstRead <= 0) {
            throw SecurityException("Blocked: empty audio download stream")
        }
        if (!isValidAudioMagicBytes(buf, firstRead)) {
            throw SecurityException("Blocked: downloaded file failed audio security header check")
        }
        var total = firstRead.toLong()
        if (total > maxBytes) {
            throw IllegalArgumentException("Download exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
        }
        output.write(buf, 0, firstRead)

        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Download exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
            }
            output.write(buf, 0, read)
        }
        if (total < minBytes) {
            throw SecurityException("Blocked: downloaded audio file is unexpectedly small ($total bytes)")
        }
        output.flush()
        return total
    }

    /**
     * Checks all anti-bulk limits (concurrency, cooldown, hourly cap, daily cap, total storage cap)
     * and acquires the single-download lock if permitted. Caller MUST call releaseDownloadSlot() in finally.
     */
    fun acquireDownloadSlot(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (!activeDownloadLock.compareAndSet(false, true)) {
            return Result.failure(
                IllegalStateException("Only 1 download at a time is allowed (bulk downloads disabled)")
            )
        }
        val check = checkQuotaInternal(context, nowMs)
        if (check.isFailure) {
            activeDownloadLock.set(false)
        }
        return check
    }

    fun releaseDownloadSlot() {
        activeDownloadLock.set(false)
    }

    /**
     * Records a completed verified download into persisted rolling windows.
     */
    fun recordDownloadSuccess(
        context: Context,
        bytesWritten: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = readRecentTimestamps(prefs, nowMs)
        val updated = (existing + nowMs).takeLast(MAX_DOWNLOADS_PER_DAY * 2)
        val totalBytes = (prefs.getLong(KEY_TOTAL_BYTES, 0L) + bytesWritten.coerceAtLeast(0L))
        prefs.edit()
            .putString(KEY_TIMESTAMPS, updated.joinToString(","))
            .putLong(KEY_TOTAL_BYTES, totalBytes)
            .apply()
    }

    /**
     * Returns current quota state for UI display or diagnostics.
     */
    fun getQuotaSnapshot(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): QuotaSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recentDay = readRecentTimestamps(prefs, nowMs)
        val recentHour = recentDay.filter { nowMs - it < ONE_HOUR_MS }
        val lastTs = recentDay.maxOrNull() ?: 0L
        val cooldownMs = if (lastTs > 0L) (MIN_COOLDOWN_MS - (nowMs - lastTs)).coerceAtLeast(0L) else 0L
        return QuotaSnapshot(
            hourlyUsed = recentHour.size,
            dailyUsed = recentDay.size,
            cooldownRemainingSeconds = (cooldownMs + 999L) / 1000L,
            totalBytesUsed = prefs.getLong(KEY_TOTAL_BYTES, 0L),
            isDownloadInProgress = activeDownloadLock.get()
        )
    }

    /**
     * Pure quota evaluator exposed for deterministic unit testing and internal enforcement.
     */
    internal fun evaluateQuota(
        recentTimestampsMs: List<Long>,
        totalBytesUsed: Long,
        nowMs: Long
    ): Result<Unit> {
        val dayWindow = recentTimestampsMs.filter { it in (nowMs - ONE_DAY_MS + 1)..nowMs }
        val hourWindow = dayWindow.filter { it in (nowMs - ONE_HOUR_MS + 1)..nowMs }
        val lastTs = dayWindow.maxOrNull()
        if (lastTs != null && (nowMs - lastTs) < MIN_COOLDOWN_MS) {
            val waitSec = ((MIN_COOLDOWN_MS - (nowMs - lastTs)) + 999L) / 1000L
            return Result.failure(
                IllegalStateException("Please wait ${waitSec}s before starting another download (anti-bulk limit)")
            )
        }
        if (hourWindow.size >= MAX_DOWNLOADS_PER_HOUR) {
            return Result.failure(
                IllegalStateException("Hourly download cap reached ($MAX_DOWNLOADS_PER_HOUR tracks/hour). Try again later.")
            )
        }
        if (dayWindow.size >= MAX_DOWNLOADS_PER_DAY) {
            return Result.failure(
                IllegalStateException("Daily download cap reached ($MAX_DOWNLOADS_PER_DAY tracks/day). Try again tomorrow.")
            )
        }
        if (totalBytesUsed >= MAX_TOTAL_OFFLINE_BYTES) {
            val maxMb = MAX_TOTAL_OFFLINE_BYTES / (1024 * 1024)
            return Result.failure(
                IllegalStateException("Offline storage cap reached ($maxMb MB). Free up saved audio before downloading more.")
            )
        }
        return Result.success(Unit)
    }

    private fun checkQuotaInternal(context: Context, nowMs: Long): Result<Unit> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recentDay = readRecentTimestamps(prefs, nowMs)
        val totalBytes = prefs.getLong(KEY_TOTAL_BYTES, 0L)
        return evaluateQuota(recentDay, totalBytes, nowMs)
    }

    private fun readRecentTimestamps(prefs: android.content.SharedPreferences, nowMs: Long): List<Long> {
        val raw = prefs.getString(KEY_TIMESTAMPS, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it in (nowMs - ONE_DAY_MS + 1)..nowMs }
    }

    private fun extractHost(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        return uri.host?.lowercase()?.trim()?.trimEnd('.')?.takeIf { it.isNotEmpty() }
    }

    private fun matchesAnyDomain(host: String, domains: Set<String>): Boolean {
        return domains.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }
}
