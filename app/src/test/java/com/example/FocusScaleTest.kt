package com.example

import com.example.camera.CameraUtils
import org.junit.Assert.assertEquals
import org.junit.Test

/** Loupe focus scale: 2 m in the middle, the closest focus at the flower, 20 m and farther at the mountains. */
class FocusScaleTest {
    private fun pos(cm: Float, closestCm: Float) = CameraUtils.focusScalePosition(100f / cm, 100f / closestCm)

    @Test
    fun twoMetresIsTheMiddleForEveryLens() {
        assertEquals(0.5f, pos(200f, 9f), 0.001f)
        assertEquals(0.5f, pos(200f, 16f), 0.001f)
        assertEquals(0.5f, pos(200f, 40f), 0.001f)
    }

    @Test
    fun endsAreTheClosestFocusAndTwentyMetres() {
        assertEquals(1f, pos(16f, 16f), 0.001f)
        assertEquals(1f, pos(10f, 16f), 0.001f)
        assertEquals(0f, pos(2000f, 16f), 0.001f)
        assertEquals(0f, CameraUtils.focusScalePosition(0f, 6.25f), 0.001f)
    }

    @Test
    fun valuesFromTheTable() {
        // 1x with closest focus 9 cm: 50 cm at 72 %, 1 m at 61 %, 5 m at 30 %
        assertEquals(0.72f, pos(50f, 9f), 0.01f)
        assertEquals(0.61f, pos(100f, 9f), 0.01f)
        assertEquals(0.30f, pos(500f, 9f), 0.01f)
    }

    @Test
    fun aLensFocusingNoCloserThanTwoMetresIsProportional() {
        assertEquals(0.5f, pos(600f, 300f), 0.001f)
    }
}
