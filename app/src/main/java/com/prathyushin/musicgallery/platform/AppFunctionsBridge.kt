package com.prathyushin.musicgallery.platform

import java.net.URLDecoder
import com.prathyushin.musicgallery.playback.AmbientSoundMode
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.radio.MusicMood

sealed interface AppFunctionCommand {
    data class PlayMoodWithAmbience(
        val mood: MusicMood,
        val ambience: AmbientSoundMode = AmbientSoundMode.OFF
    ) : AppFunctionCommand

    data class PlayDaylist(val ambience: AmbientSoundMode = AmbientSoundMode.OFF) : AppFunctionCommand
    data class StartAuracast(val roomName: String) : AppFunctionCommand
    data class SetSleepSongs(val count: Int) : AppFunctionCommand
    data object SurpriseRadio : AppFunctionCommand
}

data class AppFunctionDescriptor(
    val id: String,
    val title: String,
    val voiceExample: String,
    val deepLinkUri: String
)

/**
 * Android 17 AppFunctions & OS-wide hands-free action router.
 * Parses structured deep links and natural-language voice routine intents into
 * executable offline commands without requiring cloud accounts.
 */
object AppFunctionsBridge {
    val REGISTERED_FUNCTIONS = listOf(
        AppFunctionDescriptor(
            id = "play_mood_ambience",
            title = "Play Mood Mix + Ambience",
            voiceExample = "\"Play my late-night chill mix in Music Gallery with fireplace ambience\"",
            deepLinkUri = "musicgallery://action/mood?mood=LATE_NIGHT&ambience=FIREPLACE"
        ),
        AppFunctionDescriptor(
            id = "play_daylist",
            title = "Play Adaptive Daylist",
            voiceExample = "\"Play my Music Gallery Daylist with monsoon rain\"",
            deepLinkUri = "musicgallery://action/daylist?ambience=MONSOON_RAIN"
        ),
        AppFunctionDescriptor(
            id = "start_auracast",
            title = "Start Auracast Silent Disco",
            voiceExample = "\"Start an Auracast broadcast in Music Gallery\"",
            deepLinkUri = "musicgallery://action/auracast?name=Silent%20Disco"
        ),
        AppFunctionDescriptor(
            id = "surprise_radio",
            title = "Surprise Offline Smart Radio",
            voiceExample = "\"Play something unexpected in Music Gallery\"",
            deepLinkUri = "musicgallery://action/surprise"
        ),
        AppFunctionDescriptor(
            id = "sleep_songs",
            title = "Song-Count Sleep Timer",
            voiceExample = "\"Stop Music Gallery after 3 songs\"",
            deepLinkUri = "musicgallery://action/sleep?songs=3"
        )
    )

    fun parseDeepLink(uriString: String?): AppFunctionCommand? {
        if (uriString.isNullOrBlank()) return null
        val normalized = uriString.trim()
        if (!normalized.startsWith("musicgallery://action/")) return null
        val pathAndQuery = normalized.removePrefix("musicgallery://action/")
        val parts = pathAndQuery.split("?", limit = 2)
        val action = parts[0].lowercase()
        val params = parts.getOrNull(1).orEmpty()
            .split("&")
            .mapNotNull { kv ->
                val pair = kv.split("=", limit = 2)
                if (pair.size == 2) pair[0].lowercase() to runCatching { URLDecoder.decode(pair[1], "UTF-8") }.getOrDefault(pair[1]) else null
            }
            .toMap()

        val ambience = params["ambience"]?.let { raw ->
            AmbientSoundMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        } ?: AmbientSoundMode.OFF

        return when (action) {
            "mood" -> {
                val mood = params["mood"]?.let { raw ->
                    MusicMood.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                } ?: MusicMood.CHILL
                AppFunctionCommand.PlayMoodWithAmbience(mood, ambience)
            }
            "daylist" -> AppFunctionCommand.PlayDaylist(ambience)
            "auracast" -> {
                val safeRoom = InputSanitizer.sanitizeSearchQuery(params["name"].orEmpty(), maxLength = 48)
                    .ifBlank { "Music Gallery Silent Disco" }
                AppFunctionCommand.StartAuracast(safeRoom)
            }
            "sleep" -> AppFunctionCommand.SetSleepSongs((params["songs"]?.toIntOrNull() ?: 3).coerceIn(1, 20))
            "surprise" -> AppFunctionCommand.SurpriseRadio
            else -> null
        }
    }

    /** Natural-language offline routine parser for Gemini/OS AppFunctions prompts. */
    fun parseNaturalRoutine(prompt: String): AppFunctionCommand {
        val lower = prompt.lowercase()
        val ambience = when {
            "fire" in lower || "hearth" in lower -> AmbientSoundMode.FIREPLACE
            "rain" in lower || "monsoon" in lower -> AmbientSoundMode.MONSOON_RAIN
            "ocean" in lower || "wave" in lower -> AmbientSoundMode.OCEAN_WAVES
            "brown" in lower || "noise" in lower -> AmbientSoundMode.BROWN_NOISE
            else -> AmbientSoundMode.OFF
        }
        return when {
            "auracast" in lower || "broadcast" in lower || "silent disco" in lower ->
                AppFunctionCommand.StartAuracast("Music Gallery Silent Disco")
            "daylist" in lower -> AppFunctionCommand.PlayDaylist(ambience)
            "sleep" in lower -> {
                val n = Regex("(\\d+)").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 3
                AppFunctionCommand.SetSleepSongs(n.coerceIn(1, 20))
            }
            "workout" in lower || "gym" in lower || "energy" in lower ->
                AppFunctionCommand.PlayMoodWithAmbience(MusicMood.WORKOUT, ambience)
            "focus" in lower || "study" in lower || "work" in lower ->
                AppFunctionCommand.PlayMoodWithAmbience(MusicMood.FOCUS, ambience)
            "night" in lower || "sleepy" in lower || "late" in lower ->
                AppFunctionCommand.PlayMoodWithAmbience(MusicMood.LATE_NIGHT, ambience)
            "drive" in lower || "road" in lower ->
                AppFunctionCommand.PlayMoodWithAmbience(MusicMood.ENERGETIC, ambience)
            "chill" in lower || "relax" in lower || "calm" in lower ->
                AppFunctionCommand.PlayMoodWithAmbience(MusicMood.CHILL, ambience)
            else -> AppFunctionCommand.SurpriseRadio
        }
    }
}
