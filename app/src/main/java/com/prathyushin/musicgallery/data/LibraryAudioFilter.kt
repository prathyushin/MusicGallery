package com.prathyushin.musicgallery.data

/**
 * Unified audio hygiene filter for both offline local storage and online streaming catalogs.
 *
 * Rules:
 * - Minimum track duration is strictly 15 seconds (15,000 ms) everywhere.
 *   (Unbounded live radio streams with durationMs == 0L remain allowed in online playback.)
 * - Automatically excludes social media & messaging voice notes, call recordings,
 *   voice recorders, and system notification/ringtone/alarm folders from the local library.
 */
object LibraryAudioFilter {

    const val MIN_TRACK_DURATION_MS: Long = 15_000L

    private val EXCLUDED_PATH_TOKENS = listOf(
        // WhatsApp & WhatsApp Business
        "whatsapp audio",
        "whatsapp voice notes",
        "whatsapp documents",
        "com.whatsapp",
        "com.whatsapp.w4b",
        // Telegram
        "telegram audio",
        "telegram voice",
        "telegram documents",
        "org.telegram",
        // Other social & messaging apps
        "instagram",
        "com.instagram",
        "messenger",
        "com.facebook.orca",
        "facebook",
        "signal",
        "org.thoughtcrime.securesms",
        "viber",
        "snapchat",
        "com.snapchat",
        "discord",
        "com.discord",
        "wechat",
        "micromsg",
        "line_audio",
        "jp.naver.line",
        // Call recordings & voice memo recorders
        "call recordings",
        "call_recordings",
        "call_rec",
        "callrec",
        "recordings/call",
        "voice recorder",
        "voice_recorder",
        "voicerecorder",
        "sound_recorder",
        "soundrecorder",
        "miui/sound_recorder",
        "record/call",
        // System UI tones
        "/ringtones",
        "/alarms",
        "/notifications"
    )

    private val EXCLUDED_FOLDER_NAMES = setOf(
        "whatsapp audio",
        "whatsapp voice notes",
        "whatsapp documents",
        "telegram audio",
        "telegram voice",
        "voice notes",
        "voice messages",
        "call recordings",
        "call_rec",
        "voice recorder",
        "sound_recorder",
        "soundrecorder",
        "ringtones",
        "alarms",
        "notifications"
    )

    fun isExcludedSocialOrVoiceFolder(folderPath: String, filePath: String = ""): Boolean {
        val normalizedFolder = folderPath.replace('\\', '/').trim().lowercase()
        val normalizedFile = filePath.replace('\\', '/').trim().lowercase()
        val folderName = normalizedFolder.substringAfterLast('/').trim()

        if (folderName in EXCLUDED_FOLDER_NAMES) return true

        val combined = if (normalizedFile.isNotBlank()) "$normalizedFolder|$normalizedFile" else normalizedFolder
        if (combined.isBlank()) return false

        // Match full path tokens or folder boundary tokens
        for (token in EXCLUDED_PATH_TOKENS) {
            if (combined.contains(token)) return true
        }
        // Catch standalone "/ringtones", "/alarms", "/notifications" at start of relative path
        if (normalizedFolder == "ringtones" || normalizedFolder.startsWith("ringtones/")) return true
        if (normalizedFolder == "alarms" || normalizedFolder.startsWith("alarms/")) return true
        if (normalizedFolder == "notifications" || normalizedFolder.startsWith("notifications/")) return true
        return false
    }

    /**
     * Offline local files must be at least 15 seconds long and not inside social/voice/system folders.
     */
    fun isValidOfflineTrack(durationMs: Long, folderPath: String, filePath: String = ""): Boolean {
        if (durationMs < MIN_TRACK_DURATION_MS) return false
        if (isExcludedSocialOrVoiceFolder(folderPath, filePath)) return false
        return true
    }

    /**
     * Online tracks with a known duration must be at least 15 seconds long.
     * Unbounded live radio streams report durationMs == 0L and are permitted.
     */
    fun isValidOnlineTrack(durationMs: Long): Boolean {
        return durationMs == 0L || durationMs >= MIN_TRACK_DURATION_MS
    }

    fun isStreamTrack(trackId: Long, contentUri: String?): Boolean {
        if (trackId < 0L) return true
        val uri = contentUri?.trim()?.lowercase().orEmpty()
        return uri.startsWith("http://") || uri.startsWith("https://")
    }
}
