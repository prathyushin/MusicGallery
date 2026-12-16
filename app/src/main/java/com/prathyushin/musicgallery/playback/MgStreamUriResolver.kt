package com.prathyushin.musicgallery.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.NetworkAudioStore
import com.prathyushin.musicgallery.data.NetworkRateLimiter
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.SelfHostedMusicClient
import com.prathyushin.musicgallery.data.ServerProtocol
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Virtual `mg://<provider>/<id>` URI resolver for Media3 `ResolvingDataSource`.
 * Defers ephemeral stream URL resolution until playback actually starts, enforcing
 * `InputSanitizer` SSRF checks, `NetworkRateLimiter` pacing, and Radio Browser
 * `/json/url/<stationuuid>` click-count attribution pings.
 */
@OptIn(UnstableApi::class)
class MgStreamUriResolver(private val context: Context) : ResolvingDataSource.Resolver {

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (!uri.scheme.equals(MG_SCHEME, ignoreCase = true)) {
            return dataSpec
        }

        val parsed = parseMgUri(uri)
            ?: throw IOException("Malformed mg:// stream URI: $uri")

        val resolvedUrl = resolveProviderUrl(parsed.first, parsed.second)
            ?: throw IOException("Unable to resolve stream for mg://${parsed.first}/${parsed.second}")

        val allowHttp = parsed.first in setOf("radiobrowser", "subsonic", "jellyfin", "funkwhale")
        if (!allowHttp && !InputSanitizer.isSafePublicHttpsUrl(resolvedUrl)) {
            throw IOException("Blocked unsafe resolved stream URL for provider ${parsed.first}")
        }
        if (allowHttp) {
            val validated = InputSanitizer.validateServerUrl(resolvedUrl)
            if (validated.isFailure) {
                throw IOException("Blocked invalid stream URL for provider ${parsed.first}")
            }
        }

        return dataSpec.buildUpon()
            .setUri(Uri.parse(resolvedUrl))
            .build()
    }

    internal fun resolveProviderUrl(provider: String, itemId: String): String? {
        return when (provider.lowercase()) {
            "radiobrowser" -> {
                if (!NetworkRateLimiter.allowRequest("mg_rb_$itemId", 1_000L)) {
                    return RadioBrowserClient.peekCachedStreamUrl(itemId)
                }
                runBlocking { RadioBrowserClient.resolveStationClickUrl(itemId) }
            }
            "audius" -> {
                if (!NetworkRateLimiter.allowRequest("mg_audius_$itemId", 400L)) null
                else runBlocking { AudiusCatalogClient.resolveStreamUrl(itemId) }
            }
            "archive" -> {
                if (!NetworkRateLimiter.allowRequest("mg_archive_$itemId", 400L)) null
                else runBlocking { OpenMusicCatalog.resolveFirstPlayableUrl(itemId) }
            }
            "subsonic" -> {
                val cfg = NetworkAudioStore(context).loadServerConfig()
                if (!cfg.isConfigured || cfg.protocol != ServerProtocol.SUBSONIC) null
                else SelfHostedMusicClient.buildSubsonicStreamUrl(cfg, itemId)
            }
            "jellyfin" -> {
                val cfg = NetworkAudioStore(context).loadServerConfig()
                if (!cfg.isConfigured || cfg.protocol != ServerProtocol.JELLYFIN) null
                else SelfHostedMusicClient.buildJellyfinStreamUrl(cfg, itemId)
            }
            else -> null
        }
    }

    companion object {
        const val MG_SCHEME = "mg"

        fun buildMgUri(provider: String, id: String): String {
            val cleanProvider = provider.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
            val cleanId = Uri.encode(id.trim())
            return "$MG_SCHEME://$cleanProvider/$cleanId"
        }

        fun parseMgUri(uri: Uri): Pair<String, String>? {
            if (!uri.scheme.equals(MG_SCHEME, ignoreCase = true)) return null
            val provider = uri.host?.trim()?.lowercase().orEmpty()
            val id = uri.path?.trimStart('/')?.let { Uri.decode(it) }.orEmpty()
            if (provider.isEmpty() || id.isEmpty()) return null
            return provider to id
        }
    }
}
