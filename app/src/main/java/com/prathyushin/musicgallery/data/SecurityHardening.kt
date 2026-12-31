package com.prathyushin.musicgallery.data

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyStore
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore AES-256-GCM cipher for encrypting optional self-hosted
 * server passwords and access tokens at rest inside SharedPreferences.
 */
object SecureCredentialCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "music_gallery_cred_aes256_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val PREFIX = "enc:v1:"

    // Fallback ephemeral key used strictly when running in JVM unit tests without AndroidKeyStore
    @Volatile
    private var jvmTestKey: SecretKey? = null

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        return runCatching {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            val encoded = runCatching { Base64.encodeToString(combined, Base64.NO_WRAP) }
                .getOrElse { java.util.Base64.getEncoder().encodeToString(combined) }
            PREFIX + encoded
        }.getOrElse { err ->
            throw SecurityException("Failed to encrypt credential at rest", err)
        }
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored // seamless migration of any legacy plaintext value
        return runCatching {
            val b64 = stored.removePrefix(PREFIX)
            val payload = runCatching { Base64.decode(b64, Base64.NO_WRAP) }
                .getOrElse { java.util.Base64.getDecoder().decode(b64) }
            if (payload.size <= IV_BYTES) return ""
            val iv = payload.copyOfRange(0, IV_BYTES)
            val ciphertext = payload.copyOfRange(IV_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrElse { "" }
    }

    fun isEncrypted(stored: String): Boolean = stored.startsWith(PREFIX)

    private fun getOrCreateKey(): SecretKey {
        return runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            kg.init(spec)
            kg.generateKey()
        }.getOrElse { err ->
            val fp = runCatching { Build.FINGERPRINT }.getOrNull()
            val isJvmOrRobolectric = fp.isNullOrBlank() || fp.equals("robolectric", ignoreCase = true)
            if (!isJvmOrRobolectric) {
                throw SecurityException("AndroidKeyStore unavailable on device", err)
            }
            jvmTestKey ?: synchronized(this) {
                jvmTestKey ?: ByteArray(32).also { SecureRandom().nextBytes(it) }
                    .let { SecretKeySpec(it, "AES") }
                    .also { jvmTestKey = it }
            }
        }
    }
}

/**
 * Strict input validation & query sanitization for user-supplied server URLs and search queries.
 */
object InputSanitizer {
    private val CONTROL_CHARS = Regex("[\\p{Cntrl}]")

    fun validateServerUrl(raw: String): Result<String> {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Server URL is required"))
        if (CONTROL_CHARS.containsMatchIn(trimmed) || trimmed.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("Server URL contains invalid whitespace or control characters"))
        }
        val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
        val uri = runCatching { URI(candidate) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Malformed server URL"))
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") {
            return Result.failure(IllegalArgumentException("Only http:// or https:// server URLs are allowed"))
        }
        val host = uri.host?.trim().orEmpty()
        if (host.isEmpty()) {
            return Result.failure(IllegalArgumentException("Server URL must include a valid host"))
        }
        return Result.success(candidate.trimEnd('/'))
    }

    fun sanitizeSearchQuery(raw: String, maxLength: Int = 120): String {
        return raw.replace(CONTROL_CHARS, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxLength)
    }

    /**
     * Validates external streaming/catalog URLs against SSRF and private-network leakage.
     * Public catalogs strictly require https:// and non-private hosts.
     */
    fun isSafePublicHttpsUrl(rawUrl: String, allowHttpStream: Boolean = false): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || CONTROL_CHARS.containsMatchIn(trimmed)) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!uri.userInfo.isNullOrEmpty()) return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && !(allowHttpStream && scheme == "http")) return false
        val host = uri.host?.lowercase()?.trim()?.trimEnd('.')?.removePrefix("[")?.removeSuffix("]").orEmpty()
        if (host.isEmpty()) return false
        if (host == "localhost" || host == "::1" || host == "::" || host.endsWith(".local") || host.endsWith(".internal")) {
            return false
        }
        // Block obfuscated integer/hex/octal IPv4 literals (e.g. 2130706433, 0x7f000001, 0177.0.0.1)
        if (host.all { it.isDigit() } || host.startsWith("0x")) return false
        val dotParts = host.split('.')
        if (dotParts.size in 2..4 && dotParts.all { p -> p.isNotEmpty() && (p.all { it.isDigit() } || p.startsWith("0x")) }) {
            if (dotParts.any { p -> p.startsWith("0x") || (p.length > 1 && p.startsWith("0")) }) {
                return false
            }
        }
        // Block all private/loopback/link-local/unspecified/IPv4-mapped IPv6 literals (expanded or compressed)
        if (host.contains(':')) {
            if (host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd") || host.contains("::ffff:")) {
                return false
            }
            val addr = runCatching { java.net.InetAddress.getByName("[$host]") }.getOrNull() ?: return false
            if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress || addr.isMulticastAddress
            ) {
                return false
            }
            val rawBytes = addr.address
            if (rawBytes.size == 16 && (rawBytes[0].toInt() and 0xFE) == 0xFC) return false // fc00::/7 ULA
            // Check IPv4-mapped IPv6 (::ffff:0:0/96)
            if (rawBytes.size == 16 &&
                (0 until 10).all { rawBytes[it].toInt() == 0 } &&
                rawBytes[10] == 0xFF.toByte() && rawBytes[11] == 0xFF.toByte()
            ) {
                return false
            }
        }
        if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("169.254.") ||
            host.startsWith("192.168.") || host.startsWith("0.") || host == "0.0.0.0"
        ) {
            return false
        }
        if (host.startsWith("172.")) {
            val second = host.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (second != null && second in 16..31) return false
        }
        // Block CGNAT / Tailscale 100.64.0.0/10
        if (host.startsWith("100.")) {
            val second = host.removePrefix("100.").substringBefore('.').toIntOrNull()
            if (second != null && second in 64..127) return false
        }
        return true
    }

    /**
     * Reads UTF-8 text from a user-selected file with a strict byte cap (default 5 MB)
     * to prevent out-of-memory denial-of-service from oversized or malformed imports.
     */
    fun readBoundedUtf8(input: java.io.InputStream, maxBytes: Int = 5 * 1024 * 1024): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) {
                throw IllegalArgumentException("Import file exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
            }
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /**
     * Strips tokens, API keys, passwords, emails, and local user paths before writing
     * crash reports or diagnostic logs.
     */
    fun redactSensitiveForLogs(raw: String): String {
        return raw
            .replace(Regex("""(?i)(authorization\s*:\s*(bearer|token|basic)\s+)\S+"""), "$1[REDACTED]")
            .replace(Regex("""(?i)([?&](?:token|api[_-]?key|client_id|password|pass|secret|p)=)[^&\s]+"""), "$1[REDACTED]")
            .replace(Regex("""(github_pat_[A-Za-z0-9_]+|ghp_[A-Za-z0-9]+|sk-[A-Za-z0-9\-_]{16,})"""), "[REDACTED_TOKEN]")
            .replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "[REDACTED_EMAIL]")
            .replace(Regex("""/storage/emulated/[0-9]+/[^\s"']+"""), "/storage/[REDACTED_PATH]")
    }

    /**
     * Allowlist check for isolated WebView embed navigation (blocks file://, javascript:, and off-domain redirects).
     */
    fun isAllowedWebEmbedUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trim().orEmpty()
        return host == "www.youtube-nocookie.com" ||
            host == "youtube-nocookie.com" ||
            host == "www.youtube.com" ||
            host == "youtube.com" ||
            host == "m.youtube.com" ||
            host == "youtu.be"
    }

    /**
     * Restricts update download links to official Music Gallery GitHub release URLs over HTTPS.
     */
    fun isAllowedUpdateDownloadUrl(rawUrl: String): Boolean {
        if (!isSafePublicHttpsUrl(rawUrl, allowHttpStream = false)) return false
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.trim().orEmpty()
        val path = uri.path.orEmpty()
        return (host == "github.com" && path.startsWith("/prathyushin/MusicGallery/")) ||
            host == "objects.githubusercontent.com"
    }

    /**
     * Copies stream bytes with a strict ceiling to prevent storage exhaustion on untrusted downloads.
     */
    fun copyBounded(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        maxBytes: Long
    ): Long {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Download exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
            }
            output.write(buf, 0, read)
        }
        output.flush()
        return total
    }

    /**
     * Opens a public HTTPS connection with SSRF-safe manual redirect validation (max 3 hops).
     */
    fun openSafePublicHttpsConnection(
        rawUrl: String,
        allowHttpStream: Boolean = false,
        maxRedirects: Int = 3,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000,
        headers: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var currentUrl = rawUrl.trim()
        var hops = 0
        while (true) {
            require(isSafePublicHttpsUrl(currentUrl, allowHttpStream = allowHttpStream)) {
                "Blocked unsafe URL"
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")?.trim()
                conn.disconnect()
                if (location.isNullOrBlank() || hops >= maxRedirects) {
                    throw IllegalStateException("Too many or invalid redirects")
                }
                currentUrl = runCatching { URI(currentUrl).resolve(location).toString() }
                    .getOrElse { throw IllegalArgumentException("Invalid redirect target") }
                hops++
                continue
            }
            return conn
        }
    }
}

/**
 * Lightweight client-side rate limiter preventing rapid-tap bursts against public directories
 * (Radio Browser, Internet Archive, LRCLIB).
 */
object NetworkRateLimiter {
    private val lastRequestMs = ConcurrentHashMap<String, Long>()

    fun allowRequest(
        bucket: String,
        minIntervalMs: Long = 500L,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        var allowed = false
        lastRequestMs.compute(bucket) { _, prev ->
            if (prev != null && nowMs - prev < minIntervalMs) {
                allowed = false
                prev
            } else {
                allowed = true
                nowMs
            }
        }
        return allowed
    }

    suspend fun <T> run(
        bucket: String,
        minIntervalMs: Long = 350L,
        block: suspend () -> T
    ): T? {
        if (!allowRequest(bucket, minIntervalMs)) return null
        return block()
    }

    internal fun reset() {
        lastRequestMs.clear()
    }
}
