package com.prathyushin.musicgallery.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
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

enum class LocationSource(val label: String) {
    DEVICE_LOCATION("Accurate Location"),
    IP_ADDRESS("Automatic (IP)")
}

data class DetectedLocation(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val source: LocationSource,
    val regionHint: UserRegion? = null
)

data class LiveWeatherSnapshot(
    val city: WeatherCity = WeatherCity.KOCHI,
    val temperatureC: Float,
    val weatherCode: Int,
    val conditionLabel: String,
    val mappedSeason: ActiveSeason,
    val locationLabel: String = city.label,
    val locationSource: LocationSource = LocationSource.IP_ADDRESS,
    val detectedRegion: UserRegion? = null
) {
    val formattedSummary: String
        get() = "$locationLabel · ${temperatureC.roundToInt()}°C · $conditionLabel"
}

object LiveWeatherService {

    suspend fun fetchCurrentWeather(city: WeatherCity): Result<LiveWeatherSnapshot> =
        fetchCurrentWeatherForCoordinates(
            latitude = city.latitude,
            longitude = city.longitude,
            locationLabel = city.label,
            locationSource = LocationSource.IP_ADDRESS,
            detectedRegion = null,
            compatCity = city
        )

    /**
     * Resolves the user's real location automatically:
     * 1) If the user granted Android coarse location permission, uses accurate device location.
     * 2) Otherwise resolves location automatically from the network IP address (no permission needed).
     */
    suspend fun fetchCurrentWeatherForLocation(context: Context): Result<LiveWeatherSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val detected = resolveDeviceLocation(context)
                    ?: detectLocationByIp()
                    ?: error("Could not detect current location")
                fetchCurrentWeatherForCoordinates(
                    latitude = detected.latitude,
                    longitude = detected.longitude,
                    locationLabel = detected.label,
                    locationSource = detected.source,
                    detectedRegion = detected.regionHint
                ).getOrThrow()
            }
        }

    suspend fun fetchCurrentWeatherForCoordinates(
        latitude: Double,
        longitude: Double,
        locationLabel: String,
        locationSource: LocationSource,
        detectedRegion: UserRegion?,
        compatCity: WeatherCity = WeatherCity.KOCHI
    ): Result<LiveWeatherSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(NetworkRateLimiter.allowRequest("weather_auto_location", minIntervalMs = 2_000L)) {
                    "Weather refresh throttled"
                }
                val url =
                    "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code"
                val body = httpGetUtf8(url, maxBytes = 512 * 1024)
                parseOpenMeteoResponse(
                    json = body,
                    locationLabel = locationLabel,
                    locationSource = locationSource,
                    detectedRegion = detectedRegion,
                    compatCity = compatCity
                )
            }
        }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun resolveDeviceLocation(context: Context): DetectedLocation? {
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCoarse) return null

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }
        var bestLocation: Location? = null
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (bestLocation == null || loc.time > bestLocation.time) {
                bestLocation = loc
            }
        }
        val location = bestLocation ?: return null

        var label = "Your Location"
        var regionHint: UserRegion? = null
        if (Geocoder.isPresent()) {
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                val addr = addresses?.firstOrNull()
                if (addr != null) {
                    val city = addr.locality ?: addr.subAdminArea ?: addr.adminArea
                    val region = addr.adminArea ?: addr.countryName
                    label = when {
                        !city.isNullOrBlank() && !region.isNullOrBlank() && !city.equals(region, ignoreCase = true) ->
                            "$city, $region"
                        !city.isNullOrBlank() -> city
                        !region.isNullOrBlank() -> region
                        else -> "Your Location"
                    }
                    regionHint = inferUserRegion(addr.countryCode)
                }
            }
        }
        return DetectedLocation(
            label = label,
            latitude = location.latitude,
            longitude = location.longitude,
            source = LocationSource.DEVICE_LOCATION,
            regionHint = regionHint
        )
    }

    private fun detectLocationByIp(): DetectedLocation? {
        val ipWhoIs = runCatching {
            val body = httpGetUtf8("https://ipwho.is/", maxBytes = 128 * 1024)
            parseIpWhoIsResponse(body)
        }.getOrNull()
        if (ipWhoIs != null) return ipWhoIs

        return runCatching {
            val body = httpGetUtf8("https://get.geojs.io/v1/ip/geo.json", maxBytes = 128 * 1024)
            parseGeoJsResponse(body)
        }.getOrNull()
    }

    private fun httpGetUtf8(url: String, maxBytes: Int): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "MusicGallery/6.0")
        }
        return try {
            connection.inputStream.use { InputSanitizer.readBoundedUtf8(it, maxBytes = maxBytes) }
        } finally {
            connection.disconnect()
        }
    }

    fun parseIpWhoIsResponse(json: String): DetectedLocation? {
        val root = MiniJsonParser(json).parseObject()
        val success = root["success"] as? Boolean ?: true
        if (!success) return null
        val lat = parseCoordinate(root["latitude"]) ?: return null
        val lon = parseCoordinate(root["longitude"]) ?: return null
        val city = (root["city"] as? String)?.trim().orEmpty()
        val region = (root["region"] as? String)?.trim().orEmpty()
        val country = (root["country"] as? String)?.trim().orEmpty()
        val countryCode = (root["country_code"] as? String)?.trim()
        val label = buildLocationLabel(city, region, country)
        return DetectedLocation(
            label = label,
            latitude = lat,
            longitude = lon,
            source = LocationSource.IP_ADDRESS,
            regionHint = inferUserRegion(countryCode)
        )
    }

    fun parseGeoJsResponse(json: String): DetectedLocation? {
        val root = MiniJsonParser(json).parseObject()
        val lat = parseCoordinate(root["latitude"]) ?: return null
        val lon = parseCoordinate(root["longitude"]) ?: return null
        val city = (root["city"] as? String)?.trim().orEmpty()
        val region = (root["region"] as? String)?.trim().orEmpty()
        val country = (root["country"] as? String)?.trim().orEmpty()
        val countryCode = (root["country_code"] as? String)?.trim()
        val label = buildLocationLabel(city, region, country)
        return DetectedLocation(
            label = label,
            latitude = lat,
            longitude = lon,
            source = LocationSource.IP_ADDRESS,
            regionHint = inferUserRegion(countryCode)
        )
    }

    private fun parseCoordinate(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
        else -> null
    }?.takeIf { it.isFinite() && it >= -180.0 && it <= 180.0 }

    private fun buildLocationLabel(city: String, region: String, country: String): String = when {
        city.isNotEmpty() && region.isNotEmpty() && !city.equals(region, ignoreCase = true) -> "$city, $region"
        city.isNotEmpty() && country.isNotEmpty() -> "$city, $country"
        city.isNotEmpty() -> city
        region.isNotEmpty() -> region
        country.isNotEmpty() -> country
        else -> "Local Weather"
    }

    fun inferUserRegion(countryCode: String?): UserRegion {
        return if (countryCode.equals("IN", ignoreCase = true) || countryCode.equals("India", ignoreCase = true)) {
            UserRegion.INDIA_KERALA
        } else {
            UserRegion.GLOBAL
        }
    }

    fun parseOpenMeteoResponse(json: String, city: WeatherCity): LiveWeatherSnapshot =
        parseOpenMeteoResponse(
            json = json,
            locationLabel = city.label,
            locationSource = LocationSource.IP_ADDRESS,
            detectedRegion = null,
            compatCity = city
        )

    @Suppress("UNCHECKED_CAST")
    fun parseOpenMeteoResponse(
        json: String,
        locationLabel: String,
        locationSource: LocationSource = LocationSource.IP_ADDRESS,
        detectedRegion: UserRegion? = null,
        compatCity: WeatherCity = WeatherCity.KOCHI
    ): LiveWeatherSnapshot {
        val root = MiniJsonParser(json).parseObject()
        val current = root["current"] as? Map<String, Any?>
            ?: error("Missing 'current' weather block")
        val tempC = (current["temperature_2m"] as? Number)?.toFloat()
            ?: error("Missing 'temperature_2m'")
        val weatherCode = (current["weather_code"] as? Number)?.toInt() ?: 0
        val mappedSeason = mapWeatherToSeason(weatherCode, tempC)
        return LiveWeatherSnapshot(
            city = compatCity,
            temperatureC = tempC,
            weatherCode = weatherCode,
            conditionLabel = describeWeatherCode(weatherCode),
            mappedSeason = mappedSeason,
            locationLabel = locationLabel,
            locationSource = locationSource,
            detectedRegion = detectedRegion
        )
    }

    fun mapWeatherToSeason(
        weatherCode: Int,
        temperatureC: Float,
        month1Based: Int = Calendar.getInstance().get(Calendar.MONTH) + 1
    ): ActiveSeason {
        val isWinterMonth = month1Based == 12 || month1Based == 1 || month1Based == 2
        return when {
            weatherCode in 51..67 || weatherCode in 80..82 || weatherCode in 95..99 -> ActiveSeason.MONSOON
            weatherCode in 71..77 || weatherCode in 85..86 || temperatureC <= 13f -> ActiveSeason.WINTER
            temperatureC >= 28f || (!isWinterMonth && weatherCode in 0..2 && temperatureC >= 20f) -> ActiveSeason.SUMMER
            else -> when (month1Based) {
                12, 1, 2 -> ActiveSeason.WINTER
                in 3..5 -> ActiveSeason.SPRING
                in 6..8 -> ActiveSeason.SUMMER
                else -> ActiveSeason.AUTUMN
            }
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
