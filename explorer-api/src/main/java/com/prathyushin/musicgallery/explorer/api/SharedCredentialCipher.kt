package com.prathyushin.musicgallery.explorer.api

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore AES-256-GCM cipher shared across `:app` and feature modules
 * (such as `:explorer-youtube`) so BYOK API keys and OAuth tokens are always encrypted at rest
 * with a single unified key alias and ciphertext format.
 */
object SharedCredentialCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "music_gallery_cred_aes256_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val PREFIX = "enc:v1:"

    // Fallback ephemeral key used strictly when running in JVM/Robolectric unit tests without AndroidKeyStore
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
