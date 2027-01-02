package com.prathyushin.musicgallery.data.plugins

import android.content.Context
import android.util.Base64
import androidx.javascriptengine.JavaScriptSandbox
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.sources.MusicSourceProvider
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.data.sources.ResolvedStream
import com.prathyushin.musicgallery.model.SourceCapability
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Versioned `MusicGallerySourcePlugin` (specVersion = 1) manifest.
 * Strictly decoupled from the core APK: Music Gallery ships ZERO built-in third-party
 * repositories. Every user-imported plugin must declare its allowed HTTPS hostnames
 * and carry an RSA-SHA256 signature over its canonical payload.
 */
data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val specVersion: Int = CURRENT_SPEC_VERSION,
    val author: String = "",
    val description: String = "",
    val allowedDomains: List<String> = emptyList(),
    val capabilities: Set<SourceCapability> = setOf(SourceCapability.SEARCH, SourceCapability.STREAM_PROGRESSIVE),
    val rsaPublicKeyPem: String = "",
    val rsaSignatureBase64: String = "",
    val scriptSha256: String = "",
    val scriptSource: String = "",
    val enabled: Boolean = true
) {
    /** Canonical signing string verified against [rsaSignatureBase64] with [rsaPublicKeyPem]. */
    fun canonicalSigningPayload(): String =
        "mg-plugin-v$specVersion|$id|$version|${allowedDomains.sorted().joinToString(",")}|$scriptSha256"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("version", version)
        put("specVersion", specVersion)
        put("author", author)
        put("description", description)
        put("allowedDomains", JSONArray(allowedDomains))
        put("capabilities", JSONArray(capabilities.map { it.name }))
        put("rsaPublicKeyPem", rsaPublicKeyPem)
        put("rsaSignatureBase64", rsaSignatureBase64)
        put("scriptSha256", scriptSha256)
        put("scriptSource", scriptSource)
        put("enabled", enabled)
    }

    companion object {
        const val CURRENT_SPEC_VERSION = 1

        fun fromJson(raw: String): Result<PluginManifest> = runCatching {
            val o = JSONObject(raw)
            val id = o.optString("id").trim().lowercase()
            require(id.matches(Regex("^[a-z0-9][a-z0-9_-]{1,48}$"))) {
                "Invalid plugin id (use 2-49 lowercase letters, digits, '-' or '_')"
            }
            val name = o.optString("name").trim()
            require(name.isNotBlank()) { "Plugin manifest requires a non-empty name" }
            val version = o.optString("version", "1.0.0").trim()
            val specVersion = o.optInt("specVersion", CURRENT_SPEC_VERSION)
            require(specVersion == CURRENT_SPEC_VERSION) {
                "Unsupported plugin specVersion $specVersion (expected $CURRENT_SPEC_VERSION)"
            }
            val domains = buildList {
                val arr = o.optJSONArray("allowedDomains")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val d = arr.optString(i).trim().lowercase()
                        if (d.isNotEmpty()) add(d)
                    }
                }
            }
            val caps = buildSet {
                val arr = o.optJSONArray("capabilities")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        runCatching { SourceCapability.valueOf(arr.optString(i)) }.getOrNull()?.let(::add)
                    }
                }
            }.ifEmpty { setOf(SourceCapability.SEARCH, SourceCapability.STREAM_PROGRESSIVE) }

            PluginManifest(
                id = id,
                name = name,
                version = version,
                specVersion = specVersion,
                author = o.optString("author").trim(),
                description = o.optString("description").trim(),
                allowedDomains = domains,
                capabilities = caps,
                rsaPublicKeyPem = o.optString("rsaPublicKeyPem").trim(),
                rsaSignatureBase64 = o.optString("rsaSignatureBase64").trim(),
                scriptSha256 = o.optString("scriptSha256").trim().lowercase(),
                scriptSource = o.optString("scriptSource"),
                enabled = o.optBoolean("enabled", true)
            )
        }
    }
}

/**
 * Cryptographic RSA-SHA256 verification and strict manifest domain allowlist guard for
 * sandboxed JavaScript plugins.
 */
object PluginSignatureVerifier {

    data class VerificationResult(
        val valid: Boolean,
        val reason: String
    )

    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Verifies both the SHA-256 hash of [PluginManifest.scriptSource] and the RSA-SHA256
     * signature over [PluginManifest.canonicalSigningPayload].
     */
    fun verifyManifest(manifest: PluginManifest): VerificationResult {
        if (manifest.scriptSource.isBlank()) {
            return VerificationResult(false, "Plugin scriptSource is empty")
        }
        val actualHash = sha256Hex(manifest.scriptSource)
        if (!actualHash.equals(manifest.scriptSha256, ignoreCase = true)) {
            return VerificationResult(false, "Script SHA-256 mismatch (tampered or corrupted)")
        }
        if (manifest.rsaPublicKeyPem.isBlank() || manifest.rsaSignatureBase64.isBlank()) {
            return VerificationResult(false, "Missing RSA public key or signature")
        }
        return runCatching {
            val cleanPem = manifest.rsaPublicKeyPem
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace(Regex("\\s+"), "")
            val keyBytes = decodeBase64Flexible(cleanPem)
            val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
            val sigBytes = decodeBase64Flexible(manifest.rsaSignatureBase64)
            val verifier = Signature.getInstance("SHA256withRSA").apply {
                initVerify(pubKey)
                update(manifest.canonicalSigningPayload().toByteArray(Charsets.UTF_8))
            }
            if (verifier.verify(sigBytes)) {
                VerificationResult(true, "Verified RSA-SHA256 signature & script integrity")
            } else {
                VerificationResult(false, "Invalid RSA-SHA256 signature")
            }
        }.getOrElse { err ->
            VerificationResult(false, "Signature check failed: ${err.message ?: "invalid key"}")
        }
    }

    /**
     * Enforces manifest-declared domain allowlists + HTTPS + SSRF protection.
     * A plugin can ONLY fetch URLs whose host matches or is a subdomain of `allowedDomains`.
     */
    fun isUrlAllowedForPlugin(url: String, allowedDomains: List<String>): Boolean {
        if (allowedDomains.isEmpty()) return false
        if (!InputSanitizer.isSafePublicHttpsUrl(url)) return false
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull()?.trim().orEmpty()
        if (host.isEmpty()) return false
        return allowedDomains.any { allowed ->
            val clean = allowed.trim().lowercase().removePrefix(".")
            clean.isNotEmpty() && (host == clean || host.endsWith(".$clean"))
        }
    }

    private fun decodeBase64Flexible(encoded: String): ByteArray {
        return runCatching {
            Base64.decode(encoded, Base64.DEFAULT)
        }.getOrElse {
            java.util.Base64.getDecoder().decode(encoded)
        }
    }
}

/**
 * Isolated JavaScript plugin execution runtime backed by `androidx.javascriptengine.JavaScriptSandbox`.
 *
 * Security & Lifecycle invariants (per AndroidX JavaScriptEngine & Google Play compliance):
 * 1. Never runs from widgets or background workers; invoked lazily only during active user search/play.
 * 2. Instantiates a fresh `JavaScriptIsolate` per invocation and calls `sandbox.close()` immediately
 *    in a `finally` block.
 * 3. Zero access to Android local files, MediaStore, SharedPreferences, or SQLite.
 * 4. Network requests are mediated by the host ONLY against `manifest.allowedDomains` over HTTPS.
 */
object SandboxedJsPluginRuntime {
    private const val EVAL_TIMEOUT_SEC = 8L
    private const val MAX_FETCH_BYTES = 1_500_000

    fun isSandboxSupported(context: Context): Boolean {
        return runCatching { JavaScriptSandbox.isSupported() }.getOrDefault(false)
    }

    /**
     * Evaluates a plugin operation (`"search"` or `"resolveStream"`) inside an isolated
     * `JavaScriptSandbox` process. If the plugin returns a declarative HTTP request descriptor
     * `{"httpFetch": {"url": "...", "headers": {...}}}`, the host verifies the URL against
     * `manifest.allowedDomains`, executes the bounded HTTPS request, and feeds the response back
     * into a second pure JS parse step.
     */
    suspend fun invokePluginOperation(
        context: Context,
        manifest: PluginManifest,
        operation: String,
        argJson: JSONObject
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val verify = PluginSignatureVerifier.verifyManifest(manifest)
            require(verify.valid) { "Plugin '${manifest.id}' rejected: ${verify.reason}" }
            require(isSandboxSupported(context)) {
                "Android WebView JavaScriptSandbox is unavailable on this device"
            }

            val step1 = evaluateInIsolatedSandbox(
                context = context,
                scriptSource = manifest.scriptSource,
                invocationJs = "JSON.stringify(mgPlugin.$operation(${argJson}))"
            )
            val firstObj = JSONObject(step1)

            // Optional host-mediated, domain-allowlisted httpFetch bridge
            val fetchSpec = firstObj.optJSONObject("httpFetch")
            if (fetchSpec != null) {
                val targetUrl = fetchSpec.optString("url").trim()
                require(PluginSignatureVerifier.isUrlAllowedForPlugin(targetUrl, manifest.allowedDomains)) {
                    "Blocked plugin network request outside manifest allowedDomains: $targetUrl"
                }
                val reqHeaders = buildMap<String, String> {
                    val h = fetchSpec.optJSONObject("headers")
                    if (h != null) {
                        val keys = h.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            put(k, h.optString(k))
                        }
                    }
                }
                val responseBody = executeAllowlistedHttpsGet(targetUrl, manifest.allowedDomains, reqHeaders)
                val parsePayload = JSONObject().apply {
                    put("arg", argJson)
                    put("responseBody", responseBody)
                }
                val step2 = evaluateInIsolatedSandbox(
                    context = context,
                    scriptSource = manifest.scriptSource,
                    invocationJs = "JSON.stringify(mgPlugin.${operation}Parse(${parsePayload}))"
                )
                JSONObject(step2)
            } else {
                firstObj
            }
        }
    }

    private fun evaluateInIsolatedSandbox(
        context: Context,
        scriptSource: String,
        invocationJs: String
    ): String {
        val sandbox = JavaScriptSandbox.createConnectedInstanceAsync(context.applicationContext)
            .get(EVAL_TIMEOUT_SEC, TimeUnit.SECONDS)
        try {
            val isolate = sandbox.createIsolate()
            try {
                val combined = "$scriptSource\n;\n$invocationJs"
                return isolate.evaluateJavaScriptAsync(combined)
                    .get(EVAL_TIMEOUT_SEC, TimeUnit.SECONDS)
            } finally {
                runCatching { isolate.close() }
            }
        } finally {
            runCatching { sandbox.close() }
        }
    }

    private val blockedPluginHeaders = setOf(
        "host",
        "cookie",
        "set-cookie",
        "authorization",
        "proxy-authorization",
        "transfer-encoding",
        "content-length",
        "connection",
        "upgrade",
        "x-forwarded-for",
        "x-real-ip"
    )

    internal fun sanitizePluginHeaders(headers: Map<String, String>): Map<String, String> {
        val clean = linkedMapOf<String, String>()
        for ((rawKey, rawVal) in headers) {
            if (clean.size >= 12) break
            val key = rawKey.trim()
            val value = rawVal.trim()
            if (key.isEmpty() || key.length > 64 || value.length > 512) continue
            if (key.any { it == '\r' || it == '\n' || it == ':' } || value.any { it == '\r' || it == '\n' }) continue
            if (!key.all { it.isLetterOrDigit() || it == '-' || it == '_' }) continue
            if (key.lowercase() in blockedPluginHeaders) continue
            clean[key] = value
        }
        return clean
    }

    internal fun executeAllowlistedHttpsGet(
        url: String,
        allowedDomains: List<String>,
        headers: Map<String, String>,
        maxRedirects: Int = 3
    ): String {
        val safeHeaders = sanitizePluginHeaders(headers)
        var currentUrl = url.trim()
        var hops = 0
        while (true) {
            require(PluginSignatureVerifier.isUrlAllowedForPlugin(currentUrl, allowedDomains)) {
                "Blocked plugin network request outside manifest allowedDomains: $currentUrl"
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", AppVersion.USER_AGENT)
                setRequestProperty("Accept", "application/json, text/plain, */*")
                safeHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = try {
                conn.responseCode
            } catch (t: Throwable) {
                conn.disconnect()
                throw t
            }
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")?.trim()
                conn.disconnect()
                if (location.isNullOrBlank() || hops >= maxRedirects) {
                    error("Blocked excessive or empty plugin redirect")
                }
                currentUrl = runCatching { URI(currentUrl).resolve(location).toString() }
                    .getOrElse { error("Invalid plugin redirect target") }
                hops++
                continue
            }
            return try {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use { InputSanitizer.readBoundedUtf8(it, MAX_FETCH_BYTES) }.orEmpty()
                if (code !in 200..299) error("Plugin upstream HTTP $code")
                body
            } finally {
                conn.disconnect()
            }
        }
    }
}

/**
 * Adapter exposing a verified, user-installed [PluginManifest] as a standard [MusicSourceProvider].
 */
class SandboxedJsSourceProvider(
    private val manifest: PluginManifest
) : MusicSourceProvider {
    override val sourceId: String = "plugin:${manifest.id}"
    override val displayName: String = manifest.name
    override val capabilities: Set<SourceCapability> = manifest.capabilities

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> {
        val args = JSONObject().apply {
            put("query", InputSanitizer.sanitizeSearchQuery(query))
            put("limit", limit.coerceIn(1, 50))
        }
        return SandboxedJsPluginRuntime.invokePluginOperation(context, manifest, "search", args)
            .map { obj -> parsePluginTracks(obj) }
    }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> =
        search(context, category, limit)

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val args = JSONObject().apply {
            put("id", remoteItemId)
            put("quality", qualityTier)
        }
        return SandboxedJsPluginRuntime.invokePluginOperation(context, manifest, "resolveStream", args)
            .map { obj ->
                val url = obj.optString("url").trim()
                require(PluginSignatureVerifier.isUrlAllowedForPlugin(url, manifest.allowedDomains)) {
                    "Plugin resolved URL outside manifest allowedDomains"
                }
                val headers = buildMap<String, String> {
                    val h = obj.optJSONObject("headers")
                    if (h != null) {
                        val keys = h.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            put(k, h.optString(k))
                        }
                    }
                }
                val ttlSec = obj.optLong("expiresInSeconds", 3600L).coerceIn(60L, 48L * 3600L)
                val loudness = if (obj.has("loudnessDb")) obj.optDouble("loudnessDb").toFloat() else null
                ResolvedStream(
                    uri = url,
                    headers = headers,
                    expiresAtEpochMs = System.currentTimeMillis() + ttlSec * 1000L,
                    customCacheKey = "plugin:${manifest.id}:$remoteItemId:$qualityTier",
                    isHls = obj.optBoolean("isHls", url.contains(".m3u8", ignoreCase = true)),
                    loudnessDb = loudness
                )
            }
    }

    private fun parsePluginTracks(root: JSONObject): List<Track> {
        val arr = root.optJSONArray("tracks") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val remoteId = o.optString("id").trim()
                val title = o.optString("title").trim()
                if (remoteId.isEmpty() || title.isEmpty()) continue
                val mgUri = "mg-stream://plugin:${manifest.id}/${java.net.URLEncoder.encode(remoteId, "UTF-8")}?q=high"
                val loudness = if (o.has("loudnessDb")) o.optDouble("loudnessDb").toFloat() else null
                add(
                    Track(
                        id = -7_000_000_000L - (abs("${manifest.id}:$remoteId".hashCode().toLong()) % 900_000_000L),
                        title = title,
                        artist = o.optString("artist", manifest.name).ifBlank { manifest.name },
                        album = o.optString("album", manifest.name).ifBlank { manifest.name },
                        durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                        artworkUri = o.optString("artworkUrl").trim().takeIf { it.startsWith("https://") },
                        contentUri = mgUri,
                        folderPath = "Plugin · ${manifest.name}",
                        folderName = manifest.name,
                        filePath = mgUri,
                        source = TrackSource.PluginStream(manifest.id, remoteId),
                        stableTrackKey = "plugin:${manifest.id}:$remoteId",
                        serverLoudnessDb = loudness
                    )
                )
            }
        }
    }
}

/**
 * Local app-private persistence for user-installed sandboxed JS source plugins.
 * Ships ZERO built-in or bundled third-party repositories.
 */
class PluginStore(context: Context) {
    private val appCtx = context.applicationContext
    private val dir = File(appCtx.filesDir, "source_plugins").apply { mkdirs() }
    private val prefs = appCtx.getSharedPreferences("music_gallery_plugin_runtime", Context.MODE_PRIVATE)

    /**
     * User-installed source plugins are strictly debug-only and disabled in release builds.
     */
    fun isBuildSupported(): Boolean =
        (appCtx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /**
     * Plugins are off by default and require both a debug build and explicit user opt-in.
     */
    fun isPluginRuntimeEnabled(): Boolean =
        isBuildSupported() && prefs.getBoolean(KEY_PLUGIN_RUNTIME_ENABLED, false)

    fun setPluginRuntimeEnabled(enabled: Boolean): Boolean {
        if (enabled && !isBuildSupported()) return false
        prefs.edit().putBoolean(KEY_PLUGIN_RUNTIME_ENABLED, enabled).apply()
        syncEnabledPluginsToRegistry()
        return true
    }

    fun listPlugins(): List<PluginManifest> {
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.mapNotNull { file ->
                runCatching { PluginManifest.fromJson(file.readText()).getOrNull() }.getOrNull()
            }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    fun installPlugin(rawManifestJson: String): Result<PluginManifest> {
        if (!isPluginRuntimeEnabled()) {
            return Result.failure(
                IllegalStateException("User-installed source plugins are disabled in this build")
            )
        }
        return PluginManifest.fromJson(rawManifestJson).mapCatching { manifest ->
            val verification = PluginSignatureVerifier.verifyManifest(manifest)
            require(verification.valid) { verification.reason }
            val target = File(dir, "${manifest.id}.json")
            target.writeText(manifest.toJson().toString(2))
            if (manifest.enabled) {
                MusicSourceRegistry.register(SandboxedJsSourceProvider(manifest))
            }
            manifest
        }
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean): Boolean {
        val file = File(dir, "${pluginId.trim().lowercase()}.json")
        if (!file.exists()) return false
        val current = PluginManifest.fromJson(file.readText()).getOrNull() ?: return false
        val updated = current.copy(enabled = enabled)
        file.writeText(updated.toJson().toString(2))
        if (enabled) {
            MusicSourceRegistry.register(SandboxedJsSourceProvider(updated))
        } else {
            MusicSourceRegistry.unregister("plugin:${updated.id}")
        }
        return true
    }

    fun removePlugin(pluginId: String): Boolean {
        val clean = pluginId.trim().lowercase()
        MusicSourceRegistry.unregister("plugin:$clean")
        return File(dir, "$clean.json").delete()
    }

    fun syncEnabledPluginsToRegistry() {
        val active = isPluginRuntimeEnabled()
        listPlugins().forEach { manifest ->
            if (active && manifest.enabled) {
                MusicSourceRegistry.register(SandboxedJsSourceProvider(manifest))
            } else {
                MusicSourceRegistry.unregister("plugin:${manifest.id}")
            }
        }
    }

    companion object {
        private const val KEY_PLUGIN_RUNTIME_ENABLED = "user_plugins_enabled_opt_in"
    }
}
