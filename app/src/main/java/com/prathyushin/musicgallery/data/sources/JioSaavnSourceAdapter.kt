package com.prathyushin.musicgallery.data.sources

import android.content.Context
import com.prathyushin.musicgallery.model.SourceCapability
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import com.prathyushin.musicgallery.playback.PlaybackCapabilities
import com.prathyushin.musicgallery.playback.PlaybackRoute
import com.prathyushin.musicgallery.playback.TrackIdentity
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Authorization & runtime availability status for the isolated JioSaavn source adapter.
 */
enum class JioSaavnAuthStatus {
    UNAUTHORIZED_EXTERNAL_ONLY,
    AUTHORIZED_ACTIVE,
    AUTHORIZATION_EXPIRED,
    NETWORK_UNAVAILABLE,
    REVOKED
}

/**
 * Granular partner-agreement scopes. None are assumed without explicit written authorization.
 */
enum class JioSaavnPermissionScope {
    CATALOG_SEARCH,
    METADATA_READ,
    PLAYLIST_READ,
    STREAM_PLAYBACK,
    BACKGROUND_PLAYBACK,
    ML_PERSONALIZATION
}

/**
 * Written partner authorization grant supplied via authorized configuration.
 * Never populated from scraped tokens or reverse-engineered credentials.
 */
data class JioSaavnAuthorizationGrant(
    val partnerId: String,
    val accessToken: String,
    val expiresAtEpochMs: Long,
    val grantedScopes: Set<JioSaavnPermissionScope>,
    val revoked: Boolean = false
) {
    fun isValid(nowMs: Long = System.currentTimeMillis()): Boolean {
        return !revoked &&
            partnerId.isNotBlank() &&
            accessToken.isNotBlank() &&
            nowMs < expiresAtEpochMs
    }

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        return !revoked && partnerId.isNotBlank() && accessToken.isNotBlank() && nowMs >= expiresAtEpochMs
    }

    fun hasScope(scope: JioSaavnPermissionScope, nowMs: Long = System.currentTimeMillis()): Boolean {
        return isValid(nowMs) && scope in grantedScopes
    }
}

enum class JioSaavnPlaybackMode {
    AUTHORIZED_NATIVE_MEDIA3,
    EXTERNAL_HANDOFF,
    UNAVAILABLE
}

data class JioSaavnSourceAvailability(
    val status: JioSaavnAuthStatus,
    val nativePlaybackPermitted: Boolean,
    val externalHandoffAvailable: Boolean,
    val userMessage: String
)

data class JioSaavnTrackDto(
    val remoteId: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val album: String = "",
    val albumId: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val canonicalWebUrl: String = "",
    val year: Int = 0
)

data class JioSaavnPlaylistDto(
    val playlistId: String,
    val title: String,
    val curator: String = "JioSaavn",
    val artworkUrl: String? = null,
    val tracks: List<JioSaavnTrackDto> = emptyList()
)

data class JioSaavnPlaybackPlan(
    val mode: JioSaavnPlaybackMode,
    val route: PlaybackRoute,
    val capabilities: PlaybackCapabilities,
    val resolvedStream: ResolvedStream? = null,
    val externalHandoffUrl: String? = null,
    val status: JioSaavnAuthStatus,
    val userMessage: String
)

class JioSaavnUnauthorizedException(message: String) : IllegalStateException(message)
class JioSaavnNetworkException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * Injectable partner API transport contract.
 * The default implementation performs ZERO unofficial API calls and ZERO scraping;
 * an authorized partner client may be injected only after written approval.
 */
interface JioSaavnPartnerApiClient {
    suspend fun searchTracks(grant: JioSaavnAuthorizationGrant, query: String, limit: Int): List<JioSaavnTrackDto>
    suspend fun browseCatalog(grant: JioSaavnAuthorizationGrant, category: String, limit: Int): List<JioSaavnTrackDto>
    suspend fun fetchPlaylist(grant: JioSaavnAuthorizationGrant, playlistId: String): JioSaavnPlaylistDto
    suspend fun resolveAuthorizedStream(
        grant: JioSaavnAuthorizationGrant,
        remoteItemId: String,
        qualityTier: String
    ): ResolvedStream
}

object UnconfiguredJioSaavnPartnerClient : JioSaavnPartnerApiClient {
    private const val MSG = "Authorized JioSaavn partner API client is not configured; use external handoff."
    override suspend fun searchTracks(grant: JioSaavnAuthorizationGrant, query: String, limit: Int): List<JioSaavnTrackDto> {
        throw JioSaavnUnauthorizedException(MSG)
    }

    override suspend fun browseCatalog(grant: JioSaavnAuthorizationGrant, category: String, limit: Int): List<JioSaavnTrackDto> {
        throw JioSaavnUnauthorizedException(MSG)
    }

    override suspend fun fetchPlaylist(grant: JioSaavnAuthorizationGrant, playlistId: String): JioSaavnPlaylistDto {
        throw JioSaavnUnauthorizedException(MSG)
    }

    override suspend fun resolveAuthorizedStream(
        grant: JioSaavnAuthorizationGrant,
        remoteItemId: String,
        qualityTier: String
    ): ResolvedStream {
        throw JioSaavnUnauthorizedException(MSG)
    }
}

/**
 * Isolated, policy-enforced JioSaavn [MusicSourceProvider] adapter.
 *
 * Architectural guarantees:
 * - Zero unofficial APIs, zero stream scraping, zero hidden WebView playback.
 * - Zero independent queue, zero competing MediaSession, zero fourth playback engine.
 * - Defaults to explicit External Handoff ([PlaybackRoute.EXTERNAL_APP]) when written
 *   partner authorization is absent or expired, never faking an in-app PLAYING state.
 * - Strictly isolates JioSaavn listening signals from ML/AI/recommendation pipelines unless
 *   [JioSaavnPermissionScope.ML_PERSONALIZATION] is explicitly granted in writing.
 */
object JioSaavnSourceAdapter : MusicSourceProvider {
    const val SOURCE_ID = "jiosaavn"
    const val PROVIDER_TAG = "JIOSAAVN"
    const val WEB_BASE_URL = "https://www.jiosaavn.com"

    override val sourceId: String = SOURCE_ID
    override val displayName: String = "JioSaavn"

    @Volatile
    private var authorizationGrant: JioSaavnAuthorizationGrant? = null

    @Volatile
    private var partnerClient: JioSaavnPartnerApiClient = UnconfiguredJioSaavnPartnerClient

    @Volatile
    private var lastNetworkUnavailable: Boolean = false

    @Volatile
    internal var clockMs: () -> Long = { System.currentTimeMillis() }

    /**
     * Dynamically reflects ONLY the capabilities currently permitted by a valid written grant.
     * Never advertises DOWNLOAD (JioSaavn domains remain blocked in DownloadSecurityGuard).
     */
    override val capabilities: Set<SourceCapability>
        get() {
            val now = clockMs()
            val grant = authorizationGrant ?: return emptySet()
            if (!grant.isValid(now)) return emptySet()
            val caps = LinkedHashSet<SourceCapability>()
            if (JioSaavnPermissionScope.CATALOG_SEARCH in grant.grantedScopes) {
                caps += SourceCapability.SEARCH
            }
            if (JioSaavnPermissionScope.METADATA_READ in grant.grantedScopes) {
                caps += SourceCapability.BROWSE
            }
            if (JioSaavnPermissionScope.STREAM_PLAYBACK in grant.grantedScopes) {
                caps += SourceCapability.STREAM_HLS
            }
            return caps
        }

    fun configureAuthorizedPartner(
        grant: JioSaavnAuthorizationGrant?,
        client: JioSaavnPartnerApiClient = UnconfiguredJioSaavnPartnerClient
    ) {
        authorizationGrant = grant
        partnerClient = client
        lastNetworkUnavailable = false
    }

    fun clearAuthorization() {
        authorizationGrant = null
        partnerClient = UnconfiguredJioSaavnPartnerClient
        lastNetworkUnavailable = false
    }

    fun isPersonalizationSignalPermitted(nowMs: Long = clockMs()): Boolean {
        val grant = authorizationGrant ?: return false
        return grant.hasScope(JioSaavnPermissionScope.ML_PERSONALIZATION, nowMs)
    }

    fun currentAvailability(nowMs: Long = clockMs()): JioSaavnSourceAvailability {
        val grant = authorizationGrant
        if (lastNetworkUnavailable) {
            return JioSaavnSourceAvailability(
                status = JioSaavnAuthStatus.NETWORK_UNAVAILABLE,
                nativePlaybackPermitted = false,
                externalHandoffAvailable = true,
                userMessage = "JioSaavn is temporarily unreachable due to network loss. Other sources remain available."
            )
        }
        if (grant == null) {
            return JioSaavnSourceAvailability(
                status = JioSaavnAuthStatus.UNAUTHORIZED_EXTERNAL_ONLY,
                nativePlaybackPermitted = false,
                externalHandoffAvailable = true,
                userMessage = "Native JioSaavn playback requires official partner authorization. Open in JioSaavn instead."
            )
        }
        if (grant.revoked) {
            return JioSaavnSourceAvailability(
                status = JioSaavnAuthStatus.REVOKED,
                nativePlaybackPermitted = false,
                externalHandoffAvailable = true,
                userMessage = "JioSaavn partner authorization was revoked. Falling back to external handoff."
            )
        }
        if (grant.isExpired(nowMs)) {
            return JioSaavnSourceAvailability(
                status = JioSaavnAuthStatus.AUTHORIZATION_EXPIRED,
                nativePlaybackPermitted = false,
                externalHandoffAvailable = true,
                userMessage = "JioSaavn authorization expired. Re-authorize or open externally in JioSaavn."
            )
        }
        val canStream = JioSaavnPermissionScope.STREAM_PLAYBACK in grant.grantedScopes
        return JioSaavnSourceAvailability(
            status = JioSaavnAuthStatus.AUTHORIZED_ACTIVE,
            nativePlaybackPermitted = canStream,
            externalHandoffAvailable = true,
            userMessage = if (canStream) {
                "JioSaavn authorized partner playback active."
            } else {
                "JioSaavn metadata authorized; playback opens externally in JioSaavn."
            }
        )
    }

    /**
     * Declares honest playback capabilities for [UnifiedPlaybackCoordinator] so UI and MediaSession
     * never advertise unsupported controls (no seeking/background/MediaSession on external handoff).
     */
    fun declaredPlaybackCapabilities(nowMs: Long = clockMs()): PlaybackCapabilities {
        val grant = authorizationGrant ?: return PlaybackCapabilities.EXTERNAL_HANDOFF_DEFAULT
        if (!grant.hasScope(JioSaavnPermissionScope.STREAM_PLAYBACK, nowMs)) {
            return PlaybackCapabilities.EXTERNAL_HANDOFF_DEFAULT
        }
        val bgAllowed = grant.hasScope(JioSaavnPermissionScope.BACKGROUND_PLAYBACK, nowMs)
        return PlaybackCapabilities(
            canSeek = true,
            canQueue = true,
            canShuffle = true,
            canRepeat = true,
            canBackgroundPlay = bgAllowed,
            canPublishSystemSession = bgAllowed,
            supportsAudioEffects = false
        )
    }

    override fun supportsDownload(): Boolean = false

    override suspend fun search(context: Context, query: String, limit: Int): Result<List<Track>> {
        val clean = query.trim()
        if (clean.isBlank()) return Result.success(emptyList())
        val grant = requireValidScope(JioSaavnPermissionScope.CATALOG_SEARCH)
            .getOrElse { return Result.failure(it) }
        return try {
            val items = partnerClient.searchTracks(grant, clean, limit.coerceIn(1, 50))
            lastNetworkUnavailable = false
            Result.success(items.map(::toCanonicalTrack))
        } catch (net: JioSaavnNetworkException) {
            lastNetworkUnavailable = true
            Result.failure(net)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun browse(context: Context, category: String, limit: Int): Result<List<Track>> {
        val grant = requireValidScope(JioSaavnPermissionScope.METADATA_READ)
            .getOrElse { return Result.failure(it) }
        return try {
            val items = partnerClient.browseCatalog(grant, category.trim().ifBlank { "trending" }, limit.coerceIn(1, 50))
            lastNetworkUnavailable = false
            Result.success(items.map(::toCanonicalTrack))
        } catch (net: JioSaavnNetworkException) {
            lastNetworkUnavailable = true
            Result.failure(net)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchAuthorizedPlaylist(playlistId: String): Result<Pair<JioSaavnPlaylistDto, List<Track>>> {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank()) return Result.failure(IllegalArgumentException("Playlist ID is blank"))
        val grant = requireValidScope(JioSaavnPermissionScope.PLAYLIST_READ)
            .getOrElse { return Result.failure(it) }
        return try {
            val playlist = partnerClient.fetchPlaylist(grant, cleanId)
            lastNetworkUnavailable = false
            Result.success(playlist to playlist.tracks.map(::toCanonicalTrack))
        } catch (net: JioSaavnNetworkException) {
            lastNetworkUnavailable = true
            Result.failure(net)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun resolveStream(
        context: Context,
        remoteItemId: String,
        qualityTier: String
    ): Result<ResolvedStream> {
        val cleanId = remoteItemId.trim()
        if (cleanId.isBlank()) return Result.failure(IllegalArgumentException("Missing JioSaavn item ID"))
        val grant = requireValidScope(JioSaavnPermissionScope.STREAM_PLAYBACK)
            .getOrElse { return Result.failure(it) }
        return try {
            val stream = partnerClient.resolveAuthorizedStream(grant, cleanId, qualityTier)
            lastNetworkUnavailable = false
            Result.success(stream)
        } catch (net: JioSaavnNetworkException) {
            lastNetworkUnavailable = true
            Result.failure(net)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Resolves an honest playback plan: either authorized native Media3 playback OR explicit
     * External Handoff to JioSaavn (never faking a PLAYING state inside Music Gallery).
     */
    suspend fun planPlayback(
        context: Context,
        track: Track,
        qualityTier: String = "high"
    ): JioSaavnPlaybackPlan {
        val remoteId = extractRemoteId(track)
        val handoffUrl = buildExternalHandoffUrl(remoteId = remoteId, fallbackQuery = "${track.title} ${track.artist}")
        val availability = currentAvailability()
        if (!availability.nativePlaybackPermitted || remoteId.isBlank()) {
            return JioSaavnPlaybackPlan(
                mode = JioSaavnPlaybackMode.EXTERNAL_HANDOFF,
                route = PlaybackRoute.EXTERNAL_APP,
                capabilities = PlaybackCapabilities.EXTERNAL_HANDOFF_DEFAULT,
                resolvedStream = null,
                externalHandoffUrl = handoffUrl,
                status = availability.status,
                userMessage = availability.userMessage
            )
        }
        val streamResult = resolveStream(context, remoteId, qualityTier)
        return streamResult.fold(
            onSuccess = { stream ->
                JioSaavnPlaybackPlan(
                    mode = JioSaavnPlaybackMode.AUTHORIZED_NATIVE_MEDIA3,
                    route = PlaybackRoute.MEDIA3_NATIVE,
                    capabilities = declaredPlaybackCapabilities(),
                    resolvedStream = stream,
                    externalHandoffUrl = handoffUrl,
                    status = JioSaavnAuthStatus.AUTHORIZED_ACTIVE,
                    userMessage = "Playing via authorized JioSaavn partner stream."
                )
            },
            onFailure = { err ->
                val status = if (err is JioSaavnNetworkException) {
                    JioSaavnAuthStatus.NETWORK_UNAVAILABLE
                } else {
                    currentAvailability().status
                }
                JioSaavnPlaybackPlan(
                    mode = JioSaavnPlaybackMode.EXTERNAL_HANDOFF,
                    route = PlaybackRoute.EXTERNAL_APP,
                    capabilities = PlaybackCapabilities.EXTERNAL_HANDOFF_DEFAULT,
                    resolvedStream = null,
                    externalHandoffUrl = handoffUrl,
                    status = status,
                    userMessage = err.message ?: "Unable to stream natively; open in JioSaavn."
                )
            }
        )
    }

    fun buildExternalHandoffUrl(remoteId: String? = null, fallbackQuery: String = ""): String {
        val cleanId = remoteId?.trim().orEmpty()
        if (cleanId.startsWith("https://www.jiosaavn.com/") || cleanId.startsWith("https://jiosaavn.com/")) {
            return cleanId
        }
        val cleanQuery = fallbackQuery.trim()
        if (cleanQuery.isNotBlank()) {
            return "$WEB_BASE_URL/search/song/${URLEncoder.encode(cleanQuery, "UTF-8")}"
        }
        return WEB_BASE_URL
    }

    fun canonicalIdentity(remoteId: String): TrackIdentity =
        TrackIdentity.forOpenCatalog(SOURCE_ID, remoteId)

    fun isJioSaavnTrack(track: Track): Boolean {
        val src = track.source
        if (src is TrackSource.OpenCatalog && src.providerId.equals(PROVIDER_TAG, ignoreCase = true)) {
            return true
        }
        val key = track.resolvedStableKey().lowercase()
        return key.startsWith("open:jiosaavn:") || key.startsWith("jiosaavn:")
    }

    fun extractRemoteId(track: Track): String {
        val src = track.source
        if (src is TrackSource.OpenCatalog && src.providerId.equals(PROVIDER_TAG, ignoreCase = true)) {
            return src.remoteItemId.trim()
        }
        val key = track.resolvedStableKey()
        return when {
            key.startsWith("open:jiosaavn:", ignoreCase = true) -> key.substringAfter("open:jiosaavn:")
            key.startsWith("jiosaavn:", ignoreCase = true) -> key.substringAfter("jiosaavn:")
            else -> ""
        }
    }

    fun toCanonicalTrack(dto: JioSaavnTrackDto): Track {
        val cleanId = dto.remoteId.trim()
        val stableKey = "open:$SOURCE_ID:$cleanId"
        val mgUri = "mg-stream://$SOURCE_ID/${URLEncoder.encode(cleanId, "UTF-8")}"
        val deterministicId = -8_000_000_000L - (abs(cleanId.hashCode().toLong()) % 900_000_000L)
        val safeArtwork = dto.artworkUrl?.trim()?.takeIf { it.startsWith("https://") }
        return Track(
            id = deterministicId,
            title = dto.title.trim().ifBlank { "Untitled JioSaavn Track" },
            artist = dto.artist.trim().ifBlank { "Unknown Artist" },
            album = dto.album.trim().ifBlank { "JioSaavn" },
            durationMs = dto.durationMs.coerceAtLeast(0L),
            artworkUri = safeArtwork,
            contentUri = mgUri,
            folderPath = "Authorized Partner · JioSaavn",
            folderName = displayName,
            filePath = dto.canonicalWebUrl.ifBlank { mgUri },
            year = dto.year.coerceAtLeast(0),
            source = TrackSource.OpenCatalog(PROVIDER_TAG, cleanId),
            stableTrackKey = stableKey
        )
    }

    private fun requireValidScope(scope: JioSaavnPermissionScope): Result<JioSaavnAuthorizationGrant> {
        val now = clockMs()
        val grant = authorizationGrant
            ?: return Result.failure(
                JioSaavnUnauthorizedException("JioSaavn $scope requires written partner authorization.")
            )
        if (grant.revoked) {
            return Result.failure(JioSaavnUnauthorizedException("JioSaavn partner authorization has been revoked."))
        }
        if (grant.isExpired(now)) {
            return Result.failure(JioSaavnUnauthorizedException("JioSaavn partner authorization has expired."))
        }
        if (scope !in grant.grantedScopes) {
            return Result.failure(JioSaavnUnauthorizedException("JioSaavn grant does not include scope $scope."))
        }
        return Result.success(grant)
    }
}
