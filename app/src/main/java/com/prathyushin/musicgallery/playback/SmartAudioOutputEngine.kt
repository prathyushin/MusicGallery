package com.prathyushin.musicgallery.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.HybridEndlessQueueEngine
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale

enum class AudioOutputCategory(
    val id: String,
    val label: String,
    val defaultEqPreset: String,
    val vibeHint: String
) {
    EARBUDS_HEADPHONES(
        id = "earbuds",
        label = "Earbuds / Headphones",
        defaultEqPreset = "Flat",
        vibeHint = "Immersive stereo"
    ),
    BLUETOOTH_SPEAKER(
        id = "bt_speaker",
        label = "Bluetooth Speaker",
        defaultEqPreset = "Bass Boost",
        vibeHint = "Room-filling energy"
    ),
    CAR_AUDIO(
        id = "car_audio",
        label = "Car Audio",
        defaultEqPreset = "Vocal",
        vibeHint = "Driving rhythm"
    ),
    WIRED_HEADPHONES(
        id = "wired",
        label = "Wired Headphones",
        defaultEqPreset = "Flat",
        vibeHint = "Pure studio detail"
    ),
    USB_DAC(
        id = "usb_dac",
        label = "USB DAC",
        defaultEqPreset = "Flat",
        vibeHint = "High-res lossless"
    ),
    PHONE_SPEAKER(
        id = "phone_speaker",
        label = "Phone Speaker",
        defaultEqPreset = "Vocal",
        vibeHint = "Clear everyday sound"
    );

    val isExternal: Boolean
        get() = this != PHONE_SPEAKER

    companion object {
        fun fromId(raw: String?): AudioOutputCategory? =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) }
    }
}

data class DetectedAudioOutput(
    val deviceKey: String,
    val displayName: String,
    val category: AudioOutputCategory,
    val isBluetooth: Boolean,
    val isUserTagged: Boolean = false
) {
    val vibeHint: String get() = category.vibeHint
}

data class DeviceAudioProfile(
    val customCategory: AudioOutputCategory? = null,
    val eqPresetName: String? = null,
    val bassBoostStrength: Int = 0,
    val autoResumeOnConnect: Boolean = false
)

/**
 * Smart Audio Output & Earphone Engine for MusicGallery.
 *
 * 1. 3-Layer Output Detection (Hardware Type + Bluetooth Name Intelligence + Local User Override)
 * 2. Per-Device Audio Memory (EQ Preset, Bass Boost, Auto-Resume on Connect stored locally)
 * 3. Live AudioDeviceCallback Flow for instant UI Output Pill & profile switching
 * 4. Output-Aware Vibe Scoring bonus for VibeLockedMasterConductor (Car, Speaker, Earbuds)
 */
object SmartAudioOutputEngine {

    private const val PREFS_NAME = "mg_smart_audio_output_profiles"
    private const val KEY_CAT_PREFIX = "cat_"
    private const val KEY_EQ_PREFIX = "eq_"
    private const val KEY_BASS_PREFIX = "bass_"
    private const val KEY_AUTORESUME_PREFIX = "resume_"

    private val carKeywords = listOf(
        "car", "auto", "hyundai", "kia", "suzuki", "maruti", "tata", "mahindra",
        "honda", "toyota", "ford", "bmw", "audi", "mercedes", "volkswagen", "skoda",
        "volvo", "nissan", "renault", "jeep", "handsfree", "hands-free", "carplay",
        "smartplay", "uconnect", "myford", "sync", "bt audio", "head unit", "infotainment"
    )

    private val speakerKeywords = listOf(
        "jbl", "marshall", "soundbar", "flip", "charge", "xtreme", "boombox",
        "partybox", "echo", "homepod", "sonos", "soundlink", "srs-", "megaboom",
        "wonderboom", "tribit", "soundcore", "stone", "speaker", "woofer",
        "subwoofer", "home theater", "bluetooth speaker", "bose home", "harman"
    )

    private val earbudKeywords = listOf(
        "airpods", "pods", "buds", "ear", "airdopes", "rockerz", "nirvana",
        "wh-", "wf-", "quietcomfort", "momentum", "headphone", "headset",
        "earphone", "neckband", "iem", "xm4", "xm5", "freebuds", "encobuds",
        "oneplus", "nothing ear", "pixel buds", "galaxy buds", "beats", "bose qc"
    )

    fun normalizeDeviceKey(prefix: String, rawName: String): String {
        val clean = rawName.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        return "$prefix:${clean.ifBlank { "default" }}"
    }

    /**
     * Pure classifier for Bluetooth / wired / USB / speaker device names (100% JVM unit-testable).
     */
    fun classifyBluetoothName(
        productName: String,
        isBleSpeaker: Boolean = false
    ): AudioOutputCategory {
        if (isBleSpeaker) return AudioOutputCategory.BLUETOOTH_SPEAKER
        val low = productName.trim().lowercase(Locale.ROOT)
        if (low.isNotEmpty()) {
            if (carKeywords.any { low.contains(it) }) return AudioOutputCategory.CAR_AUDIO
            if (speakerKeywords.any { low.contains(it) }) return AudioOutputCategory.BLUETOOTH_SPEAKER
            if (earbudKeywords.any { low.contains(it) }) return AudioOutputCategory.EARBUDS_HEADPHONES
        }
        return AudioOutputCategory.EARBUDS_HEADPHONES
    }

    fun getDeviceProfile(context: Context, deviceKey: String): DeviceAudioProfile {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return DeviceAudioProfile(
            customCategory = AudioOutputCategory.fromId(prefs.getString("$KEY_CAT_PREFIX$deviceKey", null)),
            eqPresetName = prefs.getString("$KEY_EQ_PREFIX$deviceKey", null)?.takeIf { it.isNotBlank() },
            bassBoostStrength = prefs.getInt("$KEY_BASS_PREFIX$deviceKey", 0).coerceIn(0, 1000),
            autoResumeOnConnect = prefs.getBoolean("$KEY_AUTORESUME_PREFIX$deviceKey", false)
        )
    }

    fun saveDeviceProfile(context: Context, deviceKey: String, profile: DeviceAudioProfile) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (profile.customCategory != null) putString("$KEY_CAT_PREFIX$deviceKey", profile.customCategory.id)
            else remove("$KEY_CAT_PREFIX$deviceKey")
            if (!profile.eqPresetName.isNullOrBlank()) putString("$KEY_EQ_PREFIX$deviceKey", profile.eqPresetName)
            else remove("$KEY_EQ_PREFIX$deviceKey")
            putInt("$KEY_BASS_PREFIX$deviceKey", profile.bassBoostStrength.coerceIn(0, 1000))
            putBoolean("$KEY_AUTORESUME_PREFIX$deviceKey", profile.autoResumeOnConnect)
        }.apply()
    }

    /**
     * Resolves the currently active audio output device with 3-layer classification.
     */
    fun detectCurrentOutput(context: Context): DetectedAudioOutput {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DetectedAudioOutput(
                deviceKey = "speaker:builtin",
                displayName = "Phone Speaker",
                category = AudioOutputCategory.PHONE_SPEAKER,
                isBluetooth = false
            )

        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

        // Priority order: USB DAC -> BLE / Bluetooth A2DP -> Wired Headphones -> Phone Speaker
        val usb = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usb != null) {
            val rawName = usb.productName?.toString()?.trim().orEmpty().ifBlank { "USB DAC" }
            val key = normalizeDeviceKey("usb", rawName)
            val saved = getDeviceProfile(context, key)
            return DetectedAudioOutput(
                deviceKey = key,
                displayName = rawName,
                category = saved.customCategory ?: AudioOutputCategory.USB_DAC,
                isBluetooth = false,
                isUserTagged = saved.customCategory != null
            )
        }

        val bleSpeakerType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) AudioDeviceInfo.TYPE_BLE_SPEAKER else -1
        val bleHeadsetType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) AudioDeviceInfo.TYPE_BLE_HEADSET else -1
        val bt = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (bleHeadsetType != -1 && it.type == bleHeadsetType) ||
                (bleSpeakerType != -1 && it.type == bleSpeakerType)
        }
        if (bt != null) {
            val rawName = bt.productName?.toString()?.trim().orEmpty().ifBlank { "Bluetooth Audio" }
            val key = normalizeDeviceKey("bt", rawName)
            val saved = getDeviceProfile(context, key)
            val inferred = classifyBluetoothName(
                productName = rawName,
                isBleSpeaker = bleSpeakerType != -1 && bt.type == bleSpeakerType
            )
            return DetectedAudioOutput(
                deviceKey = key,
                displayName = rawName,
                category = saved.customCategory ?: inferred,
                isBluetooth = true,
                isUserTagged = saved.customCategory != null
            )
        }

        val wired = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (wired != null) {
            val rawName = wired.productName?.toString()?.trim().orEmpty().ifBlank { "Wired Headphones" }
            val key = normalizeDeviceKey("wired", rawName)
            val saved = getDeviceProfile(context, key)
            return DetectedAudioOutput(
                deviceKey = key,
                displayName = if (rawName.equals(Build.MODEL, ignoreCase = true)) "Wired Headphones" else rawName,
                category = saved.customCategory ?: AudioOutputCategory.WIRED_HEADPHONES,
                isBluetooth = false,
                isUserTagged = saved.customCategory != null
            )
        }

        val speakerKey = "speaker:builtin"
        val saved = getDeviceProfile(context, speakerKey)
        return DetectedAudioOutput(
            deviceKey = speakerKey,
            displayName = "Phone Speaker",
            category = saved.customCategory ?: AudioOutputCategory.PHONE_SPEAKER,
            isBluetooth = false,
            isUserTagged = saved.customCategory != null
        )
    }

    /**
     * Reactive Flow emitting the active audio output whenever headphones, earbuds,
     * Bluetooth speakers, car stereos, or USB DACs connect or disconnect.
     */
    fun observeActiveOutput(context: Context): Flow<DetectedAudioOutput> = callbackFlow {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        trySend(detectCurrentOutput(appCtx))
        if (am == null) {
            close()
            return@callbackFlow
        }
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                trySend(detectCurrentOutput(appCtx))
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                trySend(detectCurrentOutput(appCtx))
            }
        }
        am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        awaitClose {
            runCatching { am.unregisterAudioDeviceCallback(callback) }
        }
    }

    /**
     * Gentle output-aware vibe boost for VibeLockedMasterConductor (Feature 5).
     * Never overrides the Hard Anti-Whiplash Gate — only nudges ranking among already vibe-safe tracks.
     */
    fun outputVibeAffinityBoost(track: Track, category: AudioOutputCategory): Double {
        val vibe = HybridEndlessQueueEngine.classifyTrackVibe(track)
        return when (category) {
            AudioOutputCategory.CAR_AUDIO -> {
                // Driving favors steady rhythmic energy (0.52..0.84) and clear tempo
                if (vibe.energy in 0.50..0.85) 0.08 else 0.0
            }
            AudioOutputCategory.BLUETOOTH_SPEAKER -> {
                // Speakers shine with energetic, open, upbeat tracks
                if (vibe.energy >= 0.58) 0.08 else 0.0
            }
            AudioOutputCategory.EARBUDS_HEADPHONES,
            AudioOutputCategory.WIRED_HEADPHONES,
            AudioOutputCategory.USB_DAC -> {
                // Headphones shine with immersive/acoustic/detailed stereo tracks
                if (vibe.energy in 0.28..0.72) 0.05 else 0.0
            }
            AudioOutputCategory.PHONE_SPEAKER -> 0.0
        }
    }
}
