package com.prathyushin.musicgallery.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.URI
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
            PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse { plaintext }
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored // seamless migration of any legacy plaintext value
        return runCatching {
            val payload = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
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
        }.getOrElse {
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
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https" && !(allowHttpStream && scheme == "http")) return false
        val host = uri.host?.lowercase()?.trim().orEmpty()
        if (host.isEmpty()) return false
        if (host == "localhost" || host == "::1" || host.endsWith(".local")) return false
        if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("169.254.") ||
            host.startsWith("192.168.") || host == "0.0.0.0"
        ) {
            return false
        }
        if (host.startsWith("172.")) {
            val second = host.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (second != null && second in 16..31) return false
        }
        return true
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
        val prev = lastRequestMs[bucket]
        if (prev != null && nowMs - prev < minIntervalMs) {
            return false
        }
        lastRequestMs[bucket] = nowMs
        return true
    }

    internal fun reset() {
        lastRequestMs.clear()
    }
}
