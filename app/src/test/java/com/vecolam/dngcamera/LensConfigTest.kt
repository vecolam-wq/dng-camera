package com.vecolam.dngcamera

import com.vecolam.dngcamera.data.FocusCalPoint
import com.vecolam.dngcamera.data.LensConfig
import com.vecolam.dngcamera.data.SensorSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LensConfigTest {

    private fun sensor(
        id: String,
        eq: Float,
        parent: String? = null,
        front: Boolean = false,
        logical: Boolean = false,
        public: Boolean = false,
        raw: Boolean = true
    ) = SensorSpec(id, parent, eq / 5f, eq, front, logical, public, 5f, if (raw) 4000 else 0, 3000)

    /** Layout as on the Galaxy S23: logical 0, hidden 20/21/23, physical 52/56/58 and stream 6 under camera 0. */
    private val s23 = listOf(
        sensor("0", 23f, logical = true, public = true),
        sensor("1", 26f, front = true, public = true),
        sensor("2", 13f, public = true),
        sensor("3", 26f, front = true, public = true),
        sensor("5", 23f, parent = "0"),
        sensor("6", 70f, parent = "0"),
        sensor("20", 23f, logical = true),
        sensor("21", 70f, logical = true),
        sensor("52", 70f),
        sensor("56", 23f),
        sensor("58", 13f)
    )

    @Test
    fun onlyUltraWideWithRawIsStillCalledUw() {
        // As on the Huawei P30: only the ultra-wide lens gives RAW, the main one (logical 0) doesn't
        val p30 = listOf(
            sensor("0", 26f, logical = true, public = true, raw = false),
            sensor("1", 17f, front = true, public = true, raw = false),
            sensor("2", 26f, public = true, raw = false),
            sensor("3", 11f, public = true),
            sensor("4", 56f, public = true, raw = false)
        )
        val lenses = LensConfig.autoAssign(p30)
        assertEquals(listOf("UW"), lenses.map { it.label })
        assertEquals("3", lenses.single().cameraId)
    }

    @Test
    fun s23GetsDirectTelephotoWithoutKnowingTheBrand() {
        val lenses = LensConfig.autoAssign(s23)

        assertEquals(listOf("UW", "1x", "3x", "Selfie"), lenses.map { it.label })
        assertEquals(listOf("2", "0", "52", "1"), lenses.map { it.cameraId })
        assertNull(lenses.first { it.label == "3x" }.parentId)
    }

    @Test
    fun keysMatchOlderVersionsSoLimitsSurvive() {
        val keys = LensConfig.autoAssign(s23).map { it.key }
        assertEquals(listOf("cam_2_uw", "cam_0_wide_1x", "cam_52_tele_3x", "cam_1_selfie"), keys)
    }

    @Test
    fun telephotoOnlyAsPhysicalStreamUsesParent() {
        val lenses = LensConfig.autoAssign(
            listOf(
                sensor("0", 24f, logical = true, public = true),
                sensor("4", 72f, parent = "0"),
                sensor("1", 24f, front = true, public = true)
            )
        )
        val tele = lenses.first { it.label == "3x" }
        assertEquals("4", tele.cameraId)
        assertEquals("0", tele.parentId)
    }

    @Test
    fun sensorsWithoutRawAreSkipped() {
        val lenses = LensConfig.autoAssign(
            listOf(sensor("0", 24f, public = true), sensor("9", 72f, raw = false))
        )
        assertEquals(listOf("1x"), lenses.map { it.label })
    }

    @Test
    fun hiddenLensStaysHidden() {
        val lenses = LensConfig.autoAssign(s23, hiddenKeys = setOf("cam_1_selfie"))
        assertEquals(false, lenses.first { it.label == "Selfie" }.enabled)
    }

    @Test
    fun farReportingLensUsesClosestValueReportedByThePhone() {
        val tele = sensor("52", 70f).copy(minFocusDpt = 2.5f)
        val main = sensor("0", 23f, public = true).copy(minFocusDpt = 11.1f)
        val uw = sensor("2", 13f, public = true).copy(minFocusDpt = 0f)
        val lenses = LensConfig.autoAssign(listOf(main, uw, tele))

        // The main lens reports 11.1 dpt (9 cm), without any constant in the code
        assertEquals(9, lenses.first { it.label == "3x" }.closeFocusCm)
        assertNull(lenses.first { it.label == "1x" }.closeFocusCm)
        assertNull(lenses.first { it.label == "UW" }.closeFocusCm)
    }

    @Test
    fun uncalibratedSensorsKeepTheirOwnRange() {
        // Motorola: UW reports 40 dpt, but uncalibrated numbers can't be transferred to other lenses
        val main = sensor("0", 24f, public = true).copy(minFocusDpt = 10f, hasRealDistances = false)
        val uw = sensor("2", 13f, public = true).copy(minFocusDpt = 40f, hasRealDistances = false)
        val tele = sensor("3", 72f, public = true).copy(minFocusDpt = 5f, hasRealDistances = false)

        val lenses = LensConfig.autoAssign(listOf(main, uw, tele))

        lenses.forEach { assertNull(it.closeFocusCm) }
    }

    @Test
    fun labelsComeFromRatioToMainLens() {
        assertEquals("UW", LensConfig.labelForRatio(0.6f))
        assertEquals("1x", LensConfig.labelForRatio(1f))
        assertEquals("2x", LensConfig.labelForRatio(2.2f))
        assertEquals("3x", LensConfig.labelForRatio(3f))
        assertEquals("5x", LensConfig.labelForRatio(4.8f))
    }

    @Test
    fun closeFocusOverrideWinsOverSensor() {
        assertEquals(2.5f, LensConfig.closeFocusDiopters(null, 2.5f), 0.0001f)
        assertEquals(100f / 15, LensConfig.closeFocusDiopters(15, 2.5f), 0.0001f)
    }

    @Test
    fun equivalentFocalUsesSensorSize() {
        // A sensor with a 10 mm diagonal and a 5 mm focal length = 21.6 mm full-frame equivalent
        assertEquals(21.6f, LensConfig.equivalentFocalMm(5f, 8f, 6f), 0.1f)
    }

    // The phone reports 20 % more than reality: 9.5 cm, 30 cm and 1 m
    private val calibration = listOf(
        FocusCalPoint(reportedDpt = 12.6f, realDpt = 100f / 9.5f),
        FocusCalPoint(reportedDpt = 4.0f, realDpt = 100f / 30f),
        FocusCalPoint(reportedDpt = 1.2f, realDpt = 1f)
    )

    @Test
    fun calibrationMapsPhoneValuesToRealDistances() {
        assertEquals(1f, LensConfig.calibratedDiopters(calibration, 1.2f), 0.0001f)
        assertEquals(100f / 30f, LensConfig.calibratedDiopters(calibration, 4.0f), 0.0001f)
        // Linear between points
        assertEquals((1f + 100f / 30f) / 2f, LensConfig.calibratedDiopters(calibration, 2.6f), 0.0001f)
        // Beyond the farthest point towards the phone's infinity
        assertEquals(0f, LensConfig.calibratedDiopters(calibration, 0f), 0.0001f)
        assertEquals(0.5f, LensConfig.calibratedDiopters(calibration, 0.6f), 0.0001f)
    }

    @Test
    fun twoNearPointsDoNotBreakFarDistances() {
        // Real 1x calibration from the phone: 6.5 cm and 30 cm. Extending the near segment gave about 1 m for 4 m.
        val near = listOf(FocusCalPoint(20.02f, 100f / 6.5f), FocusCalPoint(3.268f, 100f / 30f))
        val at4m = LensConfig.calibratedDiopters(near, 0.25f)
        assertEquals(0.255f, at4m, 0.01f)
        assertEquals(0f, LensConfig.calibratedDiopters(near, 0f), 0.0001f)
    }

    @Test
    fun calibrationInverseReturnsPhoneValue() {
        for (reported in listOf(0.5f, 1.2f, 3f, 8f, 12.6f)) {
            val real = LensConfig.calibratedDiopters(calibration, reported)
            assertEquals(reported, LensConfig.reportedDiopters(calibration, real), 0.001f)
        }
    }

    @Test
    fun calibrationWithoutPointsKeepsPhoneValues() {
        assertEquals(2.5f, LensConfig.calibratedDiopters(emptyList(), 2.5f), 0.0001f)
        // A single point: ratio through zero
        val single = listOf(FocusCalPoint(reportedDpt = 4f, realDpt = 2f))
        assertEquals(1f, LensConfig.calibratedDiopters(single, 2f), 0.0001f)
    }

    @Test
    fun inconsistentCalibrationIsRejected() {
        assertTrue(LensConfig.isCalibrationConsistent(calibration))
        val swapped = listOf(FocusCalPoint(4f, 1f), FocusCalPoint(1.2f, 100f / 30f))
        assertFalse(LensConfig.isCalibrationConsistent(swapped))
    }
}
