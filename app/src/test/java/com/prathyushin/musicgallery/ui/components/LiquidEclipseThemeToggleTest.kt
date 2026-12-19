package com.prathyushin.musicgallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidEclipseThemeToggleTest {

    @Test
    fun lightModeRestStateShowsFullSunAndNoEclipse() {
        val phase = EclipseToggleGeometry.computePhase(0f)
        assertEquals(0f, phase.progress, 0.001f)
        assertEquals(0f, phase.eclipseGlow, 0.001f)
        assertEquals(1f, phase.sunRayFactor, 0.001f)
        assertEquals(0f, phase.moonCrescent, 0.001f)
        assertEquals(0f, phase.inactiveSunAlpha, 0.001f)
        assertTrue(phase.inactiveMoonAlpha > 0.4f)
    }

    @Test
    fun midpointTriggersPeakGoldenSolarEclipseRing() {
        val phase = EclipseToggleGeometry.computePhase(0.5f)
        assertEquals(1f, phase.eclipseGlow, 0.01f)
        assertTrue(phase.sunRayFactor < 0.1f)
        assertTrue(phase.moonCrescent < 0.15f)
    }

    @Test
    fun darkModeRestStateShowsFullCrescentMoonAndNoEclipse() {
        val phase = EclipseToggleGeometry.computePhase(1f)
        assertEquals(1f, phase.progress, 0.001f)
        assertEquals(0f, phase.eclipseGlow, 0.001f)
        assertEquals(0f, phase.sunRayFactor, 0.001f)
        assertEquals(1f, phase.moonCrescent, 0.001f)
        assertTrue(phase.inactiveSunAlpha > 0.4f)
        assertEquals(0f, phase.inactiveMoonAlpha, 0.001f)
    }
}
