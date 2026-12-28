package com.prathyushin.musicgallery.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.prathyushin.musicgallery.radio.FestivalCalendarEngine
import com.prathyushin.musicgallery.radio.FestivalEvent
import java.util.Calendar
import java.util.Locale

/**
 * Immutable presentation model for the Hybrid Poetic + Once-a-Day Home Header.
 *
 * - [headline]: Always-on 2-word poetic vibe cue (e.g., "Morning light", "Golden hour", "Late night", "Rainy evening").
 * - [firstOpenSubtext]: Warm personal greeting shown ONLY on the user's first open of the local day
 *   (e.g., "Good morning, Prathyush" or "Quiet night, Prathyush"), then cleanly absent on repeat opens.
 */
data class HomeGreetingState(
    val headline: String,
    val firstOpenSubtext: String?,
    val isFirstOpenToday: Boolean
)

/**
 * Hybrid Home Greeting Conductor (Poetic 2-Word Vibe + Once-a-Day Session-Aware Greeting).
 *
 * Eliminates frequency fatigue and chatbot-style weather chatter:
 * - First open of the day: Poetic 2-word headline + single warm personal line (never "Good night").
 * - Subsequent opens that day: Pure 2-word poetic headline with zero extra text clutter.
 */
object HomeGreetingConductor {

    private const val PREFS_NAME = "mg_home_greeting_prefs"
    private const val KEY_LAST_GREETED_DAY = "last_greeted_day_key"
    private const val FIRST_OPEN_GRACE_WINDOW_MS = 20L * 60L * 1000L

    @Volatile
    private var activeFirstOpenDayKey: String? = null

    @Volatile
    private var activeFirstOpenExpiresAtMs: Long = 0L

    fun formatLocalDayKey(calendar: Calendar = Calendar.getInstance()): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    /**
     * Pure 2-word poetic vibe headline driven by atmospheric weather (when notable)
     * or natural time-of-day rhythm. Never outputs "Good night".
     */
    fun resolvePoeticVibeHeadline(
        hourOfDay: Int,
        weatherCode: Int? = null
    ): String {
        val isNight = hourOfDay >= 21 || hourOfDay <= 4
        if (weatherCode != null) {
            when (weatherCode) {
                95, 96, 99 -> return if (isNight) "Stormy night" else "Stormy skies"
                63, 65, 81, 82 -> return if (isNight) "Rainy night" else "Rainy session"
                51, 53, 55, 56, 57, 61, 66, 67, 80 -> return when (hourOfDay) {
                    in 5..11 -> "Rainy morning"
                    in 12..16 -> "Rainy afternoon"
                    in 17..20 -> "Rainy evening"
                    else -> "Rainy night"
                }
                71, 73, 75, 77, 85, 86 -> return "Snowy quiet"
                45, 48 -> return when {
                    hourOfDay in 5..11 -> "Misty morning"
                    isNight -> "Misty night"
                    else -> "Misty drift"
                }
            }
        }
        return when (hourOfDay) {
            in 5..8 -> "Early light"
            in 9..11 -> "Morning light"
            in 12..15 -> "Midday flow"
            in 16..18 -> "Golden hour"
            in 19..21 -> "Evening unwind"
            else -> "Late night"
        }
    }

    /**
     * Warm, restrained single-line greeting shown only on the first open of the day.
     * Uses natural casing (never ALL CAPS) and replaces farewell "Good night" with "Quiet night".
     */
    fun resolveFirstOpenSubtext(
        hourOfDay: Int,
        userName: String = "",
        activeSeason: ActiveSeason = ActiveSeason.NONE
    ): String {
        val cleanName = userName.trim()
        val festivalBase = when (activeSeason) {
            ActiveSeason.ONAM -> "Happy Onam"
            ActiveSeason.VISHU -> "Happy Vishu"
            ActiveSeason.CHRISTMAS -> "Merry Christmas"
            else -> null
        }
        val base = festivalBase ?: when (hourOfDay) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Quiet night"
        }
        return if (cleanName.isNotEmpty()) "$base, $cleanName" else base
    }

    /**
     * Pure state resolver for deterministic unit testing and UI rendering.
     */
    fun resolveState(
        hourOfDay: Int,
        weatherCode: Int?,
        userName: String,
        activeSeason: ActiveSeason,
        isFirstOpenToday: Boolean,
        activeFestival: FestivalEvent? = null
    ): HomeGreetingState {
        val headline = activeFestival?.poeticHeadline ?: resolvePoeticVibeHeadline(
            hourOfDay = hourOfDay,
            weatherCode = weatherCode
        )
        val subtext = if (isFirstOpenToday) {
            if (activeFestival != null) {
                val cleanName = userName.trim()
                if (cleanName.isNotEmpty()) "${activeFestival.greeting}, $cleanName" else activeFestival.greeting
            } else {
                resolveFirstOpenSubtext(
                    hourOfDay = hourOfDay,
                    userName = userName,
                    activeSeason = activeSeason
                )
            }
        } else {
            null
        }
        return HomeGreetingState(
            headline = headline,
            firstOpenSubtext = subtext,
            isFirstOpenToday = isFirstOpenToday
        )
    }

    /**
     * Evaluates and persists whether the current launch qualifies as the first open of [todayKey].
     * Keeps the greeting stable across recompositions/tab switches during the first session window,
     * then transitions cleanly to the poetic-only header on subsequent opens that day.
     */
    @Synchronized
    fun checkAndMarkFirstOpenToday(
        context: Context,
        todayKey: String = formatLocalDayKey(),
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (activeFirstOpenDayKey == todayKey && nowMs <= activeFirstOpenExpiresAtMs) {
            return true
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastGreetedDay = prefs.getString(KEY_LAST_GREETED_DAY, null)
        return if (lastGreetedDay != todayKey) {
            prefs.edit().putString(KEY_LAST_GREETED_DAY, todayKey).apply()
            activeFirstOpenDayKey = todayKey
            activeFirstOpenExpiresAtMs = nowMs + FIRST_OPEN_GRACE_WINDOW_MS
            true
        } else {
            false
        }
    }

    internal fun resetMemoryForTest() {
        activeFirstOpenDayKey = null
        activeFirstOpenExpiresAtMs = 0L
    }
}

@Composable
fun rememberHomeGreetingState(
    hourOfDay: Int,
    weatherCode: Int?,
    userName: String,
    activeSeason: ActiveSeason,
    activeFestival: FestivalEvent? = null
): HomeGreetingState {
    val context = LocalContext.current
    val todayKey = remember(hourOfDay) { HomeGreetingConductor.formatLocalDayKey() }
    val resolvedFestival = remember(todayKey, activeFestival) {
        activeFestival ?: FestivalCalendarEngine.resolveActiveFestival()
    }
    val isFirstOpenToday = remember(context, todayKey) {
        HomeGreetingConductor.checkAndMarkFirstOpenToday(context, todayKey)
    }
    return remember(hourOfDay, weatherCode, userName, activeSeason, isFirstOpenToday, resolvedFestival) {
        HomeGreetingConductor.resolveState(
            hourOfDay = hourOfDay,
            weatherCode = weatherCode,
            userName = userName,
            activeSeason = activeSeason,
            isFirstOpenToday = isFirstOpenToday,
            activeFestival = resolvedFestival
        )
    }
}
