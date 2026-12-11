package com.prathyushin.musicgallery.playback

import android.media.audiofx.HapticGenerator
import android.os.Build

/**
 * Native Android 12+ (API 31+) audio-coupled Music Haptics engine backed by
 * [android.media.audiofx.HapticGenerator], attached directly to ExoPlayer's audioSessionId.
 * Safely checks hardware actuator availability before enabling.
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
    }
}
