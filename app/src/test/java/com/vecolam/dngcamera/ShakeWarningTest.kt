package com.vecolam.dngcamera

import com.vecolam.dngcamera.camera.CameraUtils
import org.junit.Assert.assertEquals
import org.junit.Test

/** Safe handheld time by focal length and stabilisation (values for the S23: UW 13 mm, 1x 22 mm, 3x 66 mm). */
class ShakeWarningTest {
    private fun ns(denominator: Int) = 1_000_000_000L / denominator

    @Test
    fun defaultsFollowFocalLengthAndStabilization() {
        assertEquals(ns(10), CameraUtils.safeHandheldNs(13f, hasOis = false))
        assertEquals(ns(8), CameraUtils.safeHandheldNs(22f, hasOis = true))
        assertEquals(ns(25), CameraUtils.safeHandheldNs(66f, hasOis = true))
    }

    @Test
    fun toleranceMovesByHalfStops() {
        assertEquals(ns(15), CameraUtils.safeHandheldNs(22f, hasOis = true, toleranceHalfStops = -2))
        assertEquals(250_000_000L, CameraUtils.safeHandheldNs(22f, hasOis = true, toleranceHalfStops = 2))
    }

    @Test
    fun unknownFocalLengthGivesNoLimit() {
        assertEquals(0L, CameraUtils.safeHandheldNs(0f, hasOis = true))
    }
}
