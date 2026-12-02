package com.vecolam.dngcamera

import android.content.Context
import android.graphics.Rect
import android.util.Size
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.vecolam.dngcamera.camera.CameraUiState
import com.vecolam.dngcamera.camera.CameraUtils
import com.vecolam.dngcamera.camera.SliderMode
import com.vecolam.dngcamera.data.CameraPreferences
import com.vecolam.dngcamera.model.CameraSensorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun readStringFromContext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("DNG Camera", appName)
    }

    @Test
    fun testCameraPreferencesPersistence() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CameraPreferences(context)
        prefs.setLastCameraId("cam_3_tele_3x")
        assertEquals("cam_3_tele_3x", prefs.getLastCameraId())
    }

    @Test
    fun testMeteringRectangleCalculation() {
        val activeArray = Rect(0, 0, 4000, 3000)
        val rect = CameraUtils.calculateMeteringRectangle(
            touchX = 500f,
            touchY = 1000f,
            viewWidth = 1080,
            viewHeight = 2400,
            activeArray = activeArray,
            sensorOrientation = 90
        )
        assertNotNull(rect)
        assertTrue(rect.rect.width() > 0)
        assertTrue(rect.rect.height() > 0)
    }

    @Test
    fun tapInCornerHitsSameSensorCornerInEveryPhonePosition() {
        val active = Rect(0, 0, 4000, 3000)
        fun center(rotation: Int, x: Float, y: Float, w: Int, h: Int): Pair<Int, Int> {
            val r = CameraUtils.calculateMeteringRectangle(x, y, w, h, active, 90, displayRotationDegrees = rotation).rect
            return Pair(r.centerX(), r.centerY())
        }
        // Portrait: the vertical image axis is the sensor's long axis
        val upright = center(0, 270f, 300f, 1080, 1200)
        assertEquals(1000, upright.first)
        assertEquals(2250, upright.second)
        // Landscape (rotation 90°): the image is not rotated relative to the sensor
        val landscape = center(90, 300f, 100f, 1200, 900)
        assertEquals(1000, landscape.first)
        assertEquals(333, landscape.second)
        // Reverse landscape (270°): the same point on the display is at the opposite end of the sensor
        val reverse = center(270, 300f, 100f, 1200, 900)
        assertEquals(3000, reverse.first)
        assertEquals(2666, reverse.second)
        // Upside down (180°): the opposite corner than in portrait
        val portrait = center(0, 270f, 300f, 1080, 1200)
        val upsideDown = center(180, 270f, 300f, 1080, 1200)
        assertEquals(4000 - portrait.first, upsideDown.first)
        assertEquals(3000 - portrait.second, upsideDown.second)
    }

    @Test
    fun testExposureFormatting() {
        val shutterFraction = CameraUtils.formatExposureSeconds(8_000_000L) // 1/125s
        assertEquals("1/125s", shutterFraction)

        val pointSevenSec = CameraUtils.formatExposureSeconds(700_000_000L) // 0.7s
        assertEquals("0.7s", pointSevenSec)

        val twoSec = CameraUtils.formatExposureSeconds(2_000_000_000L) // 2s
        assertEquals("2s", twoSec)

        val tenSec = CameraUtils.formatExposureSeconds(10_000_000_000L) // 10s
        assertEquals("10s", tenSec)

        val thirtySec = CameraUtils.formatExposureSeconds(30_000_000_000L) // 30s
        assertEquals("30s", thirtySec)
    }

    @Test
    fun testLandscapePhotoRotationCalculation() {
        // For the back camera with a 90° sensor:
        // Portrait (0°): (90 + 0) % 360 = 90°
        val sensorOrientation = 90
        val portrait = (sensorOrientation + 0) % 360
        assertEquals(90, portrait)

        // Landscape left (270°): (90 + 270) % 360 = 0° (upright photo, not 180° upside down!)
        val landscapeLeft = (sensorOrientation + 270) % 360
        assertEquals(0, landscapeLeft)

        // Landscape vpravo (90°): (90 + 90) % 360 = 180°
        val landscapeRight = (sensorOrientation + 90) % 360
        assertEquals(180, landscapeRight)
    }

    @Test
    fun testManualIsoAndShutterSpeedControls() {
        var state = CameraUiState(iso = 100, exposureTimeFormatted = "1/125s")
        assertFalse(state.isIsoLocked)
        assertFalse(state.isExposureTimeLocked)
        assertNull(state.manualIso)
        assertNull(state.manualExposureTimeNs)

        // Set manual ISO (e.g. 400 via the slider)
        state = state.copy(manualIso = 400)
        assertTrue(state.isIsoLocked)
        assertEquals(400, state.manualIso)

        // Set a long exposure time (10 seconds)
        state = state.copy(manualExposureTimeNs = 10_000_000_000L)
        assertTrue(state.isExposureTimeLocked)
        assertEquals(10_000_000_000L, state.manualExposureTimeNs)

        // Unlock ISO by long-pressing the ISO LOCK badge
        state = state.copy(manualIso = null)
        assertFalse(state.isIsoLocked)
        assertNull(state.manualIso)
        // The time stays locked
        assertTrue(state.isExposureTimeLocked)

        // Unlock the time by long-pressing the time badge
        state = state.copy(manualExposureTimeNs = null)
        assertFalse(state.isExposureTimeLocked)
        assertNull(state.manualExposureTimeNs)
    }

    @Test
    fun testCameraSensorInfoTelephotoProperties() {
        val teleLens = CameraSensorInfo(
            id = "3",
            label = "3x",
            focalLength = 7.0f,
            isFrontFacing = false,
            rawSize = Size(4000, 3000),
            supportsRaw = true,
            isPhysical = true,
            physicalCameraId = "3",
            logicalParentId = "0",
            zoomRatio = 3.0f,
            details = "ID 3 • 7.0mm • 3x Optical telephoto"
        )

        assertEquals("3", teleLens.id)
        assertEquals("3x", teleLens.label)
        assertEquals(3.0f, teleLens.zoomRatio, 0.01f)
        assertEquals("0", teleLens.logicalParentId)
        assertTrue(teleLens.isPhysical)
    }

    @Test
    fun testAeAfLockIndependentFromIso() {
        // State 0: no tap - full auto
        var state = CameraUiState(iso = 200, exposureTimeFormatted = "1/250s")
        assertFalse(state.isAeLocked)
        assertFalse(state.isAfLocked)
        assertFalse(state.showFocusRing)
        assertNull(state.focusPoint)

        // A long press locks AF and AE, but does NOT lock manual ISO (the ISO lock is separate)
        state = state.copy(
            focusPoint = Offset(150f, 250f),
            showFocusRing = true,
            isAeLocked = true,
            isAfLocked = true
        )
        assertTrue(state.isAeLocked)
        assertTrue(state.isAfLocked)
        assertFalse(state.isIsoLocked) // ISO is NOT tied to the long press!

        // A short tap with AE locked refocuses
        state = state.copy(
            focusPoint = Offset(300f, 400f),
            showFocusRing = true,
            isAfLocked = false
        )
        assertTrue(state.isAeLocked)
        assertFalse(state.isAfLocked)

        // A new long press elsewhere replaces the lock
        state = state.copy(
            focusPoint = Offset(450f, 600f),
            showFocusRing = true,
            isAeLocked = true,
            isAfLocked = true
        )
        assertTrue(state.isAeLocked)
        assertTrue(state.isAfLocked)

        // Odomknutie AE locku
        state = state.copy(
            isAeLocked = false,
            isAfLocked = false,
            showFocusRing = false,
            focusPoint = null
        )
        assertFalse(state.isAeLocked)
        assertFalse(state.isAfLocked)
    }

    @Test
    fun testFocusRingBecomesGreenWhenFocusedAndLockLabels() {
        var state = CameraUiState()
        assertFalse(state.isFocused)

        // Focus is confirmed by the green ring
        state = state.copy(showFocusRing = true, isFocused = true)
        assertTrue(state.isFocused)
        assertTrue(state.showFocusRing)

        // Check that an ISO lock without a value correctly indicates the locked state
        state = state.copy(manualIso = 400)
        assertTrue(state.isIsoLocked)
        // Odomknutie
        state = state.copy(manualIso = null)
        assertFalse(state.isIsoLocked)
    }

    @Test
    fun testLimitsProfilesJsonManagement() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CameraPreferences(context)

        // Reset
        prefs.resetAllLensLimits(listOf("cam_0_wide", "cam_3_tele"))

        // Set limits for 2 lenses
        prefs.setMaxAutoIso("cam_0_wide", 800)
        prefs.setAntiBlurMinShutterSpeed("cam_0_wide", 8_000_000L) // 1/125s
        prefs.setMaxAutoIso("cam_3_tele", 1600)
        prefs.setAntiBlurMinShutterSpeed("cam_3_tele", 4_000_000L) // 1/250s

        // Save the profile
        val limitsMap = mapOf(
            "cam_0_wide" to com.vecolam.dngcamera.data.LensLimitItem("cam_0_wide", 800, 8_000_000L),
            "cam_3_tele" to com.vecolam.dngcamera.data.LensLimitItem("cam_3_tele", 1600, 4_000_000L)
        )
        val profile = com.vecolam.dngcamera.data.LimitsProfile("Night photography", System.currentTimeMillis(), limitsMap)
        prefs.saveProfile(profile)

        val saved = prefs.getProfiles()
        assertEquals(1, saved.size)
        assertEquals("Night photography", saved[0].name)
        assertEquals("Night photography", prefs.getActiveProfileName())

        // Change the preferences to other values
        prefs.setMaxAutoIso("cam_0_wide", 3200)
        assertEquals(3200, prefs.getMaxAutoIso("cam_0_wide"))

        // Load the profile back
        val loaded = saved.find { it.name == "Night photography" }
        assertNotNull(loaded)
        for ((key, item) in loaded!!.limits) {
            prefs.setMaxAutoIso(key, item.maxAutoIso)
            prefs.setAntiBlurMinShutterSpeed(key, item.antiBlurMinShutterNs)
        }
        assertEquals(800, prefs.getMaxAutoIso("cam_0_wide"))
        assertEquals(8_000_000L, prefs.getAntiBlurMinShutterSpeed("cam_0_wide"))

        // Zmazanie profilu
        prefs.deleteProfile("Night photography")
        assertTrue(prefs.getProfiles().isEmpty())
        assertNull(prefs.getActiveProfileName())
    }

    @Test
    fun testLensSwitchPreservesManualSettingsAndResetsLock() {
        val wideLens = CameraSensorInfo(
            id = "0",
            label = "1x",
            focalLength = 5.4f,
            isFrontFacing = false,
            rawSize = Size(4000, 3000),
            uniqueKey = "cam_0_wide"
        )
        val teleLens = CameraSensorInfo(
            id = "3",
            label = "3x",
            focalLength = 7.0f,
            isFrontFacing = false,
            rawSize = Size(4000, 3000),
            uniqueKey = "cam_3_tele"
        )

        // Set manual ISO 400 and exposure time 1/60s + AE lock on 1x
        var state = CameraUiState(
            selectedLens = wideLens,
            manualIso = 400,
            manualExposureTimeNs = 16_666_667L,
            isAeLocked = true,
            isAfLocked = true
        )

        // Simulate switching the lens to 3x:
        // The AE/AF lock is reset, but manual ISO and time stay remembered
        val curManualIso = state.manualIso
        val curManualExp = state.manualExposureTimeNs
        state = state.copy(
            selectedLens = teleLens,
            isAeLocked = false,
            isAfLocked = false,
            manualIso = curManualIso,
            manualExposureTimeNs = curManualExp
        )

        assertEquals("3x", state.selectedLens?.label)
        assertFalse(state.isAeLocked)
        assertFalse(state.isAfLocked)
        assertEquals(400, state.manualIso)
        assertEquals(16_666_667L, state.manualExposureTimeNs)
        assertTrue(state.isIsoLocked)
        assertTrue(state.isExposureTimeLocked)
    }

    @Test
    fun testManualSettingsIndependentFromLimits() {
        // The user has strict limits: Max Auto ISO 800, Anti-Blur 1/125s (8_000_000L)
        val state = CameraUiState(
            maxAutoIsoLimit = 800,
            antiBlurMinShutterSpeedNs = 8_000_000L,
            manualIso = 3200,                       // In manual the user can set even ISO 3200
            manualExposureTimeNs = 10_000_000_000L  // In manual even 10 seconds can be set
        )

        // Manual values are not clamped by the set limits
        assertEquals(3200, state.manualIso)
        assertEquals(10_000_000_000L, state.manualExposureTimeNs)
    }

    @Test
    fun testAeLockPreservesExactLockedExposure() {
        val state = CameraUiState(
            isAeLocked = true,
            lockedIso = 250,
            lockedExposureTimeNs = 20_000_000L // 1/50s
        )
        assertTrue(state.isAeLocked)
        assertEquals(250, state.lockedIso)
        assertEquals(20_000_000L, state.lockedExposureTimeNs)
    }
}
