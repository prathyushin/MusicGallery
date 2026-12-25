package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.ui.components.ActiveSeason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LiveWeatherServiceTest {

    @Test
    fun parsesOpenMeteoRainResponseIntoMonsoonSeason() {
        val sampleJson = """
            {
              "latitude": 9.93,
              "longitude": 76.26,
              "current": {
                "time": "2026-07-14T10:00",
                "temperature_2m": 26.4,
                "weather_code": 63
              }
            }
        """.trimIndent()

        val snapshot = LiveWeatherService.parseOpenMeteoResponse(sampleJson, WeatherCity.KOCHI)
        assertEquals(ActiveSeason.MONSOON, snapshot.mappedSeason)
        assertEquals("Rain", snapshot.conditionLabel)
        assertEquals(26.4f, snapshot.temperatureC, 0.01f)
    }

    @Test
    fun mapsSnowAndColdToWinterAndWarmClearToSummer() {
        assertEquals(ActiveSeason.WINTER, LiveWeatherService.mapWeatherToSeason(73, -1.0f, month1Based = 12))
        assertEquals(ActiveSeason.WINTER, LiveWeatherService.mapWeatherToSeason(2, 10.5f, month1Based = 1))
        assertEquals(ActiveSeason.SUMMER, LiveWeatherService.mapWeatherToSeason(0, 31.2f, month1Based = 6))
        assertEquals(ActiveSeason.AUTUMN, LiveWeatherService.mapWeatherToSeason(3, 17.0f, month1Based = 10))
        // Overcast mild December weather must stay Winter, never Autumn
        assertEquals(ActiveSeason.WINTER, LiveWeatherService.mapWeatherToSeason(3, 24.0f, month1Based = 12))
    }

    @Test
    fun parsesIpWhoIsAndGeoJsLocationResponses() {
        val ipWhoIsJson = """
            {
              "success": true,
              "city": "Kochi",
              "region": "Kerala",
              "country": "India",
              "country_code": "IN",
              "latitude": 9.9312,
              "longitude": 76.2673
            }
        """.trimIndent()

        val ipLoc = LiveWeatherService.parseIpWhoIsResponse(ipWhoIsJson)
        assertNotNull(ipLoc)
        assertEquals("Kochi, Kerala", ipLoc!!.label)
        assertEquals(LocationSource.IP_ADDRESS, ipLoc.source)
        assertEquals(UserRegion.INDIA_KERALA, ipLoc.regionHint)
        assertEquals(9.9312, ipLoc.latitude, 0.001)

        val failedIpJson = """{"success": false, "message": "reserved range"}"""
        assertNull(LiveWeatherService.parseIpWhoIsResponse(failedIpJson))

        val geoJsJson = """
            {
              "city": "Tokyo",
              "region": "Tokyo",
              "country": "Japan",
              "country_code": "JP",
              "latitude": "35.6762",
              "longitude": "139.6503"
            }
        """.trimIndent()

        val geoLoc = LiveWeatherService.parseGeoJsResponse(geoJsJson)
        assertNotNull(geoLoc)
        assertEquals("Tokyo, Japan", geoLoc!!.label)
        assertEquals(UserRegion.GLOBAL, geoLoc.regionHint)
        assertEquals(35.6762, geoLoc.latitude, 0.001)
    }
}
