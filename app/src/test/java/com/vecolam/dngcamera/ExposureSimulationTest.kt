package com.vecolam.dngcamera

import com.vecolam.dngcamera.ui.components.ExposureSimulation
import org.junit.Assert.assertEquals
import org.junit.Test

/** Viewfinder shift: physically exact at strength 1, below zero amplified by the strength, above zero unchanged. */
class ExposureSimulationTest {

    @Test
    fun physicalViewIsExactShift() {
        assertEquals(-3f, ExposureSimulation.viewfinderEv(-3f, 1f), 0.001f)
        assertEquals(1.5f, ExposureSimulation.viewfinderEv(1.5f, 1f), 0.001f)
    }

    @Test
    fun strengthOnlyDeepensDarkening() {
        assertEquals(-4.5f, ExposureSimulation.viewfinderEv(-3f, 1.5f), 0.001f)
        assertEquals(1f, ExposureSimulation.viewfinderEv(1f, 2f), 0.001f)
        assertEquals(-2f, ExposureSimulation.shiftEv(-2f, null), 0.001f)
    }
}
