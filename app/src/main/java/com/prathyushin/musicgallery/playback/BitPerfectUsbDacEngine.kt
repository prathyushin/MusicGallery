package com.prathyushin.musicgallery.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BitPerfectDacState(
    val isApiSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
    val usbDacConnected: Boolean = false,
    val activeDeviceName: String = "No USB DAC detected",
    val hardwareSupportsBitPerfect: Boolean = false,
    val bitPerfectEnabled: Boolean = false,
    val activeSampleRateHz: Int = 0,
    val statusMessage: String = "Connect a USB-C DAC to enable bit-perfect output"
)

/**
 * Android 14+ (API 34+) Bit-Perfect USB DAC output controller using
 * [AudioManager.setPreferredMixerAttributes] with [AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT].
 * Cleanly bypasses Android's system resampler on supported OEM HALs and pairs with
 * Audiophile Bypass mode to pause software EQ/DSP.
 */
class BitPerfectUsbDacEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val mediaAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val _state = MutableStateFlow(inspectUsbDac(requestedEnabled = false))
    val state: StateFlow<BitPerfectDacState> = _state.asStateFlow()

    fun refresh(): BitPerfectDacState {
        val next = inspectUsbDac(requestedEnabled = _state.value.bitPerfectEnabled)
        _state.value = next
        return next
    }

    /**
     * Enables or disables Android 14+ `MIXER_BEHAVIOR_BIT_PERFECT` for the attached USB DAC.
     * Returns the updated [BitPerfectDacState].
     */
    fun setBitPerfectEnabled(enabled: Boolean): BitPerfectDacState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val unsupported = BitPerfectDacState(
                isApiSupported = false,
                bitPerfectEnabled = false,
                statusMessage = "Bit-perfect USB mixer requires Android 14+"
            )
            _state.value = unsupported
            return unsupported
        }

        val am = audioManager ?: return _state.value
        val usbDevice = findConnectedUsbDac(am)
        if (usbDevice == null) {
            val noDac = BitPerfectDacState(
                isApiSupported = true,
                usbDacConnected = false,
                bitPerfectEnabled = false,
                statusMessage = "Connect a USB-C DAC to enable bit-perfect output"
            )
            _state.value = noDac
            return noDac
        }

        val deviceName = usbDevice.productName?.toString()?.trim().orEmpty().ifBlank { "USB Audio DAC" }

        if (!enabled) {
            runCatching { am.clearPreferredMixerAttributes(mediaAudioAttributes, usbDevice) }
            val disabled = inspectUsbDac(requestedEnabled = false)
            _state.value = disabled
            return disabled
        }

        val supportedAttrs = runCatching { am.getSupportedMixerAttributes(usbDevice) }.getOrDefault(emptyList())
        val bitPerfectAttr = supportedAttrs
            .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            .maxByOrNull { it.format.sampleRate }

        if (bitPerfectAttr == null) {
            val halMissing = BitPerfectDacState(
                isApiSupported = true,
                usbDacConnected = true,
                activeDeviceName = deviceName,
                hardwareSupportsBitPerfect = false,
                bitPerfectEnabled = false,
                statusMessage = "$deviceName connected — device HAL does not expose bit-perfect mixer"
            )
            _state.value = halMissing
            return halMissing
        }

        val applied = runCatching {
            am.setPreferredMixerAttributes(mediaAudioAttributes, usbDevice, bitPerfectAttr)
        }.getOrDefault(false)

        val next = BitPerfectDacState(
            isApiSupported = true,
            usbDacConnected = true,
            activeDeviceName = deviceName,
            hardwareSupportsBitPerfect = true,
            bitPerfectEnabled = applied,
            activeSampleRateHz = if (applied) bitPerfectAttr.format.sampleRate else 0,
            statusMessage = if (applied) {
                "Bit-perfect active on $deviceName (${bitPerfectAttr.format.sampleRate / 1000} kHz) · Software EQ bypassed"
            } else {
                "Could not acquire bit-perfect mixer on $deviceName"
            }
        )
        _state.value = next
        return next
    }

    private fun inspectUsbDac(requestedEnabled: Boolean): BitPerfectDacState {
        val apiOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        val am = audioManager ?: return BitPerfectDacState(isApiSupported = apiOk)
        val usbDevice = findConnectedUsbDac(am) ?: return BitPerfectDacState(
            isApiSupported = apiOk,
            usbDacConnected = false,
            statusMessage = if (apiOk) {
                "Connect a USB-C DAC to enable bit-perfect output"
            } else {
                "Bit-perfect USB mixer requires Android 14+"
            }
        )
        val name = usbDevice.productName?.toString()?.trim().orEmpty().ifBlank { "USB Audio DAC" }
        var halSupports = false
        var sampleRate = 0
        if (apiOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val attrs = runCatching { am.getSupportedMixerAttributes(usbDevice) }.getOrDefault(emptyList())
            val best = attrs
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
                .maxByOrNull { it.format.sampleRate }
            if (best != null) {
                halSupports = true
                sampleRate = best.format.sampleRate
            }
        }
        return BitPerfectDacState(
            isApiSupported = apiOk,
            usbDacConnected = true,
            activeDeviceName = name,
            hardwareSupportsBitPerfect = halSupports,
            bitPerfectEnabled = requestedEnabled && halSupports,
            activeSampleRateHz = if (requestedEnabled && halSupports) sampleRate else 0,
            statusMessage = when {
                !apiOk -> "$name connected (Android 14+ required for bit-perfect bypass)"
                halSupports && requestedEnabled -> "Bit-perfect active on $name (${sampleRate / 1000} kHz)"
                halSupports -> "$name ready for bit-perfect USB bypass"
                else -> "$name connected (standard Android mixer)"
            }
        )
    }

    private fun findConnectedUsbDac(am: AudioManager): AudioDeviceInfo? {
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }
}
