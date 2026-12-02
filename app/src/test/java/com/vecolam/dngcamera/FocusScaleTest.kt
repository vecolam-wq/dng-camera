package com.vecolam.dngcamera

import com.vecolam.dngcamera.camera.CameraUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Loupe focus scale: one smooth curve from the mountains (infinity) to the flower (closest focus). */
class FocusScaleTest {
    private fun pos(cm: Float, closestCm: Float) = CameraUtils.focusScalePosition(100f / cm, 100f / closestCm)

    @Test
    fun endsAreTheClosestFocusAndInfinity() {
        assertEquals(1f, pos(16f, 16f), 0.001f)
        assertEquals(1f, pos(10f, 16f), 0.001f)
        assertEquals(0f, CameraUtils.focusScalePosition(0f, 6.25f), 0.001f)
    }

    @Test
    fun nearDistancesGetRoom() {
        // 1x with closest focus 9 cm: 1 m about in the middle, 50 cm well away from the mountains
        assertEquals(0.51f, pos(100f, 9f), 0.02f)
        assertEquals(0.65f, pos(50f, 9f), 0.02f)
        // Tele with a calibrated 16 cm: 2 m about in the middle
        assertEquals(0.43f, pos(200f, 16f), 0.02f)
    }

    @Test
    fun noJumpTowardsInfinity() {
        // Neighbouring distances far away stay close on the scale
        var previous = pos(5000f, 9f)
        for (cm in listOf(3000f, 2000f, 1500f, 1000f, 700f, 500f)) {
            val p = pos(cm, 9f)
            assertTrue("$cm cm", p > previous && p - previous < 0.06f)
            previous = p
        }
    }
}
