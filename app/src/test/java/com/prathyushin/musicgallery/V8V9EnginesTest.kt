package com.prathyushin.musicgallery

import com.prathyushin.musicgallery.data.AudiobookStudioEngine
import com.prathyushin.musicgallery.data.LocalVideoCanvasResolver
import com.prathyushin.musicgallery.data.MgThemeEngine
import com.prathyushin.musicgallery.data.ScrobbleQueueEngine
import com.prathyushin.musicgallery.ecosystem.HandoffPacket
import com.prathyushin.musicgallery.ecosystem.LanSyncAndMeshEngine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.platform.AppFunctionCommand
import com.prathyushin.musicgallery.platform.AppFunctionsBridge
import com.prathyushin.musicgallery.playback.AmbientSoundMode
import com.prathyushin.musicgallery.playback.AudiophileDspEngine
import com.prathyushin.musicgallery.playback.AuracastBroadcastManager
import com.prathyushin.musicgallery.playback.BuiltInIrProfile
import com.prathyushin.musicgallery.playback.EarCalibrationPoint
import com.prathyushin.musicgallery.playback.LoopRollDivision
import com.prathyushin.musicgallery.playback.MidiAction
import com.prathyushin.musicgallery.playback.SpatialAmbientStageEngine
import com.prathyushin.musicgallery.playback.SpatialAudioEngine
import com.prathyushin.musicgallery.playback.StemChannel
import com.prathyushin.musicgallery.playback.StemRemixEngine
import com.prathyushin.musicgallery.playback.VirtualSoundNode
import com.prathyushin.musicgallery.radio.MusicMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class V8V9EnginesTest {

    private fun sampleTrack(
        id: Long = 1L,
        title: String = "Midnight Rain",
        artist: String = "Kochi Collective",
        album: String = "Monsoon Tapes",
        durationMs: Long = 240_000L,
        folder: String = "Music",
        filePath: String = "/storage/emulated/0/Music/Midnight Rain.flac"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUri = null,
        contentUri = "content://media/external/audio/media/$id",
        albumId = 10L,
        folderPath = "/storage/emulated/0/$folder",
        folderName = folder,
        filePath = filePath,
        dateAdded = 1_700_000_000L
    )

    // ── Phase 5: Android 17 & Adaptive ──────────────────────────────────────

    @Test
    fun spatialAudioProjectsHeadRotationDeterministically() {
        val front = VirtualSoundNode(id = "vocals", label = "Vocals", baseAngleDeg = 0f, distance = 0.8f)
        val center = SpatialAudioEngine.projectNode(front, headYawDeg = 0f)
        assertEquals(0f, center.first, 0.01f)
        assertTrue(center.second < 0f)

        val turnedRight = SpatialAudioEngine.projectNode(front, headYawDeg = 90f)
        assertTrue(turnedRight.first < -0.5f)
    }

    @Test
    fun auracastGeneratesSpecCompliantQrAndNfcPayloads() {
        val qr = AuracastBroadcastManager.buildAuracastQrPayload("Monsoon Lounge", "12345678")
        assertTrue(qr.startsWith("BLUETOOTH:UUID:184F;"))
        assertTrue(qr.contains("HQ:1;"))
        assertTrue(qr.endsWith(";;"))
        val parsed = AuracastBroadcastManager.parseBauUri(qr)
        assertEquals("Monsoon Lounge", parsed?.broadcastName)
        assertEquals("12345678", parsed?.broadcastCode)

        val nfc = AuracastBroadcastManager.buildNfcJoinUri("Monsoon Lounge", "12345678")
        assertTrue(nfc.startsWith("musicgallery://auracast?name="))
        assertTrue(nfc.contains("code=12345678"))
    }

    @Test
    fun appFunctionsBridgeParsesDeepLinksAndNaturalRoutines() {
        val moodCmd = AppFunctionsBridge.parseDeepLink("musicgallery://action/mood?mood=LATE_NIGHT&ambience=FIREPLACE")
        assertEquals(
            AppFunctionCommand.PlayMoodWithAmbience(MusicMood.LATE_NIGHT, AmbientSoundMode.FIREPLACE),
            moodCmd
        )

        val sleepCmd = AppFunctionsBridge.parseDeepLink("musicgallery://action/sleep?songs=5")
        assertEquals(AppFunctionCommand.SetSleepSongs(5), sleepCmd)

        val natural = AppFunctionsBridge.parseNaturalRoutine("Play my late night mix with monsoon rain")
        assertEquals(
            AppFunctionCommand.PlayMoodWithAmbience(MusicMood.LATE_NIGHT, AmbientSoundMode.MONSOON_RAIN),
            natural
        )

        val auracast = AppFunctionsBridge.parseNaturalRoutine("Start silent disco broadcast now")
        assertTrue(auracast is AppFunctionCommand.StartAuracast)
    }

    // ── Phase 6: Tactile Sound Playground & .mgtheme Studio ─────────────────

    @Test
    fun spatialAmbientStageComputesStereoPanAndRadialFalloff() {
        val (centerL, centerR) = SpatialAmbientStageEngine.computeStereoGains(0f, 0f)
        assertEquals(centerL, centerR, 0.02f)
        assertTrue(centerL > 0.6f)

        val (leftL, leftR) = SpatialAmbientStageEngine.computeStereoGains(-0.9f, 0f)
        assertTrue(leftL > leftR * 2f)

        val (farL, farR) = SpatialAmbientStageEngine.computeStereoGains(0f, 1.0f)
        assertTrue(farL < centerL && farR < centerR)
    }

    @Test
    fun stemRemixHandlesSoloMuteLoopDurationAndWavExport() {
        StemRemixEngine.resetAll()
        StemRemixEngine.setStemGain(StemChannel.VOCALS, 0.9f)
        StemRemixEngine.toggleSolo(StemChannel.DRUMS)
        assertEquals(0f, StemRemixEngine.state.value.effectiveGain(StemChannel.VOCALS), 0.001f)
        assertTrue(StemRemixEngine.state.value.effectiveGain(StemChannel.DRUMS) > 0.5f)

        val loopMs = StemRemixEngine.computeLoopDurationMs(bpm = 120f, division = LoopRollDivision.HALF)
        assertEquals(250L, loopMs)

        val wav = StemRemixEngine.encodeWav16BitStereo(ShortArray(400) { (it * 17).toShort() }, sampleRate = 44_100)
        assertEquals('R'.code.toByte(), wav[0])
        assertEquals('I'.code.toByte(), wav[1])
        assertEquals('F'.code.toByte(), wav[2])
        assertEquals('F'.code.toByte(), wav[3])
        assertEquals(44 + 400 * 2, wav.size)
        StemRemixEngine.resetAll()
    }

    @Test
    fun mgThemeRoundTripsJsonAndShareCodes() {
        val theme = MgThemeEngine.BUILT_IN_THEMES.first().copy(
            id = "custom_glass",
            name = "Malabar Sunset",
            author = "Prathyush"
        )
        val json = MgThemeEngine.serializeJson(theme)
        val parsed = MgThemeEngine.parseJson(json)
        assertNotNull(parsed)
        assertEquals(theme.name, parsed?.name)
        assertEquals(theme.accentHex, parsed?.accentHex)

        val code = MgThemeEngine.toShareCode(theme)
        assertTrue(code.startsWith("mgtheme://v1/"))
        val decoded = MgThemeEngine.fromShareCode(code)
        assertEquals(theme.id, decoded?.id)
        assertEquals(theme.name, decoded?.name)
    }

    @Test
    fun localVideoCanvasResolvesTrackSidecarAndFolderFallback() {
        val tempDir = Files.createTempDirectory("mg_canvas_test").toFile()
        try {
            val audioFile = File(tempDir, "Midnight Rain.flac").apply { writeBytes(byteArrayOf(0)) }
            val sidecar = File(tempDir, "Midnight Rain.mp4").apply { writeBytes(byteArrayOf(0, 1, 2)) }
            val found = LocalVideoCanvasResolver.resolveSidecarVideoPath(audioFile.absolutePath)
            assertEquals(sidecar.absolutePath, found)

            sidecar.delete()
            val fallback = File(tempDir, "canvas.webm").apply { writeBytes(byteArrayOf(3, 4, 5)) }
            val folderHit = LocalVideoCanvasResolver.resolveSidecarVideoPath(audioFile.absolutePath)
            assertEquals(fallback.absolutePath, folderHit)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // ── Phase 7: Audiophile Craft, .m4b Audiobooks & Scrobbling ─────────────

    @Test
    fun audiophileDspComputesCalibrationEqConvolutionAndMidi() {
        val points = listOf(
            EarCalibrationPoint(freqHz = 250, leftThresholdDb = 6f, rightThresholdDb = 6f),
            EarCalibrationPoint(freqHz = 4000, leftThresholdDb = 22f, rightThresholdDb = 24f)
        )
        val eq = AudiophileDspEngine.computePersonalizedEq(points)
        assertTrue((eq.bandGainDb[4000] ?: 0f) > (eq.bandGainDb[250] ?: 0f))

        val ir = AudiophileDspEngine.generateBuiltInIrKernel(BuiltInIrProfile.WARM_TUBE_AMP, kernelSize = 32)
        val dry = FloatArray(64) { if (it == 4) 1f else 0f }
        val wet = AudiophileDspEngine.convolveMono(dry, ir, wetMix = 0.5f)
        assertEquals(dry.size, wet.size)
        assertTrue(wet[4] > 0.5f)
        assertTrue(wet[6] != 0f)

        val action = AudiophileDspEngine.parseMidiMessage(byteArrayOf(0xB0.toByte(), 16, 100))
        assertTrue(action is MidiAction.SetXyFilter)
    }

    @Test
    fun audiobookStudioDetectsM4bSmartRewindsAndSummarizes() {
        val shortSong = sampleTrack(id = 1, durationMs = 200_000L, folder = "Music")
        val book = sampleTrack(
            id = 2,
            title = "Dune Unabridged",
            durationMs = 7_200_000L,
            folder = "Audiobooks",
            filePath = "/storage/emulated/0/Audiobooks/Dune Unabridged.m4b"
        )
        val detected = AudiobookStudioEngine.discoverAudiobooks(listOf(shortSong, book))
        assertEquals(1, detected.size)
        assertEquals(2L, detected.first().track.id)

        val chapters = AudiobookStudioEngine.buildSmartChapters(book.durationMs)
        assertTrue(chapters.size >= 4)

        assertEquals(100_000L, AudiobookStudioEngine.computeSmartRewindPositionMs(100_000L, pauseDurationMs = 5_000L))
        assertEquals(97_000L, AudiobookStudioEngine.computeSmartRewindPositionMs(100_000L, pauseDurationMs = 10 * 60_000L))
        assertEquals(95_000L, AudiobookStudioEngine.computeSmartRewindPositionMs(100_000L, pauseDurationMs = 20 * 60_000L))
        assertEquals(92_000L, AudiobookStudioEngine.computeSmartRewindPositionMs(100_000L, pauseDurationMs = 3 * 3_600_000L))

        val recap = AudiobookStudioEngine.buildCatchMeUpRecap(
            book = detected.first(),
            currentPositionMs = 1_500_000L,
            highlights = emptyList()
        )
        assertTrue(recap.contains("Dune Unabridged"))
        assertTrue(recap.contains("%"))
    }

    @Test
    fun scrobbleQueueQualifiesPlaysAndBuildsListenBrainzJson() {
        ScrobbleQueueEngine.clearQueue()
        val t = sampleTrack(durationMs = 200_000L)
        assertFalse(ScrobbleQueueEngine.isQualifiedScrobble(t.durationMs, playedMs = 20_000L))
        assertTrue(ScrobbleQueueEngine.isQualifiedScrobble(t.durationMs, playedMs = 110_000L))

        assertTrue(ScrobbleQueueEngine.enqueueIfQualified(t, playedMs = 110_000L, nowEpochSec = 1_750_000_000L))
        assertEquals(1, ScrobbleQueueEngine.pendingCount())
        val payload = ScrobbleQueueEngine.buildListenBrainzPayload(ScrobbleQueueEngine.snapshotQueue())
        assertTrue(payload.contains("\"listen_type\":\"import\""))
        assertTrue(payload.contains("Midnight Rain"))
        assertTrue(payload.contains("Kochi Collective"))
        ScrobbleQueueEngine.clearQueue()
    }

    // ── Phase 8: Cross-Device LAN Sync, Handoff & Speaker Mesh ──────────────

    @Test
    fun lanMeshComputesNtpClockOffsetAndRoundTripsHandoffPacket() {
        val (offsetMs, rttMs) = LanSyncAndMeshEngine.computeClockSync(
            t1 = 1000L,
            t2 = 1160L,
            t3 = 1162L,
            t4 = 1022L
        )
        assertEquals(150L, offsetMs)
        assertEquals(20L, rttMs)

        val packet = HandoffPacket(
            deviceName = "Pixel 10",
            trackTitle = "Midnight Rain",
            artist = "Kochi Collective",
            positionMs = 45_000L,
            isPlaying = true,
            sentEpochMs = 1_750_000_000_000L
        )
        val json = LanSyncAndMeshEngine.serializeHandoffPacket(packet)
        val decoded = LanSyncAndMeshEngine.parseHandoffPacket(json)
        assertNotNull(decoded)
        assertEquals(packet.trackTitle, decoded?.trackTitle)
        assertEquals(packet.positionMs, decoded?.positionMs)
        assertNull(LanSyncAndMeshEngine.parseHandoffPacket("invalid json"))
    }
}
