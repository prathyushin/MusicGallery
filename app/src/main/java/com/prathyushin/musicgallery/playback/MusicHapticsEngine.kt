package com.prathyushin.musicgallery.playback

import android.content.Context
import android.media.audiofx.HapticGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Native Android 12+ (API 31+) audio-coupled Music Haptics engine backed by
 * [android.media.audiofx.HapticGenerator], plus Android 16 (API 36+) PWLE
 * [VibrationEffect.BasicEnvelopeBuilder] perceptual beat pulses with automatic
 * fallback for earlier Android versions.
 */
class MusicHapticsEngine {
    private var generator: HapticGenerator? = null
    private var attachedSessionId: Int = 0
    private var enabled: Boolean = false

    fun attachToAudioSession(audioSessionId: Int, enableNow: Boolean = enabled) {
        enabled = enableNow
        if (audioSessionId == 0 || !isHardwareSupported()) return
        if (attachedSessionId == audioSessionId && generator != null) {
            applyEnabled(enableNow)
            return
        }
        release()
        attachedSessionId = audioSessionId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                generator = HapticGenerator.create(audioSessionId)?.apply {
                    setEnabled(enableNow)
                }
            }
        }
    }

    fun setEnabled(enable: Boolean) {
        enabled = enable
        applyEnabled(enable)
    }

    /**
     * Emits a hardware-agnostic perceptual beat pulse using Android 16's PWLE
     * `VibrationEffect.BasicEnvelopeBuilder` on API 36+, falling back cleanly
     * to a crisp `createOneShot` pulse on API 28–35.
     */
    fun pulseBeatEnvelope(context: Context, intensity: Float, sharpness: Float = 0.45f) {
        if (!enabled) return
        val amp = intensity.coerceIn(0.08f, 1.0f)
        val sharp = sharpness.coerceIn(0.0f, 1.0f)
        val vibrator = resolveVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        val effect: VibrationEffect = if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                Api36BeatEnvelopeBridge.buildOrNull(vibrator, amp, sharp)
            }.getOrNull() ?: VibrationEffect.createOneShot(32L, (amp * 255f).toInt().coerceIn(24, 255))
        } else {
            VibrationEffect.createOneShot(32L, (amp * 255f).toInt().coerceIn(24, 255))
        }
        runCatching { vibrator.vibrate(effect) }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun applyEnabled(enable: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                generator?.enabled = enable
            }
        }
    }

    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { generator?.release() }
        }
        generator = null
        attachedSessionId = 0
    }

    companion object {
        fun isHardwareSupported(): Boolean {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { HapticGenerator.isAvailable() }.getOrDefault(false)
        }

        fun isPwleSupported(): Boolean = Build.VERSION.SDK_INT >= 36
    }
}


@androidx.annotation.RequiresApi(36)
private object Api36BeatEnvelopeBridge {
    fun buildOrNull(vibrator: Vibrator, amp: Float, sharp: Float): VibrationEffect? {
        if (!vibrator.areEnvelopeEffectsSupported()) return null
        return VibrationEffect.BasicEnvelopeBuilder()
            .setInitialSharpness(sharp)
            .addControlPoint(amp, sharp, 28L)
            .addControlPoint(0.0f, (sharp * 0.4f).coerceIn(0f, 1f), 44L)
            .build()
    }
}
