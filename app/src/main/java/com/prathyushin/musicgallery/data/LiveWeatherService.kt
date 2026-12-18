package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.ui.components.ActiveSeason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

enum class WeatherCity(
    val id: String,
    val label: String,
    val latitude: Double,
    val longitude: Double
) {
    KOCHI("kochi", "Kochi, Kerala", 9.9312, 76.2673),
    THRISSUR("thrissur", "Thrissur, Kerala", 10.5276, 76.2144),
    BENGALURU("bengaluru", "Bengaluru, India", 12.9716, 77.5946),
    MUMBAI("mumbai", "Mumbai, India", 19.0760, 72.8777),
    DELHI("delhi", "New Delhi, India", 28.6139, 77.2090),
    LONDON("london", "London, UK", 51.5072, -0.1276),
    NEW_YORK("new_york", "New York, US", 40.7128, -74.0060),
    TOKYO("tokyo", "Tokyo, Japan", 35.6762, 139.6503);

    companion object {
        fun fromId(id: String?): WeatherCity =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: KOCHI
    }
}

data class LiveWeatherSnapshot(
    val city: WeatherCity,
    val temperatureC: Float,
    val weatherCode: Int,
    val conditionLabel: String,
    val mappedSeason: ActiveSeason
) {
    val formattedSummary: String
        get() = "${city.label} · ${temperatureC.roundToInt()}°C · $conditionLabel"
}

object LiveWeatherService {

    suspend fun fetchCurrentWeather(city: WeatherCity): Result<LiveWeatherSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(NetworkRateLimiter.allowRequest("weather_${city.name}", minIntervalMs = 2_000L)) {
                    "Weather refresh throttled"
                }
                val url =
                    "https://api.open-meteo.com/v1/forecast?latitude=${city.latitude}&longitude=${city.longitude}&current=temperature_2m,weather_code"
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "MusicGallery/6.0")
                }
                try {
                    val body = connection.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = 512 * 1024) }
                    parseOpenMeteoResponse(body, city)
                } finally {
                    connection.disconnect()
                }
            }
        }

    @Suppress("UNCHECKED_CAST")
    fun parseOpenMeteoResponse(json: String, city: WeatherCity): LiveWeatherSnapshot {
        val root = MiniJsonParser(json).parseObject()
        val current = root["current"] as? Map<String, Any?>
            ?: error("Missing 'current' weather block")
        val tempC = (current["temperature_2m"] as? Number)?.toFloat()
            ?: error("Missing 'temperature_2m'")
        val weatherCode = (current["weather_code"] as? Number)?.toInt() ?: 0
        val mappedSeason = mapWeatherToSeason(weatherCode, tempC)
        return LiveWeatherSnapshot(
            city = city,
            temperatureC = tempC,
            weatherCode = weatherCode,
            conditionLabel = describeWeatherCode(weatherCode),
            mappedSeason = mappedSeason
        )
    }

    fun mapWeatherToSeason(weatherCode: Int, temperatureC: Float): ActiveSeason {
        return when {
            weatherCode in 51..67 || weatherCode in 80..82 || weatherCode in 95..99 -> ActiveSeason.MONSOON
            weatherCode in 71..77 || weatherCode in 85..86 || temperatureC <= 13f -> ActiveSeason.WINTER
            temperatureC >= 26f || (weatherCode in 0..2 && temperatureC >= 20f) -> ActiveSeason.SUMMER
            else -> ActiveSeason.AUTUMN
        }
    }

    fun describeWeatherCode(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        in 51..57 -> "Drizzle"
        in 61..67, in 80..82 -> "Rain"
        in 71..77, in 85..86 -> "Snow"
        in 95..99 -> "Thunderstorm"
        else -> "Mild"
    }
}
