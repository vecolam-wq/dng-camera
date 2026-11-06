package com.example

import com.example.ui.components.ExposureSimulation
import org.junit.Assert.assertEquals
import org.junit.Test

/** Posun hľadáčika: fyzikálne presný pri sile 1, pod nulou zosilnený silou, nad nulou bez zmeny. */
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
