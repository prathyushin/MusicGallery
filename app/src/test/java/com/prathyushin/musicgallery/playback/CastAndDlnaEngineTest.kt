package com.prathyushin.musicgallery.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastAndDlnaEngineTest {

    @Test
    fun ssdpMSearchPacket_containsRequiredUpnpHeadersAndCrlf() {
        val packet = DlnaProtocolHelper.buildSsdpMSearchPacket(mxSeconds = 3)
        assertTrue(packet.startsWith("M-SEARCH * HTTP/1.1\r\n"))
        assertTrue(packet.contains("HOST: 239.255.255.250:1900\r\n"))
        assertTrue(packet.contains("MAN: \"ssdp:discover\"\r\n"))
        assertTrue(packet.contains("MX: 3\r\n"))
        assertTrue(packet.contains("ST: urn:schemas-upnp-org:service:AVTransport:1\r\n"))
        assertTrue(packet.endsWith("\r\n\r\n"))
    }

    @Test
    fun parseSsdpResponse_extractsCaseInsensitiveHeaders() {
        val raw = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            location: http://192.168.1.42:1400/xml/device_description.xml
            ST: urn:schemas-upnp-org:service:AVTransport:1
            USN: uuid:RINCON_000E58A01234::urn:schemas-upnp-org:service:AVTransport:1
        """.trimIndent()

        val headers = DlnaProtocolHelper.parseSsdpResponse(raw)
        assertEquals("http://192.168.1.42:1400/xml/device_description.xml", headers["LOCATION"])
        assertEquals("urn:schemas-upnp-org:service:AVTransport:1", headers["ST"])
        assertTrue(headers["USN"]?.contains("RINCON_000E58A01234") == true)
    }

    @Test
    fun parseDeviceDescriptionXml_extractsAvTransportAndRenderingControlUrls() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Living Room &amp; Den Speaker</friendlyName>
                <manufacturer>Sonos</manufacturer>
                <modelName>Era 300</modelName>
                <UDN>uuid:sonos-era-300-living-room</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/MediaRenderer/AVTransport/Control</controlURL>
                  </service>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
                    <controlURL>/MediaRenderer/RenderingControl/Control</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val device = DlnaProtocolHelper.parseDeviceDescriptionXml(
            xml = xml,
            locationUrl = "http://192.168.1.42:1400/xml/device_description.xml"
        )
        assertNotNull(device)
        device!!
        assertEquals("Living Room & Den Speaker", device.name)
        assertEquals(CastProtocol.DLNA_UPNP, device.protocol)
        assertEquals("http://192.168.1.42:1400/MediaRenderer/AVTransport/Control", device.controlUrl)
        assertEquals("http://192.168.1.42:1400/MediaRenderer/RenderingControl/Control", device.renderingControlUrl)
        assertEquals("192.168.1.42", device.hostAddress)
        assertEquals("Sonos", device.manufacturer)
        assertEquals("Era 300", device.modelName)
        assertTrue(device.supportsVolume)
    }

    @Test
    fun parseDeviceDescriptionXml_returnsNullWhenAvTransportMissing() {
        val xml = """
            <root><device><friendlyName>Wi-Fi Router</friendlyName><serviceList></serviceList></device></root>
        """.trimIndent()
        val device = DlnaProtocolHelper.parseDeviceDescriptionXml(xml, "http://192.168.1.1:5000/root.xml")
        assertNull(device)
    }

    @Test
    fun didlLiteAndSoapEnvelopes_escapeXmlAndFormatTimeCorrectly() {
        val streamUrl = "http://192.168.1.10:49152/stream/abc123.flac"
        val didl = DlnaProtocolHelper.buildDidlLiteMetadata(
            title = "Rock & Roll <Live>",
            artist = "A. R. Rahman & Co.",
            album = "Hits \"2026\"",
            streamUrl = streamUrl,
            durationMs = 245_000L, // 00:04:05
            mimeType = "audio/flac",
            artworkUrl = "https://cdn.example.com/art.jpg?w=500&h=500"
        )
        assertTrue(didl.contains("<dc:title>Rock &amp; Roll &lt;Live&gt;</dc:title>"))
        assertTrue(didl.contains("duration=\"00:04:05\""))
        assertTrue(didl.contains("http-get:*:audio/flac:*"))
        assertTrue(didl.contains("<upnp:albumArtURI>https://cdn.example.com/art.jpg?w=500&amp;h=500</upnp:albumArtURI>"))

        val setUriSoap = DlnaProtocolHelper.buildSetAvTransportUriSoap(streamUrl, didl)
        assertTrue(setUriSoap.contains("<u:SetAVTransportURI"))
        assertTrue(setUriSoap.contains("<CurrentURI>$streamUrl</CurrentURI>"))
        assertTrue(setUriSoap.contains("&lt;DIDL-Lite"))

        val seekSoap = DlnaProtocolHelper.buildSeekSoap(3_723_000L) // 01:02:03
        assertTrue(seekSoap.contains("<Target>01:02:03</Target>"))

        val volSoapHigh = DlnaProtocolHelper.buildSetVolumeSoap(150)
        assertTrue(volSoapHigh.contains("<DesiredVolume>100</DesiredVolume>"))
        val volSoapLow = DlnaProtocolHelper.buildSetVolumeSoap(-10)
        assertTrue(volSoapLow.contains("<DesiredVolume>0</DesiredVolume>"))
    }

    @Test
    fun lanStreamUrlAndMimeInference_workAcrossCommonAudioFormats() {
        assertEquals("audio/flac", DlnaProtocolHelper.inferMimeType("/storage/emulated/0/Music/song.FLAC"))
        assertEquals("audio/mp4", DlnaProtocolHelper.inferMimeType("https://cdn.example.com/audio.m4a?token=1"))
        assertEquals("audio/ogg", DlnaProtocolHelper.inferMimeType("track.opus"))
        assertEquals("audio/wav", DlnaProtocolHelper.inferMimeType("master.wav"))
        assertEquals("audio/mpeg", DlnaProtocolHelper.inferMimeType("track.mp3"))

        val url = DlnaProtocolHelper.buildLanStreamUrl("192.168.1.15", 45123, "tok99", ".flac")
        assertEquals("http://192.168.1.15:45123/stream/tok99.flac", url)
        assertFalse(url.contains(".."))
    }
}
