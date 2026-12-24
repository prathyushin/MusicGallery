package com.prathyushin.musicgallery.playback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Restrained, API-tiered tactile micro-interaction controller honoring Android's
 * `HAPTIC_FEEDBACK_ENABLED` system setting:
 * - Routine transport & queue confirmations: `View.performHapticFeedback(CONFIRM / REJECT)`
 * - Scrubbing & Radio Tuner detents: `PRIMITIVE_LOW_TICK` at low amplitude on Android 11+
 * - Peak celebratory moments (Like / Save, Vibe Lock, Recap reveals):
 *   - Android 16 (API 36+): `VibrationEffect.BasicEnvelopeBuilder` rising envelope + sharp click
 *   - Android 11–15 (API 30–35): `PRIMITIVE_QUICK_RISE` -> 55 ms pause -> `PRIMITIVE_CLICK`
 *     (checks primitive support first; falls back to silence rather than legacy buzz)
 */
object MusicHapticsController {

    private const val CELEBRATION_PAUSE_MS = 55

    fun isSystemHapticsEnabled(context: Context): Boolean {
        return runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        }.getOrDefault(true)
    }

    fun confirmAction(view: View) {
        if (!isSystemHapticsEnabled(view.context)) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        runCatching { view.performHapticFeedback(constant) }
    }

    fun rejectAction(view: View) {
        if (!isSystemHapticsEnabled(view.context)) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        runCatching { view.performHapticFeedback(constant) }
    }

    /**
     * Low-amplitude detent tick for waveform scrubbing across beat/chorus markers and Radio Tuner steps.
     */
    fun scrubDetent(context: Context, amplitudeScale: Float = 0.35f) {
        if (!isSystemHapticsEnabled(context)) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val vibrator = resolveVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        runCatching {
            val supported = vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK
            )
            if (!supported) return
            val effect = VibrationEffect.startComposition()
                .addPrimitive(
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                    amplitudeScale.coerceIn(0.15f, 0.7f)
                )
                .compose()
            vibrator.vibrate(effect)
        }
    }

    /**
     * Peak celebratory tactile signature for Like / Save, Vibe Lock, and Recap milestone reveals.
     * Falls back to silence if device lacks rich primitives (never emits a harsh legacy buzz).
     */
    fun celebratePeakMoment(context: Context) {
        if (!isSystemHapticsEnabled(context)) return
        val vibrator = resolveVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= 36) {
            val pwlePlayed = runCatching {
                Api36EnvelopeHaptics.playCelebration(vibrator, CELEBRATION_PAUSE_MS.toLong())
            }.getOrDefault(false)
            if (pwlePlayed) return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val hasRiseAndClick = vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                )
                if (!hasRiseAndClick) return
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.65f)
                    .addPrimitive(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        0.90f,
                        CELEBRATION_PAUSE_MS
                    )
                    .compose()
                vibrator.vibrate(effect)
            }
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}


@androidx.annotation.RequiresApi(36)
private object Api36EnvelopeHaptics {
    fun playCelebration(vibrator: Vibrator, pauseMs: Long): Boolean {
        if (!vibrator.areEnvelopeEffectsSupported()) return false
        val envelope = VibrationEffect.BasicEnvelopeBuilder()
            .setInitialSharpness(0.25f)
            .addControlPoint(0.55f, 0.50f, 38L)
            .addControlPoint(0.0f, 0.20f, pauseMs)
            .addControlPoint(0.95f, 0.90f, 22L)
            .addControlPoint(0.0f, 0.35f, 26L)
            .build()
        vibrator.vibrate(envelope)
        return true
    }
}
