package com.prathyushin.musicgallery.playback

import android.content.Context
import android.content.Intent
import android.media.MediaRouter
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class CastProtocol(val label: String) {
    DLNA_UPNP("DLNA / UPnP"),
    CHROMECAST_SYSTEM_ROUTE("Chromecast / Cast"),
    EXTERNAL_SPEAKER_BT("External Speaker")
}

data class CastDevice(
    val id: String,
    val name: String,
    val protocol: CastProtocol,
    val controlUrl: String = "",
    val renderingControlUrl: String = "",
    val locationUrl: String = "",
    val hostAddress: String = "",
    val manufacturer: String = "",
    val modelName: String = "",
    val supportsVolume: Boolean = false
)

data class CastSessionState(
    val activeDevice: CastDevice? = null,
    val isScanning: Boolean = false,
    val discoveredDevices: List<CastDevice> = emptyList(),
    val isCasting: Boolean = false,
    val isRemotePlaying: Boolean = false,
    val remoteTrackTitle: String = "",
    val remoteVolumePercent: Int = 65,
    val lastError: String? = null
)

/**
 * Pure-Kotlin UPnP/DLNA SSDP, XML description, DIDL-Lite, and SOAP protocol helpers.
 * Kept strictly independent of Android framework classes so every protocol path is unit-tested.
 */
object DlnaProtocolHelper {
    const val SSDP_MULTICAST_HOST = "239.255.255.250"
    const val SSDP_MULTICAST_PORT = 1900
    const val AV_TRANSPORT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"
    const val RENDERING_CONTROL_SERVICE = "urn:schemas-upnp-org:service:RenderingControl:1"
    const val MEDIA_RENDERER_TARGET = "urn:schemas-upnp-org:device:MediaRenderer:1"

    fun buildSsdpMSearchPacket(
        searchTarget: String = AV_TRANSPORT_SERVICE,
        mxSeconds: Int = 2
    ): String {
        val clampedMx = mxSeconds.coerceIn(1, 5)
        return buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: $SSDP_MULTICAST_HOST:$SSDP_MULTICAST_PORT\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: $clampedMx\r\n")
            append("ST: $searchTarget\r\n")
            append("USER-AGENT: MusicGallery/6.0 UPnP/1.1\r\n")
            append("\r\n")
        }
    }

    fun parseSsdpResponse(rawResponse: String): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        rawResponse.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            val colonIdx = line.indexOf(':')
            if (colonIdx > 0) {
                val key = line.substring(0, colonIdx).trim().uppercase(Locale.US)
                val value = line.substring(colonIdx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    headers[key] = value
                }
            }
        }
        return headers
    }

    fun resolveControlUrl(locationUrl: String, rawControlUrl: String): String {
        val trimmed = rawControlUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        return runCatching {
            val base = URL(locationUrl)
            URL(base, trimmed).toString()
        }.getOrElse {
            val cleanBase = locationUrl.trimEnd('/')
            val cleanPath = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
            "$cleanBase$cleanPath"
        }
    }

    fun parseDeviceDescriptionXml(xml: String, locationUrl: String): CastDevice? {
        if (xml.isBlank()) return null

        val avTransportControl = extractServiceControlUrl(xml, AV_TRANSPORT_SERVICE) ?: return null
        val renderingControl = extractServiceControlUrl(xml, RENDERING_CONTROL_SERVICE)

        val friendlyName = extractXmlTag(xml, "friendlyName")
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { URL(locationUrl).host }.getOrNull()
            ?: "DLNA Speaker"
        val manufacturer = extractXmlTag(xml, "manufacturer").orEmpty()
        val modelName = extractXmlTag(xml, "modelName").orEmpty()
        val udn = extractXmlTag(xml, "UDN")?.takeIf { it.isNotBlank() } ?: locationUrl
        val host = runCatching { URL(locationUrl).host }.getOrDefault("")

        return CastDevice(
            id = "dlna:$udn",
            name = friendlyName.trim(),
            protocol = CastProtocol.DLNA_UPNP,
            controlUrl = resolveControlUrl(locationUrl, avTransportControl),
            renderingControlUrl = renderingControl?.let { resolveControlUrl(locationUrl, it) }.orEmpty(),
            locationUrl = locationUrl,
            hostAddress = host,
            manufacturer = manufacturer.trim(),
            modelName = modelName.trim(),
            supportsVolume = !renderingControl.isNullOrBlank()
        )
    }

    private fun extractXmlTag(xml: String, tagName: String): String? {
        val regex = Regex(
            pattern = "<(?:[a-zA-Z0-9_-]+:)?$tagName(?:\\s[^>]*)?>(.*?)</(?:[a-zA-Z0-9_-]+:)?$tagName>",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.let(::xmlUnescape)
    }

    private fun extractServiceControlUrl(xml: String, serviceType: String): String? {
        val serviceRegex = Regex(
            pattern = "<(?:[a-zA-Z0-9_-]+:)?service(?:\\s[^>]*)?>(.*?)</(?:[a-zA-Z0-9_-]+:)?service>",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (match in serviceRegex.findAll(xml)) {
            val block = match.groupValues[1]
            val type = extractXmlTag(block, "serviceType") ?: continue
            if (type.equals(serviceType, ignoreCase = true) ||
                type.contains(serviceType.substringBeforeLast(':'), ignoreCase = true)
            ) {
                val ctrl = extractXmlTag(block, "controlURL")
                if (!ctrl.isNullOrBlank()) return ctrl
            }
        }
        return null
    }

    fun xmlEscape(value: String): String = buildString(value.length + 16) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    fun xmlUnescape(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    fun formatUpnpTime(positionMs: Long): String {
        val totalSeconds = (positionMs.coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun inferMimeType(pathOrUrl: String): String {
        val lower = pathOrUrl.substringBefore('?').lowercase(Locale.US)
        return when {
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".m4a") || lower.endsWith(".aac") || lower.endsWith(".mp4") -> "audio/mp4"
            lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".webm") -> "audio/webm"
            else -> "audio/mpeg"
        }
    }

    fun buildDidlLiteMetadata(
        title: String,
        artist: String,
        album: String,
        streamUrl: String,
        durationMs: Long,
        mimeType: String = "audio/mpeg",
        artworkUrl: String? = null
    ): String {
        val safeTitle = xmlEscape(title.ifBlank { "Untitled Track" })
        val safeArtist = xmlEscape(artist.ifBlank { "Unknown Artist" })
        val safeAlbum = xmlEscape(album.ifBlank { "Music Gallery" })
        val safeUrl = xmlEscape(streamUrl)
        val durationAttr = if (durationMs > 0L) " duration=\"${formatUpnpTime(durationMs)}\"" else ""
        val artTag = artworkUrl?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }?.let { "<upnp:albumArtURI>${xmlEscape(it)}</upnp:albumArtURI>" }.orEmpty()

        return "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
            "<item id=\"0\" parentID=\"-1\" restricted=\"1\">" +
            "<dc:title>$safeTitle</dc:title>" +
            "<dc:creator>$safeArtist</dc:creator>" +
            "<upnp:artist>$safeArtist</upnp:artist>" +
            "<upnp:album>$safeAlbum</upnp:album>" +
            artTag +
            "<upnp:class>object.item.audioItem.musicTrack</upnp:class>" +
            "<res protocolInfo=\"http-get:*:$mimeType:*\"$durationAttr>$safeUrl</res>" +
            "</item></DIDL-Lite>"
    }

    fun buildSetAvTransportUriSoap(streamUrl: String, didlMetadata: String): String {
        val escapedUrl = xmlEscape(streamUrl)
        val escapedMeta = xmlEscape(didlMetadata)
        return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:SetAVTransportURI xmlns:u="$AV_TRANSPORT_SERVICE">
      <InstanceID>0</InstanceID>
      <CurrentURI>$escapedUrl</CurrentURI>
      <CurrentURIMetaData>$escapedMeta</CurrentURIMetaData>
    </u:SetAVTransportURI>
  </s:Body>
</s:Envelope>"""
    }

    fun buildPlaySoap(): String = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Play xmlns:u="$AV_TRANSPORT_SERVICE">
      <InstanceID>0</InstanceID>
      <Speed>1</Speed>
    </u:Play>
  </s:Body>
</s:Envelope>"""

    fun buildPauseSoap(): String = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Pause xmlns:u="$AV_TRANSPORT_SERVICE">
      <InstanceID>0</InstanceID>
    </u:Pause>
  </s:Body>
</s:Envelope>"""

    fun buildStopSoap(): String = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Stop xmlns:u="$AV_TRANSPORT_SERVICE">
      <InstanceID>0</InstanceID>
    </u:Stop>
  </s:Body>
</s:Envelope>"""

    fun buildSeekSoap(positionMs: Long): String {
        val target = formatUpnpTime(positionMs)
        return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:Seek xmlns:u="$AV_TRANSPORT_SERVICE">
      <InstanceID>0</InstanceID>
      <Unit>REL_TIME</Unit>
      <Target>$target</Target>
    </u:Seek>
  </s:Body>
</s:Envelope>"""
    }

    fun buildSetVolumeSoap(volumePercent: Int): String {
        val clamped = volumePercent.coerceIn(0, 100)
        return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:SetVolume xmlns:u="$RENDERING_CONTROL_SERVICE">
      <InstanceID>0</InstanceID>
      <Channel>Master</Channel>
      <DesiredVolume>$clamped</DesiredVolume>
    </u:SetVolume>
  </s:Body>
</s:Envelope>"""
    }

    fun buildLanStreamUrl(lanIp: String, port: Int, token: String, extension: String = "mp3"): String {
        val cleanExt = extension.trim().trimStart('.').ifBlank { "mp3" }
        return "http://$lanIp:$port/stream/$token.$cleanExt"
    }
}

/**
 * Lightweight local LAN HTTP audio server for streaming device-local files to DLNA/UPnP speakers & TVs.
 * Supports HTTP Range requests so hardware renderers can buffer and seek reliably.
 */
internal class LanTrackHttpServer(private val appContext: Context) {
    private var serverSocket: ServerSocket? = null
    private val running = AtomicBoolean(false)
    private val clientPool = java.util.concurrent.Executors.newFixedThreadPool(4)
    @Volatile private var activeToken: String = ""
    @Volatile private var activeTrack: Track? = null
    @Volatile private var activeMimeType: String = "audio/mpeg"

    fun serveTrack(track: Track): String? {
        val lanIp = findLocalIpv4Address() ?: return null
        ensureStarted()
        val port = serverSocket?.localPort ?: return null
        val token = UUID.randomUUID().toString().replace("-", "")
        val ext = track.filePath.substringAfterLast('.', "")
            .takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) } ?: "mp3"
        activeToken = token
        activeTrack = track
        activeMimeType = DlnaProtocolHelper.inferMimeType(track.filePath.ifBlank { track.contentUri.orEmpty() })
        return DlnaProtocolHelper.buildLanStreamUrl(lanIp, port, token, ext)
    }

    private fun ensureStarted() {
        if (running.get() && serverSocket?.isClosed == false) return
        val socket = ServerSocket(0)
        serverSocket = socket
        running.set(true)
        Thread({
            while (running.get() && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    clientPool.execute { handleClient(client) }
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }, "MG-DLNA-HttpServer").start()
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 10_000
            val out = sock.getOutputStream()
            if (!isAllowedLanClient(sock.inetAddress)) {
                out.write(
                    ("HTTP/1.1 403 Forbidden\r\n" +
                        "X-Content-Type-Options: nosniff\r\n" +
                        "Cache-Control: no-store\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n\r\n").toByteArray()
                )
                out.flush()
                return
            }
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            val method = parts.getOrNull(0)?.uppercase(Locale.US) ?: return
            val path = parts.getOrNull(1).orEmpty()

            if (!isAllowedHttpMethod(method)) {
                out.write(
                    ("HTTP/1.1 405 Method Not Allowed\r\n" +
                        "Allow: GET, HEAD\r\n" +
                        "X-Content-Type-Options: nosniff\r\n" +
                        "Cache-Control: no-store\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n\r\n").toByteArray()
                )
                out.flush()
                return
            }

            var rangeHeader: String? = null
            var headerLines = 0
            while (headerLines < 32) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                headerLines++
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(':').trim()
                }
            }

            val track = activeTrack
            val token = activeToken
            val cleanPath = path.substringBefore('?').trim('/')
            val pathToken = cleanPath.substringAfterLast('/').substringBefore('.')
            val tokenValid = token.isNotBlank() && java.security.MessageDigest.isEqual(
                pathToken.toByteArray(Charsets.UTF_8),
                token.toByteArray(Charsets.UTF_8)
            )
            if (track == null || !tokenValid) {
                out.write(
                    ("HTTP/1.1 404 Not Found\r\n" +
                        "X-Content-Type-Options: nosniff\r\n" +
                        "Cache-Control: no-store\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n\r\n").toByteArray()
                )
                out.flush()
                return
            }

            val opened = openTrackStream(track)
            if (opened == null) {
                out.write(
                    ("HTTP/1.1 404 Not Found\r\n" +
                        "X-Content-Type-Options: nosniff\r\n" +
                        "Cache-Control: no-store\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n\r\n").toByteArray()
                )
                out.flush()
                return
            }

            val (rawStream, totalLength) = opened
            BufferedInputStream(rawStream).use { input ->
                var start = 0L
                var end = if (totalLength > 0L) totalLength - 1L else -1L
                var isPartial = false

                if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=") && totalLength > 0L) {
                    val rangeSpec = rangeHeader.removePrefix("bytes=").substringBefore(',')
                    val startStr = rangeSpec.substringBefore('-').trim()
                    val endStr = rangeSpec.substringAfter('-', "").trim()
                    val parsedStart = startStr.toLongOrNull()
                    val parsedEnd = endStr.toLongOrNull()
                    if (parsedStart != null && parsedStart in 0 until totalLength) {
                        start = parsedStart
                        end = (parsedEnd ?: (totalLength - 1L)).coerceIn(start, totalLength - 1L)
                        isPartial = true
                    }
                }

                val contentLength = if (totalLength > 0L && end >= start) (end - start + 1L) else -1L
                val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                val headers = buildString {
                    append("$statusLine\r\n")
                    append("Content-Type: $activeMimeType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("X-Content-Type-Options: nosniff\r\n")
                    append("Cache-Control: no-store\r\n")
                    append("transferMode.dlna.org: Streaming\r\n")
                    append("contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n")
                    if (contentLength >= 0L) {
                        append("Content-Length: $contentLength\r\n")
                    }
                    if (isPartial && totalLength > 0L) {
                        append("Content-Range: bytes $start-$end/$totalLength\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray())
                out.flush()

                if (method == "HEAD") return

                if (start > 0L) {
                    var toSkip = start
                    while (toSkip > 0L) {
                        val skipped = input.skip(toSkip)
                        if (skipped <= 0L) break
                        toSkip -= skipped
                    }
                }

                val buffer = ByteArray(16 * 1024)
                var remaining = contentLength
                while (true) {
                    val maxRead = if (remaining < 0L) buffer.size else minOf(buffer.size.toLong(), remaining).toInt()
                    if (maxRead == 0) break
                    val read = input.read(buffer, 0, maxRead)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    if (remaining > 0L) remaining -= read
                }
                out.flush()
            }
        }
    }

    private fun openTrackStream(track: Track): Pair<InputStream, Long>? {
        val filePath = track.filePath
        if (filePath.isNotBlank()) {
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                return FileInputStream(file) to file.length()
            }
        }
        val uriStr = track.contentUri
        if (!uriStr.isNullOrBlank()) {
            val uri = Uri.parse(uriStr)
            val length = runCatching {
                appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
            val stream = runCatching { appContext.contentResolver.openInputStream(uri) }.getOrNull()
            if (stream != null) return stream to length
        }
        return null
    }

    fun stop() {
        running.set(false)
        activeTrack = null
        activeToken = ""
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    companion object {
        internal fun isAllowedLanClient(address: InetAddress?): Boolean {
            if (address == null) return false
            return address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress
        }

        internal fun isAllowedHttpMethod(method: String): Boolean {
            val normalized = method.trim().uppercase(Locale.US)
            return normalized == "GET" || normalized == "HEAD"
        }

        fun findLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                var fallback: String? = null
                while (interfaces.hasMoreElements()) {
                    val iface = interfaces.nextElement()
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val host = addr.hostAddress ?: continue
                            if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                                return host
                            }
                            if (fallback == null) fallback = host
                        }
                    }
                }
                fallback
            }.getOrNull()
        }
    }
}

/**
 * Unified Casting, Chromecast/System Cast, DLNA/UPnP, and External Speaker engine.
 * Works across both Play and Direct (FOSS) flavors without proprietary GMS-only dependencies.
 */
object CastAndDlnaEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(CastSessionState())
    val state: StateFlow<CastSessionState> = _state.asStateFlow()

    @Volatile private var lanServer: LanTrackHttpServer? = null

    fun scanDevices(context: Context) {
        val appContext = context.applicationContext
        if (_state.value.isScanning) return

        _state.update { it.copy(isScanning = true, lastError = null) }
        scope.launch {
            val found = LinkedHashMap<String, CastDevice>()

            // 1. Discover Android MediaRouter routes (Bluetooth speakers, wireless displays, Cast routes)
            scanMediaRouterDevices(appContext).forEach { device ->
                found[device.id] = device
            }

            // 2. Discover LAN DLNA / UPnP AVTransport renderers via SSDP M-SEARCH
            discoverDlnaDevices(appContext).forEach { device ->
                found[device.id] = device
            }

            _state.update { current ->
                current.copy(
                    isScanning = false,
                    discoveredDevices = found.values.toList(),
                    lastError = null
                )
            }
        }
    }

    fun castTrack(context: Context, device: CastDevice, track: Track) {
        val appContext = context.applicationContext
        if (device.protocol == CastProtocol.CHROMECAST_SYSTEM_ROUTE) {
            openSystemCastSettings(context)
            _state.update {
                it.copy(
                    activeDevice = device,
                    isCasting = true,
                    isRemotePlaying = true,
                    remoteTrackTitle = track.title,
                    lastError = null
                )
            }
            return
        }

        if (device.protocol == CastProtocol.EXTERNAL_SPEAKER_BT) {
            selectMediaRouterDevice(appContext, device.name)
            _state.update {
                it.copy(
                    activeDevice = device,
                    isCasting = false,
                    isRemotePlaying = true,
                    remoteTrackTitle = track.title,
                    lastError = null
                )
            }
            return
        }

        // DLNA / UPnP AVTransport casting
        scope.launch {
            try {
                val streamUrl = resolveStreamUrlForDlna(appContext, track)
                if (streamUrl.isNullOrBlank()) {
                    _state.update {
                        it.copy(lastError = "Connect to Wi-Fi to cast local or stream audio to ${device.name}.")
                    }
                    return@launch
                }
                val mimeType = DlnaProtocolHelper.inferMimeType(streamUrl)
                val didl = DlnaProtocolHelper.buildDidlLiteMetadata(
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    streamUrl = streamUrl,
                    durationMs = track.durationMs,
                    mimeType = mimeType,
                    artworkUrl = track.artworkUri
                )
                val setUriOk = sendSoapAction(
                    controlUrl = device.controlUrl,
                    serviceType = DlnaProtocolHelper.AV_TRANSPORT_SERVICE,
                    action = "SetAVTransportURI",
                    soapBody = DlnaProtocolHelper.buildSetAvTransportUriSoap(streamUrl, didl)
                )
                if (!setUriOk) {
                    _state.update { it.copy(lastError = "${device.name} rejected the stream URI.") }
                    return@launch
                }
                val playOk = sendSoapAction(
                    controlUrl = device.controlUrl,
                    serviceType = DlnaProtocolHelper.AV_TRANSPORT_SERVICE,
                    action = "Play",
                    soapBody = DlnaProtocolHelper.buildPlaySoap()
                )
                _state.update {
                    it.copy(
                        activeDevice = device,
                        isCasting = playOk,
                        isRemotePlaying = playOk,
                        remoteTrackTitle = track.title,
                        lastError = if (playOk) null else "Could not start playback on ${device.name}."
                    )
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(lastError = "Cast failed: ${t.message ?: "Unable to reach ${device.name}"}")
                }
            }
        }
    }

    fun toggleRemotePlayPause() {
        val current = _state.value
        val device = current.activeDevice ?: return
        if (device.protocol != CastProtocol.DLNA_UPNP) return
        val nextPlay = !current.isRemotePlaying
        scope.launch {
            val ok = sendSoapAction(
                controlUrl = device.controlUrl,
                serviceType = DlnaProtocolHelper.AV_TRANSPORT_SERVICE,
                action = if (nextPlay) "Play" else "Pause",
                soapBody = if (nextPlay) DlnaProtocolHelper.buildPlaySoap() else DlnaProtocolHelper.buildPauseSoap()
            )
            if (ok) {
                _state.update { it.copy(isRemotePlaying = nextPlay, lastError = null) }
            }
        }
    }

    fun seekRemote(positionMs: Long) {
        val device = _state.value.activeDevice ?: return
        if (device.protocol != CastProtocol.DLNA_UPNP) return
        scope.launch {
            sendSoapAction(
                controlUrl = device.controlUrl,
                serviceType = DlnaProtocolHelper.AV_TRANSPORT_SERVICE,
                action = "Seek",
                soapBody = DlnaProtocolHelper.buildSeekSoap(positionMs)
            )
        }
    }

    fun setRemoteVolume(volumePercent: Int) {
        val clamped = volumePercent.coerceIn(0, 100)
        _state.update { it.copy(remoteVolumePercent = clamped) }
        val device = _state.value.activeDevice ?: return
        if (device.protocol != CastProtocol.DLNA_UPNP || device.renderingControlUrl.isBlank()) return
        scope.launch {
            sendSoapAction(
                controlUrl = device.renderingControlUrl,
                serviceType = DlnaProtocolHelper.RENDERING_CONTROL_SERVICE,
                action = "SetVolume",
                soapBody = DlnaProtocolHelper.buildSetVolumeSoap(clamped)
            )
        }
    }

    fun stopCasting() {
        val device = _state.value.activeDevice
        _state.update {
            it.copy(
                activeDevice = null,
                isCasting = false,
                isRemotePlaying = false,
                remoteTrackTitle = "",
                lastError = null
            )
        }
        scope.launch {
            if (device != null && device.protocol == CastProtocol.DLNA_UPNP && device.controlUrl.isNotBlank()) {
                runCatching {
                    sendSoapAction(
                        controlUrl = device.controlUrl,
                        serviceType = DlnaProtocolHelper.AV_TRANSPORT_SERVICE,
                        action = "Stop",
                        soapBody = DlnaProtocolHelper.buildStopSoap()
                    )
                }
            }
            lanServer?.stop()
            lanServer = null
        }
    }

    fun openSystemCastSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_CAST_SETTINGS),
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            Intent(Settings.ACTION_SOUND_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    private fun resolveStreamUrlForDlna(appContext: Context, track: Track): String? {
        val uri = track.contentUri?.trim().orEmpty()
        if (uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)) {
            return uri
        }
        val server = lanServer ?: LanTrackHttpServer(appContext).also { lanServer = it }
        return server.serveTrack(track)
    }

    private fun scanMediaRouterDevices(appContext: Context): List<CastDevice> {
        val results = ArrayList<CastDevice>()
        runCatching {
            val router = appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter ?: return results
            val count = router.routeCount
            for (i in 0 until count) {
                val route = router.getRouteAt(i) ?: continue
                val name = route.name?.toString()?.trim().orEmpty()
                if (name.isBlank() || name.equals("Phone", ignoreCase = true)) continue
                val lower = name.lowercase(Locale.US)
                val isCastLike = (route.supportedTypes and MediaRouter.ROUTE_TYPE_LIVE_VIDEO) != 0 ||
                    lower.contains("chromecast") ||
                    lower.contains("cast") ||
                    lower.contains("tv") ||
                    lower.contains("nest") ||
                    lower.contains("google home")
                val protocol = if (isCastLike) {
                    CastProtocol.CHROMECAST_SYSTEM_ROUTE
                } else {
                    CastProtocol.EXTERNAL_SPEAKER_BT
                }
                results += CastDevice(
                    id = "route:${protocol.name}:$name",
                    name = name,
                    protocol = protocol,
                    modelName = route.description?.toString()?.trim().orEmpty(),
                    supportsVolume = false
                )
            }
        }
        return results
    }

    private fun selectMediaRouterDevice(appContext: Context, targetName: String) {
        runCatching {
            val router = appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter ?: return
            for (i in 0 until router.routeCount) {
                val route = router.getRouteAt(i) ?: continue
                if (route.name?.toString()?.trim().equals(targetName, ignoreCase = true)) {
                    router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, route)
                    return
                }
            }
        }
    }

    private fun discoverDlnaDevices(appContext: Context): List<CastDevice> {
        val locations = LinkedHashSet<String>()
        val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("MusicGalleryDlnaScan")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 1_600
                socket.broadcast = true
                val multicastAddress = InetAddress.getByName(DlnaProtocolHelper.SSDP_MULTICAST_HOST)
                val targets = listOf(
                    DlnaProtocolHelper.AV_TRANSPORT_SERVICE,
                    DlnaProtocolHelper.MEDIA_RENDERER_TARGET
                )
                for (target in targets) {
                    val payload = DlnaProtocolHelper.buildSsdpMSearchPacket(target, mxSeconds = 2).toByteArray()
                    val packet = DatagramPacket(payload, payload.size, multicastAddress, DlnaProtocolHelper.SSDP_MULTICAST_PORT)
                    runCatching { socket.send(packet) }
                }

                val deadline = System.currentTimeMillis() + 2_200L
                val buf = ByteArray(4096)
                while (System.currentTimeMillis() < deadline) {
                    val responsePacket = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(responsePacket)
                        val raw = String(responsePacket.data, 0, responsePacket.length, Charsets.UTF_8)
                        val headers = DlnaProtocolHelper.parseSsdpResponse(raw)
                        headers["LOCATION"]?.takeIf { it.startsWith("http", ignoreCase = true) }?.let {
                            locations += it
                        }
                    } catch (_: SocketTimeoutException) {
                        break
                    }
                }
            }
        } catch (_: Throwable) {
            // Best-effort LAN discovery; ignore when offline or multicast is unavailable
        } finally {
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }

        val devices = ArrayList<CastDevice>()
        for (location in locations.take(12)) {
            val xml = fetchUrlText(location) ?: continue
            DlnaProtocolHelper.parseDeviceDescriptionXml(xml, location)?.let { devices += it }
        }
        return devices
    }

    private fun fetchUrlText(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 2_500
            readTimeout = 2_500
            setRequestProperty("User-Agent", "MusicGallery/6.0 UPnP/1.1")
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun sendSoapAction(
        controlUrl: String,
        serviceType: String,
        action: String,
        soapBody: String
    ): Boolean {
        if (controlUrl.isBlank()) return false
        return runCatching {
            val conn = (URL(controlUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4_000
                readTimeout = 4_000
                setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
                setRequestProperty("SOAPACTION", "\"$serviceType#$action\"")
                setRequestProperty("User-Agent", "MusicGallery/6.0 UPnP/1.1")
            }
            try {
                conn.outputStream.use { it.write(soapBody.toByteArray(Charsets.UTF_8)) }
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }
}
