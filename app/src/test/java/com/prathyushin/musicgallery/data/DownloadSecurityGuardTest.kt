package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class DownloadSecurityGuardTest {

    @Test
    fun validateMusicDownloadUrl_allowsVerifiedOpenCatalogHosts() {
        val allowed = listOf(
            "https://archive.org/download/sample-id/track.mp3",
            "https://ia800501.us.archive.org/12/items/sample/song.mp3",
            "https://mp3d.jamendo.com/download/track/12345/mp32/",
            "https://upload.wikimedia.org/wikipedia/commons/a/ab/Sample.ogg",
            "https://cdn.freesound.org/previews/123/12345_preview.mp3",
            "https://librivox.org/uploads/sample/chapter01.mp3"
        )
        allowed.forEach { url ->
            assertTrue("Expected legal host to be allowed: $url", DownloadSecurityGuard.validateMusicDownloadUrl(url).isSuccess)
        }
    }

    @Test
    fun validateMusicDownloadUrl_blocksIllegalPiracyCommercialAndSsrfUrls() {
        val blocked = listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://rr1---sn-abc.googlevideo.com/videoplayback",
            "https://open.spotify.com/track/123456",
            "https://music.apple.com/us/album/123456",
            "https://soundcloud.com/artist/track",
            "https://y2mate.com/youtube-mp3/abc",
            "https://mp3juices.cc/download/song.mp3",
            "https://thepiratebay.org/description.php?id=1",
            "https://ice2.somafm.com/groovesalad-128-mp3",
            "https://example.com/random-unverified.mp3",
            "https://archive.org/download/live/playlist.m3u8",
            "https://archive.org/download/item/file.torrent",
            "http://archive.org/download/sample/track.mp3",
            "https://127.0.0.1/track.mp3",
            "https://192.168.1.50/track.mp3"
        )
        blocked.forEach { url ->
            assertTrue("Expected restricted/illegal URL to be blocked: $url", DownloadSecurityGuard.validateMusicDownloadUrl(url).isFailure)
        }
    }

    @Test
    fun isPermittedOpenLicense_blocksCopyrightAndDrmLabels() {
        assertTrue(DownloadSecurityGuard.isPermittedOpenLicense("CC BY 4.0"))
        assertTrue(DownloadSecurityGuard.isPermittedOpenLicense("Public Domain"))
        assertTrue(DownloadSecurityGuard.isPermittedOpenLicense("Creative Commons CC0"))
        assertFalse(DownloadSecurityGuard.isPermittedOpenLicense("All Rights Reserved"))
        assertFalse(DownloadSecurityGuard.isPermittedOpenLicense("DRM Protected Stream"))
        assertFalse(DownloadSecurityGuard.isPermittedOpenLicense("Proprietary Commercial"))
    }

    @Test
    fun validateAudioContentType_allowsAudioAndBlocksExecutablesOrHtml() {
        assertTrue(DownloadSecurityGuard.validateAudioContentType("audio/mpeg").isSuccess)
        assertTrue(DownloadSecurityGuard.validateAudioContentType("audio/flac; charset=binary").isSuccess)
        assertTrue(DownloadSecurityGuard.validateAudioContentType("application/ogg").isSuccess)
        assertTrue(DownloadSecurityGuard.validateAudioContentType("application/octet-stream").isSuccess)

        assertTrue(DownloadSecurityGuard.validateAudioContentType("text/html; charset=utf-8").isFailure)
        assertTrue(DownloadSecurityGuard.validateAudioContentType("application/vnd.android.package-archive").isFailure)
        assertTrue(DownloadSecurityGuard.validateAudioContentType("application/javascript").isFailure)
        assertTrue(DownloadSecurityGuard.validateAudioContentType("application/zip").isFailure)
        assertTrue(DownloadSecurityGuard.validateAudioContentType("application/x-executable").isFailure)
    }

    @Test
    fun isValidAudioMagicBytes_acceptsAudioAndRejectsDisguisedMalware() {
        // Valid audio signatures
        assertTrue(DownloadSecurityGuard.isValidAudioMagicBytes(byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00))) // ID3 MP3
        assertTrue(DownloadSecurityGuard.isValidAudioMagicBytes(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00))) // MPEG frame sync
        assertTrue(DownloadSecurityGuard.isValidAudioMagicBytes("OggS\u0000\u0002".toByteArray())) // OGG
        assertTrue(DownloadSecurityGuard.isValidAudioMagicBytes("fLaC\u0000\u0000".toByteArray())) // FLAC
        assertTrue(DownloadSecurityGuard.isValidAudioMagicBytes("RIFF\u0024\u0000\u0000\u0000WAVEfmt ".toByteArray())) // WAV
        assertTrue(DownloadSecurityGuard.isValidAudioMagicBytes(byteArrayOf(0x00, 0x00, 0x00, 0x20, 0x66, 0x74, 0x79, 0x70))) // M4A ftyp
        assertTrue(DownloadSecurityGuard.isValidAudioMagicBytes(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()))) // WebM

        // Disguised malicious / non-audio payloads
        assertFalse(DownloadSecurityGuard.isValidAudioMagicBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14))) // APK / ZIP
        assertFalse(DownloadSecurityGuard.isValidAudioMagicBytes(byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 0x02))) // ELF binary
        assertFalse(DownloadSecurityGuard.isValidAudioMagicBytes(byteArrayOf(0x4D, 0x5A, 0x90.toByte(), 0x00))) // PE/EXE
        assertFalse(DownloadSecurityGuard.isValidAudioMagicBytes("<!DOCTYPE html><html>".toByteArray())) // HTML
        assertFalse(DownloadSecurityGuard.isValidAudioMagicBytes("#!/bin/sh\nrm -rf".toByteArray())) // Script
        assertFalse(DownloadSecurityGuard.isValidAudioMagicBytes("{\"error\":\"forbidden\"}".toByteArray())) // JSON
    }

    @Test
    fun copyVerifiedAudioStream_writesZeroBytesOnDisguisedApk() {
        val fakeApk = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(4096) { 0x41 }
        val out = ByteArrayOutputStream()
        val result = runCatching {
            DownloadSecurityGuard.copyVerifiedAudioStream(
                input = ByteArrayInputStream(fakeApk),
                output = out,
                maxBytes = 1024L * 1024L
            )
        }
        assertTrue(result.isFailure)
        assertEquals(0, out.size())
    }

    @Test
    fun copyVerifiedAudioStream_succeedsForValidMp3AndEnforcesMaxBytes() {
        val validMp3 = byteArrayOf(0x49, 0x44, 0x33, 0x03) + ByteArray(2048) { 0x11 }
        val out = ByteArrayOutputStream()
        val written = DownloadSecurityGuard.copyVerifiedAudioStream(
            input = ByteArrayInputStream(validMp3),
            output = out,
            maxBytes = 10_000L
        )
        assertEquals(validMp3.size.toLong(), written)

        val tooBigOut = ByteArrayOutputStream()
        val capped = runCatching {
            DownloadSecurityGuard.copyVerifiedAudioStream(
                input = ByteArrayInputStream(validMp3),
                output = tooBigOut,
                maxBytes = 1024L
            )
        }
        assertTrue(capped.isFailure)
    }

    @Test
    fun evaluateQuota_enforcesCooldownHourlyDailyAndTotalStorageCaps() {
        val now = 1_700_000_000_000L

        // 1. Cooldown violation (5s ago < 15s cooldown)
        val cooldownBlocked = DownloadSecurityGuard.evaluateQuota(
            recentTimestampsMs = listOf(now - 5_000L),
            totalBytesUsed = 0L,
            nowMs = now
        )
        assertTrue(cooldownBlocked.isFailure)
        assertTrue(cooldownBlocked.exceptionOrNull()?.message?.contains("wait", ignoreCase = true) == true)

        // 2. After cooldown passes, permitted
        val afterCooldown = DownloadSecurityGuard.evaluateQuota(
            recentTimestampsMs = listOf(now - 20_000L),
            totalBytesUsed = 0L,
            nowMs = now
        )
        assertTrue(afterCooldown.isSuccess)

        // 3. Hourly cap (5 downloads within last hour)
        val fiveInLastHour = (1..DownloadSecurityGuard.MAX_DOWNLOADS_PER_HOUR).map { i ->
            now - (i * 60_000L)
        }
        val hourlyBlocked = DownloadSecurityGuard.evaluateQuota(
            recentTimestampsMs = fiveInLastHour,
            totalBytesUsed = 0L,
            nowMs = now
        )
        assertTrue(hourlyBlocked.isFailure)
        assertTrue(hourlyBlocked.exceptionOrNull()?.message?.contains("Hourly", ignoreCase = true) == true)

        // 4. Daily cap (15 downloads spread across last 20 hours, none in last hour)
        val fifteenInLastDay = (1..DownloadSecurityGuard.MAX_DOWNLOADS_PER_DAY).map { i ->
            now - (2L * 3_600_000L) - (i * 1_800_000L)
        }
        val dailyBlocked = DownloadSecurityGuard.evaluateQuota(
            recentTimestampsMs = fifteenInLastDay,
            totalBytesUsed = 0L,
            nowMs = now
        )
        assertTrue(dailyBlocked.isFailure)
        assertTrue(dailyBlocked.exceptionOrNull()?.message?.contains("Daily", ignoreCase = true) == true)

        // 5. Total offline storage cap (1.5 GB)
        val storageBlocked = DownloadSecurityGuard.evaluateQuota(
            recentTimestampsMs = emptyList(),
            totalBytesUsed = DownloadSecurityGuard.MAX_TOTAL_OFFLINE_BYTES,
            nowMs = now
        )
        assertTrue(storageBlocked.isFailure)
        assertTrue(storageBlocked.exceptionOrNull()?.message?.contains("storage cap", ignoreCase = true) == true)
    }
}
