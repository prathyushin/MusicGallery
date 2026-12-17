package com.prathyushin.musicgallery.playback

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class AutoEqFilterType { PK, LSC, HSC }

data class AutoEqBand(
    val enabled: Boolean,
    val type: AutoEqFilterType,
    val freqHz: Float,
    val gainDb: Float,
    val q: Float
)

data class AutoEqProfile(
    val id: String,
    val name: String,
    val source: String,
    val preampDb: Float,
    val bands: List<AutoEqBand>
)

data class AutoEqCatalogEntry(
    val id: String,
    val name: String,
    val source: String,
    val category: String,
    val remotePath: String?,
    val builtInParametricText: String
)

/**
 * MIT-licensed AutoEq Parametric EQ parser, on-demand profile loader, biquad 5-band projector,
 * and per-audio-route auto-switcher for Music Gallery.
 */
object AutoEqEngine {
    private const val PREFS_NAME = "music_gallery_autoeq"
    private const val KEY_ROUTE_PREFIX = "route_profile_"
    private const val MAX_PROFILE_BYTES = 256 * 1024
    private const val AUTOEQ_RAW_BASE =
        "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/"

    val BUILT_IN_CATALOG: List<AutoEqCatalogEntry> = listOf(
        AutoEqCatalogEntry(
            id = "flat_reference",
            name = "Flat Reference (Bypass)",
            source = "Music Gallery",
            category = "Reference",
            remotePath = null,
            builtInParametricText = "Preamp: 0.0 dB"
        ),
        AutoEqCatalogEntry(
            id = "sennheiser_hd600",
            name = "Sennheiser HD 600",
            source = "oratory1990",
            category = "Open-Back",
            remotePath = "oratory1990/over-ear/Sennheiser%20HD%20600/Sennheiser%20HD%20600%20ParametricEQ.txt",
            builtInParametricText = """
                Preamp: -6.2 dB
                Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.71
                Filter 2: ON PK Fc 220 Hz Gain -1.8 dB Q 1.10
                Filter 3: ON PK Fc 3200 Hz Gain -2.2 dB Q 2.40
                Filter 4: ON PK Fc 5800 Hz Gain 1.6 dB Q 3.00
                Filter 5: ON HSC Fc 10000 Hz Gain 2.0 dB Q 0.71
            """.trimIndent()
        ),
        AutoEqCatalogEntry(
            id = "sony_wh1000xm5",
            name = "Sony WH-1000XM5",
            source = "oratory1990",
            category = "ANC Over-Ear",
            remotePath = "oratory1990/over-ear/Sony%20WH-1000XM5/Sony%20WH-1000XM5%20ParametricEQ.txt",
            builtInParametricText = """
                Preamp: -4.8 dB
                Filter 1: ON LSC Fc 105 Hz Gain -3.5 dB Q 0.71
                Filter 2: ON PK Fc 240 Hz Gain -4.2 dB Q 0.95
                Filter 3: ON PK Fc 1150 Hz Gain 2.1 dB Q 1.60
                Filter 4: ON PK Fc 3400 Hz Gain 4.6 dB Q 2.00
                Filter 5: ON HSC Fc 10000 Hz Gain 2.4 dB Q 0.71
            """.trimIndent()
        ),
        AutoEqCatalogEntry(
            id = "moondrop_chu2",
            name = "Moondrop Chu II",
            source = "crinacle",
            category = "IEM",
            remotePath = "crinacle/711%20in-ear/Moondrop%20Chu%202/Moondrop%20Chu%202%20ParametricEQ.txt",
            builtInParametricText = """
                Preamp: -3.2 dB
                Filter 1: ON LSC Fc 105 Hz Gain 1.8 dB Q 0.71
                Filter 2: ON PK Fc 310 Hz Gain -1.1 dB Q 1.40
                Filter 3: ON PK Fc 2800 Hz Gain 1.5 dB Q 2.10
                Filter 4: ON PK Fc 5400 Hz Gain -2.4 dB Q 3.20
                Filter 5: ON HSC Fc 11000 Hz Gain 1.4 dB Q 0.71
            """.trimIndent()
        ),
        AutoEqCatalogEntry(
            id = "ath_m50x",
            name = "Audio-Technica ATH-M50x",
            source = "oratory1990",
            category = "Studio Monitor",
            remotePath = "oratory1990/over-ear/Audio-Technica%20ATH-M50x/Audio-Technica%20ATH-M50x%20ParametricEQ.txt",
            builtInParametricText = """
                Preamp: -5.4 dB
                Filter 1: ON LSC Fc 105 Hz Gain -2.1 dB Q 0.71
                Filter 2: ON PK Fc 190 Hz Gain -3.0 dB Q 1.20
                Filter 3: ON PK Fc 1600 Hz Gain 2.6 dB Q 1.80
                Filter 4: ON PK Fc 4300 Hz Gain -3.4 dB Q 2.80
                Filter 5: ON HSC Fc 10000 Hz Gain 1.8 dB Q 0.71
            """.trimIndent()
        ),
        AutoEqCatalogEntry(
            id = "truthear_hexa",
            name = "Truthear HEXA",
            source = "crinacle",
            category = "IEM",
            remotePath = "crinacle/711%20in-ear/Truthear%20HEXA/Truthear%20HEXA%20ParametricEQ.txt",
            builtInParametricText = """
                Preamp: -4.1 dB
                Filter 1: ON LSC Fc 105 Hz Gain 3.6 dB Q 0.71
                Filter 2: ON PK Fc 650 Hz Gain -0.9 dB Q 1.50
                Filter 3: ON PK Fc 3100 Hz Gain -1.4 dB Q 2.40
                Filter 4: ON PK Fc 7500 Hz Gain -1.8 dB Q 3.80
                Filter 5: ON HSC Fc 12000 Hz Gain 1.2 dB Q 0.71
            """.trimIndent()
        )
    )

    private val PREAMP_REGEX = Regex("""Preamp:\s*(-?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
    private val FILTER_REGEX = Regex(
        """Filter\s+\d+:\s+(ON|OFF)\s+(PK|LSC|HSC)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB\s+Q\s+(\d+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE
    )

    /** Parses standard AutoEq `ParametricEQ.txt` text into a structured [AutoEqProfile]. */
    fun parseParametricEq(
        rawText: String,
        id: String = "custom",
        name: String = "Custom AutoEq",
        source: String = "AutoEq"
    ): AutoEqProfile {
        val preamp = PREAMP_REGEX.find(rawText)?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: 0f
        val bands = mutableListOf<AutoEqBand>()
        rawText.lineSequence().forEach { line ->
            val match = FILTER_REGEX.find(line.trim()) ?: return@forEach
            val enabled = match.groupValues[1].equals("ON", ignoreCase = true)
            val type = runCatching { AutoEqFilterType.valueOf(match.groupValues[2].uppercase()) }
                .getOrDefault(AutoEqFilterType.PK)
            val fc = match.groupValues[3].toFloatOrNull()?.coerceIn(20f, 20000f) ?: return@forEach
            val gain = match.groupValues[4].toFloatOrNull()?.coerceIn(-18f, 18f) ?: return@forEach
            val q = match.groupValues[5].toFloatOrNull()?.coerceIn(0.1f, 20f) ?: 1.0f
            bands += AutoEqBand(enabled, type, fc, gain, q)
        }
        return AutoEqProfile(
            id = id,
            name = name,
            source = source,
            preampDb = preamp.coerceIn(-18f, 6f),
            bands = bands
        )
    }

    /** Evaluates the combined magnitude response (in dB) of an [AutoEqProfile] at [freqHz]. */
    fun evaluateGainDbAt(profile: AutoEqProfile, freqHz: Float, sampleRate: Float = 48000f): Float {
        var totalDb = profile.preampDb * 0.35f // gentle headroom offset for Android EQ range
        val w0Eval = 2.0 * PI * freqHz.coerceIn(20f, sampleRate * 0.45f) / sampleRate
        val cosW = cos(w0Eval)
        val cos2W = cos(2.0 * w0Eval)
        val sinW = sin(w0Eval)
        val sin2W = sin(2.0 * w0Eval)

        for (band in profile.bands) {
            if (!band.enabled || band.gainDb == 0f) continue
            val w0 = 2.0 * PI * band.freqHz.coerceIn(20f, sampleRate * 0.45f) / sampleRate
            val a = 10.0.pow(band.gainDb / 40.0)
            val alpha = sin(w0) / (2.0 * band.q.coerceAtLeast(0.1f))
            val c0 = cos(w0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val b0: Double
            val b1: Double
            val b2: Double
            val a0: Double
            val a1: Double
            val a2: Double

            when (band.type) {
                AutoEqFilterType.PK -> {
                    b0 = 1.0 + alpha * a
                    b1 = -2.0 * c0
                    b2 = 1.0 - alpha * a
                    a0 = 1.0 + alpha / a
                    a1 = -2.0 * c0
                    a2 = 1.0 - alpha / a
                }
                AutoEqFilterType.LSC -> {
                    b0 = a * ((a + 1.0) - (a - 1.0) * c0 + twoSqrtAAlpha)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * c0)
                    b2 = a * ((a + 1.0) - (a - 1.0) * c0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) + (a - 1.0) * c0 + twoSqrtAAlpha
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * c0)
                    a2 = (a + 1.0) + (a - 1.0) * c0 - twoSqrtAAlpha
                }
                AutoEqFilterType.HSC -> {
                    b0 = a * ((a + 1.0) + (a - 1.0) * c0 + twoSqrtAAlpha)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * c0)
                    b2 = a * ((a + 1.0) + (a - 1.0) * c0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) - (a - 1.0) * c0 + twoSqrtAAlpha
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * c0)
                    a2 = (a + 1.0) - (a - 1.0) * c0 - twoSqrtAAlpha
                }
            }

            val numRe = b0 + b1 * cosW + b2 * cos2W
            val numIm = -(b1 * sinW + b2 * sin2W)
            val denRe = a0 + a1 * cosW + a2 * cos2W
            val denIm = -(a1 * sinW + a2 * sin2W)
            val magSq = ((numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-12))
            totalDb += (10.0 * log10(magSq.coerceAtLeast(1e-12))).toFloat()
        }
        return totalDb.coerceIn(-12f, 12f)
    }

    /**
     * Projects an arbitrary parametric AutoEq profile onto Android's hardware EQ bands
     * (in millibels, clamped to `[minMb, maxMb]`).
     */
    fun projectToHardwareBandsMb(
        profile: AutoEqProfile,
        centerFreqsHz: List<Int>,
        minMb: Int = -1500,
        maxMb: Int = 1500
    ): List<Int> {
        return centerFreqsHz.map { hz ->
            val db = evaluateGainDbAt(profile, hz.toFloat())
            (db * 100f).toInt().coerceIn(minMb, maxMb)
        }
    }

    /** Fetches an official AutoEq ParametricEQ.txt file on demand (bounded & HTTPS-only). */
    suspend fun fetchRemoteProfile(entry: AutoEqCatalogEntry): AutoEqProfile = withContext(Dispatchers.IO) {
        val remote = entry.remotePath
        if (remote.isNullOrBlank()) {
            return@withContext parseParametricEq(entry.builtInParametricText, entry.id, entry.name, entry.source)
        }
        val fetched = runCatching {
            val conn = (URL(AUTOEQ_RAW_BASE + remote).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "MusicGallery-Android/7.1")
            }
            try {
                if (conn.responseCode == 200) {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    if (bytes.size <= MAX_PROFILE_BYTES) String(bytes, Charsets.UTF_8) else null
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        val text = fetched?.takeIf { it.contains("Filter", ignoreCase = true) } ?: entry.builtInParametricText
        parseParametricEq(text, entry.id, entry.name, entry.source)
    }

    /** Identifies the active output audio route (Bluetooth device, USB DAC, Wired, Speaker). */
    fun activeRouteKey(context: Context): Pair<String, String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "speaker" to "Phone Speaker"
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val priorityTypes = listOf(
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET
        )
        for (type in priorityTypes) {
            val dev = outputs.firstOrNull { it.type == type } ?: continue
            val name = dev.productName?.toString()?.trim().orEmpty().ifBlank { routeLabelForType(type) }
            val key = "${type}_${name.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
            return key to name
        }
        return "speaker" to "Phone Speaker"
    }

    private fun routeLabelForType(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB DAC"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Audio"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headphones"
        else -> "Phone Speaker"
    }

    fun bindProfileToRoute(context: Context, routeKey: String, profileId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROUTE_PREFIX + routeKey, profileId)
            .apply()
    }

    fun getBoundProfileId(context: Context, routeKey: String): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ROUTE_PREFIX + routeKey, null)
    }
}
