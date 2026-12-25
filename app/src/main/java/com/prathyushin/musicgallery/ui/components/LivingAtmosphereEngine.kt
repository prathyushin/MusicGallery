package com.prathyushin.musicgallery.ui.components

import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// ── 1. Time-of-Day & Circadian Light Artifacts ───────────────────────────────

enum class CircadianPhase(val label: String, val subtitle: String) {
    DAWN_MIST("Dawn Mist & Dew", "5:30 AM – 7:30 AM · Bevel condensation evaporating"),
    DAYLIGHT("Daylight Clarity", "Balanced specular glass refraction"),
    GOLDEN_HOUR("Golden Hour Caustics", "5:00 PM – 6:30 PM · Warm amber shafts & gold rims"),
    BLUE_HOUR_FIREFLIES("Blue Hour & Fireflies", "After 10:30 PM · Twilight indigo & drifting fireflies")
}

// ── 2. Hyper-Tactile Weather Physics ─────────────────────────────────────────

enum class WeatherPhysicsMode(val label: String, val subtitle: String) {
    CALM("Calm Glass", "Pure ambient light"),
    MONSOON_DROPLETS("Monsoon Gravity Droplets", "Gyroscope-tilted merging rain beads"),
    SHEET_LIGHTNING("Distant Sheet Lightning", "Muted edge-illuminating storm flashes"),
    SUMMER_HEAT_HAZE("Summer Heat-Haze Shimmer", "Subtle vertical thermal refraction wave"),
    BREEZY_MOTES("Breezy Afternoon Motes", "Sunlit drifting motes accelerated by swipes")
}

data class GlassDroplet(
    val id: Int,
    val x: Float,      // normalized 0f..1f
    val y: Float,      // normalized 0f..1f
    val radius: Float, // normalized 0.008f..0.032f
    val vx: Float = 0f,
    val vy: Float = 0.04f
)

data class BreezeMote(
    val x: Float,
    val y: Float,
    val vx: Float,
    val size: Float,
    val phase: Float
)

// ── 3. Celestial & Calendar Milestones ───────────────────────────────────────

data class LunarPhaseInfo(
    val illumination: Float, // 0f (New Moon) .. 1f (Full Moon)
    val ageDays: Float,      // 0..29.53
    val isFullMoon: Boolean,
    val isEclipseDay: Boolean,
    val label: String
)

// ── 4. Regional & Festival Micro-Atmospheres ─────────────────────────────────

enum class FestivalAtmosphere(val label: String, val subtitle: String) {
    AUTO("Auto Calendar", "Matches regional & celestial dates"),
    NONE("Off", "No festival micro-atmosphere"),
    ONAM_POOKKALAM("Onam Pookkalam Aura", "Rotating concentric floral gradient ring"),
    DIWALI_KARTHIKA_DEEPAM("Diwali / Karthika Deepam", "Rising golden diya embers & candle flicker"),
    CHRISTMAS_FESTIVE_GLOW("Christmas Starlight", "Warm golden festive bokeh & soft winter sparkle"),
    HOLI_SPRING_BLOOM("Holi / Spring Bloom", "Track-skip watercolor pigment bloom"),
    NYE_BOKEH_FIREWORKS("NYE Bokeh Fireworks", "Soft out-of-focus celebration bursts"),
    ANNIVERSARY_PRISMS("Anniversary Prisms", "Tap-to-pop iridescent soap-bubble prisms")
}

data class LivingAtmosphereConfig(
    val enabled: Boolean = true,
    val circadianOverride: CircadianPhase? = null,
    val weatherOverride: WeatherPhysicsMode? = null,
    val festivalOverride: FestivalAtmosphere = FestivalAtmosphere.AUTO,
    val lunarHaloEnabled: Boolean = true,
    val eclipseCoronaPreview: Boolean = false
)

object LivingAtmosphereEngine {

    /**
     * Resolves the current Circadian Light phase from local hour & minute.
     * - 5:30 AM – 7:30 AM -> DAWN_MIST
     * - 5:00 PM – 6:30 PM -> GOLDEN_HOUR
     * - 10:30 PM – 5:29 AM -> BLUE_HOUR_FIREFLIES
     * - Otherwise -> DAYLIGHT
     */
    fun resolveCircadianPhase(hourOfDay: Int, minute: Int): CircadianPhase {
        val totalMinutes = hourOfDay * 60 + minute
        return when {
            totalMinutes in (5 * 60 + 30)..(7 * 60 + 30) -> CircadianPhase.DAWN_MIST
            totalMinutes in (17 * 60)..(18 * 60 + 30) -> CircadianPhase.GOLDEN_HOUR
            totalMinutes >= (22 * 60 + 30) || totalMinutes < (5 * 60 + 30) -> CircadianPhase.BLUE_HOUR_FIREFLIES
            else -> CircadianPhase.DAYLIGHT
        }
    }

    /** Returns 1.0f at 5:30 AM tapering smoothly to 0.0f by 7:30 AM as morning dew evaporates. */
    fun computeDawnDewIntensity(hourOfDay: Int, minute: Int): Float {
        val totalMinutes = hourOfDay * 60 + minute
        val start = 5 * 60 + 30
        val end = 7 * 60 + 30
        if (totalMinutes !in start..end) return 0f
        return (1f - (totalMinutes - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    }

    /** Maps WMO weather code + temperature + wind speed from Open-Meteo to tactile Liquid Glass physics. */
    fun resolveWeatherPhysics(
        wmoCode: Int?,
        temperatureC: Float?,
        windSpeedKmh: Float?
    ): WeatherPhysicsMode {
        if (wmoCode != null) {
            if (wmoCode in 95..99) return WeatherPhysicsMode.SHEET_LIGHTNING
            if (wmoCode in listOf(51, 53, 55, 61, 63, 65, 80, 81, 82)) return WeatherPhysicsMode.MONSOON_DROPLETS
        }
        if ((temperatureC ?: 0f) >= 33f) return WeatherPhysicsMode.SUMMER_HEAT_HAZE
        if ((windSpeedKmh ?: 0f) >= 18f) return WeatherPhysicsMode.BREEZY_MOTES
        return WeatherPhysicsMode.CALM
    }

    /**
     * Advances monsoon water droplets along gyroscope gravity vector (gx, gy),
     * merging touching droplets and recycling droplets that slide off-screen.
     */
    fun stepDroplets(
        droplets: List<GlassDroplet>,
        gravityX: Float,
        gravityY: Float,
        dtSec: Float
    ): List<GlassDroplet> {
        val moved = droplets.map { d ->
            val massBoost = 0.6f + (d.radius / 0.02f)
            var nx = d.x + (gravityX * 0.12f * massBoost) * dtSec
            var ny = d.y + (gravityY.coerceAtLeast(0.15f) * 0.16f * massBoost) * dtSec
            var nr = d.radius
            if (ny > 1.05f || nx < -0.08f || nx > 1.08f) {
                ny = -0.02f
                nx = ((d.id * 37 % 90) + 5) / 100f
                nr = 0.010f + (d.id % 5) * 0.002f
            }
            d.copy(x = nx, y = ny, radius = nr)
        }.toMutableList()

        // Merge droplets whose centers are closer than sum of their radii
        val merged = mutableListOf<GlassDroplet>()
        val consumed = BooleanArray(moved.size)
        for (i in moved.indices) {
            if (consumed[i]) continue
            var a = moved[i]
            for (j in i + 1 until moved.size) {
                if (consumed[j]) continue
                val b = moved[j]
                val dist = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
                if (dist < (a.radius + b.radius) * 0.9f) {
                    val combinedRadius = kotlin.math.sqrt(a.radius * a.radius + b.radius * b.radius)
                        .coerceAtMost(0.036f)
                    a = a.copy(
                        x = (a.x + b.x) * 0.5f,
                        y = (a.y + b.y) * 0.5f,
                        radius = combinedRadius
                    )
                    consumed[j] = true
                }
            }
            merged += a
        }
        return merged
    }

    /** Gives breezy afternoon motes a horizontal gust impulse when the user swipes to skip a track. */
    fun applySwipeGust(motes: List<BreezeMote>, gustVelocityX: Float): List<BreezeMote> {
        return motes.map { m ->
            m.copy(vx = (m.vx + gustVelocityX * 0.35f).coerceIn(-0.9f, 0.9f))
        }
    }

    /**
     * Accurate synodic lunar phase calculator (reference New Moon: 2000-01-06 18:14 UTC).
     * Also flags major 2026–2028 solar & lunar eclipse dates for the rare Corona ring.
     */
    fun computeLunarPhase(epochMs: Long): LunarPhaseInfo {
        val synodicMonthDays = 29.53058867
        val refNewMoonMs = 947_182_440_000L // 2000-01-06T18:14:00Z
        val daysSinceRef = (epochMs - refNewMoonMs) / 86_400_000.0
        val cycle = ((daysSinceRef % synodicMonthDays) + synodicMonthDays) % synodicMonthDays
        val illumination = ((1.0 - cos(2.0 * PI * cycle / synodicMonthDays)) * 0.5).toFloat().coerceIn(0f, 1f)
        val isFull = illumination >= 0.96f

        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val isEclipse = isEclipseDate(y, m, d)

        val label = when {
            isEclipse -> "Eclipse Corona"
            isFull -> "Full Moon Halo"
            illumination < 0.06f -> "New Moon"
            cycle < synodicMonthDays / 2 -> "Waxing (${(illumination * 100).toInt()}%)"
            else -> "Waning (${(illumination * 100).toInt()}%)"
        }
        return LunarPhaseInfo(
            illumination = illumination,
            ageDays = cycle.toFloat(),
            isFullMoon = isFull,
            isEclipseDay = isEclipse,
            label = label
        )
    }

    fun isEclipseDate(year: Int, month1Based: Int, dayOfMonth: Int): Boolean {
        val key = "%04d-%02d-%02d".format(year, month1Based, dayOfMonth)
        return key in ECLIPSE_DATES
    }

    private val ECLIPSE_DATES = setOf(
        "2026-02-17", "2026-03-03", "2026-08-12", "2026-08-28",
        "2027-02-06", "2027-02-20", "2027-07-18", "2027-08-02", "2027-08-17",
        "2028-01-12", "2028-01-26", "2028-07-06", "2028-07-22", "2028-12-31"
    )

    /** Auto-detects regional & calendar festivals (Onam, Diwali/Karthika, Holi, NYE, Anniversary). */
    fun resolveFestivalAtmosphere(
        month1Based: Int,
        dayOfMonth: Int,
        isAnniversaryOrMilestone: Boolean = false
    ): FestivalAtmosphere {
        if (isAnniversaryOrMilestone) return FestivalAtmosphere.ANNIVERSARY_PRISMS
        return when {
            month1Based == 12 && dayOfMonth in 20..26 ->
                FestivalAtmosphere.CHRISTMAS_FESTIVE_GLOW
            (month1Based == 12 && dayOfMonth == 31) || (month1Based == 1 && dayOfMonth == 1) ->
                FestivalAtmosphere.NYE_BOKEH_FIREWORKS
            month1Based == 3 && dayOfMonth in 10..26 ->
                FestivalAtmosphere.HOLI_SPRING_BLOOM
            (month1Based == 8 && dayOfMonth >= 20) || (month1Based == 9 && dayOfMonth <= 18) ->
                FestivalAtmosphere.ONAM_POOKKALAM
            (month1Based == 10 && dayOfMonth >= 18) || (month1Based == 11 && dayOfMonth <= 25) ->
                FestivalAtmosphere.DIWALI_KARTHIKA_DEEPAM
            else -> FestivalAtmosphere.NONE
        }
    }
}
