package com.prathyushin.musicgallery.data

import com.prathyushin.musicgallery.ui.components.ActiveSeason
import org.junit.Assert.assertEquals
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
        assertEquals(ActiveSeason.WINTER, LiveWeatherService.mapWeatherToSeason(73, -1.0f))
        assertEquals(ActiveSeason.WINTER, LiveWeatherService.mapWeatherToSeason(2, 10.5f))
        assertEquals(ActiveSeason.SUMMER, LiveWeatherService.mapWeatherToSeason(0, 31.2f))
        assertEquals(ActiveSeason.AUTUMN, LiveWeatherService.mapWeatherToSeason(3, 17.0f))
    }
}
