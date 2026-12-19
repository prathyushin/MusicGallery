package com.prathyushin.musicgallery.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGreetingFormatterTest {

    @Test
    fun formatTimeOfDayGreeting_returnsNaturalGreetingsForAllPeriods() {
        assertEquals("Good morning", formatTimeOfDayGreeting(7))
        assertEquals("Good afternoon", formatTimeOfDayGreeting(14))
        assertEquals("Good evening", formatTimeOfDayGreeting(19))
        assertEquals("Good night", formatTimeOfDayGreeting(23))
        assertEquals("Good night", formatTimeOfDayGreeting(2))
    }

    @Test
    fun formatWeatherWhisper_adaptsToRainColdHotAndPleasantWeather() {
        assertTrue(formatWeatherWhisper(65, 24f, 15).contains("Heavy rain", ignoreCase = true))
        assertTrue(formatWeatherWhisper(95, 22f, 20).contains("Stormy", ignoreCase = true))
        assertTrue(formatWeatherWhisper(0, 12f, 8).contains("Too cold", ignoreCase = true))
        assertTrue(formatWeatherWhisper(0, 35f, 14).contains("Too hot", ignoreCase = true))
        assertTrue(formatWeatherWhisper(1, 24f, 10).contains("Good weather", ignoreCase = true))
        assertTrue(formatWeatherWhisper(null, null, 22).contains("night", ignoreCase = true))
    }
}
