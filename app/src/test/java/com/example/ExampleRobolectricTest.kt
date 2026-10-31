package com.example

import android.content.Context
import android.graphics.Rect
import android.util.Size
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.example.camera.CameraUiState
import com.example.camera.CameraUtils
import com.example.camera.SliderMode
import com.example.data.CameraPreferences
import com.example.model.CameraSensorInfo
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
        assertEquals("PureRAW Camera", appName)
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
        // Na výšku: zvislá os obrazu je dlhá os snímača
        val upright = center(0, 270f, 300f, 1080, 1200)
        assertEquals(1000, upright.first)
        assertEquals(2250, upright.second)
        // Na šírku (rotácia 90°): obraz je voči snímaču neotočený
        val landscape = center(90, 300f, 100f, 1200, 900)
        assertEquals(1000, landscape.first)
        assertEquals(333, landscape.second)
        // Obrátená šírka (270°): ten istý bod na displeji je na opačnom konci snímača
        val reverse = center(270, 300f, 100f, 1200, 900)
        assertEquals(3000, reverse.first)
        assertEquals(2666, reverse.second)
        // Dolu hlavou (180°): opačný roh než na výšku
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
        // Pre zadnú kameru so senzorom 90°:
        // Portrét (0°): (90 + 0) % 360 = 90°
        val sensorOrientation = 90
        val portrait = (sensorOrientation + 0) % 360
        assertEquals(90, portrait)

        // Landscape vľavo (270°): (90 + 270) % 360 = 0° (vzpriamená fotografia, nie 180° dolu hlavou!)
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

        // Nastavenie manuálneho ISO (napr. 400 cez slider)
        state = state.copy(manualIso = 400)
        assertTrue(state.isIsoLocked)
        assertEquals(400, state.manualIso)

        // Nastavenie dlhého expozičného času (10 sekúnd)
        state = state.copy(manualExposureTimeNs = 10_000_000_000L)
        assertTrue(state.isExposureTimeLocked)
        assertEquals(10_000_000_000L, state.manualExposureTimeNs)

        // Odomknutie ISO dlhým podržaním odznaku ISO LOCK
        state = state.copy(manualIso = null)
        assertFalse(state.isIsoLocked)
        assertNull(state.manualIso)
        // Čas zostáva uzamknutý
        assertTrue(state.isExposureTimeLocked)

        // Odomknutie času dlhým podržaním odznaku času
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
            details = "ID 3 • 7.0mm • 3x Optický teleobjektív"
        )

        assertEquals("3", teleLens.id)
        assertEquals("3x", teleLens.label)
        assertEquals(3.0f, teleLens.zoomRatio, 0.01f)
        assertEquals("0", teleLens.logicalParentId)
        assertTrue(teleLens.isPhysical)
    }

    @Test
    fun testAeAfLockIndependentFromIso() {
        // Stav 0: Bez kliku - plná automatika
        var state = CameraUiState(iso = 200, exposureTimeFormatted = "1/250s")
        assertFalse(state.isAeLocked)
        assertFalse(state.isAfLocked)
        assertFalse(state.showFocusRing)
        assertNull(state.focusPoint)

        // Dlhý klik uzamkne AF aj AE, ale NEZAMKNE manuálne ISO (ISO lock je samostatný)
        state = state.copy(
            focusPoint = Offset(150f, 250f),
            showFocusRing = true,
            isAeLocked = true,
            isAfLocked = true
        )
        assertTrue(state.isAeLocked)
        assertTrue(state.isAfLocked)
        assertFalse(state.isIsoLocked) // ISO NIE JE naviazané na dlhý klik!

        // Krátky klik pri uzamknutom AE preostrí
        state = state.copy(
            focusPoint = Offset(300f, 400f),
            showFocusRing = true,
            isAfLocked = false
        )
        assertTrue(state.isAeLocked)
        assertFalse(state.isAfLocked)

        // Nové dlhé podržanie na inom mieste nahradí lock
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

        // Zaostrenie potvrdzuje zelený kruh
        state = state.copy(showFocusRing = true, isFocused = true)
        assertTrue(state.isFocused)
        assertTrue(state.showFocusRing)

        // Overenie, že ISO lock bez hodnoty správne indikuje zamknutý stav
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

        // Nastavíme limity pre 2 objektívy
        prefs.setMaxAutoIso("cam_0_wide", 800)
        prefs.setAntiBlurMinShutterSpeed("cam_0_wide", 8_000_000L) // 1/125s
        prefs.setMaxAutoIso("cam_3_tele", 1600)
        prefs.setAntiBlurMinShutterSpeed("cam_3_tele", 4_000_000L) // 1/250s

        // Uložíme profil
        val limitsMap = mapOf(
            "cam_0_wide" to com.example.data.LensLimitItem("cam_0_wide", 800, 8_000_000L),
            "cam_3_tele" to com.example.data.LensLimitItem("cam_3_tele", 1600, 4_000_000L)
        )
        val profile = com.example.data.LimitsProfile("Nočná fotografia", System.currentTimeMillis(), limitsMap)
        prefs.saveProfile(profile)

        val saved = prefs.getProfiles()
        assertEquals(1, saved.size)
        assertEquals("Nočná fotografia", saved[0].name)
        assertEquals("Nočná fotografia", prefs.getActiveProfileName())

        // Zmeníme preferencie na iné hodnoty
        prefs.setMaxAutoIso("cam_0_wide", 3200)
        assertEquals(3200, prefs.getMaxAutoIso("cam_0_wide"))

        // Načítame profil naspäť
        val loaded = saved.find { it.name == "Nočná fotografia" }
        assertNotNull(loaded)
        for ((key, item) in loaded!!.limits) {
            prefs.setMaxAutoIso(key, item.maxAutoIso)
            prefs.setAntiBlurMinShutterSpeed(key, item.antiBlurMinShutterNs)
        }
        assertEquals(800, prefs.getMaxAutoIso("cam_0_wide"))
        assertEquals(8_000_000L, prefs.getAntiBlurMinShutterSpeed("cam_0_wide"))

        // Zmazanie profilu
        prefs.deleteProfile("Nočná fotografia")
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

        // Nastavíme manuálne ISO 400 a expozičný čas 1/60s + AE lock na 1x
        var state = CameraUiState(
            selectedLens = wideLens,
            manualIso = 400,
            manualExposureTimeNs = 16_666_667L,
            isAeLocked = true,
            isAfLocked = true
        )

        // Simulácia prepnutia objektívu na 3x:
        // AE/AF lock sa zresetuje, ale manuálne ISO a čas ostávajú zapamätané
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
        // Používateľ má nastavené prísne limity: Max Auto ISO 800, Anti-Blur 1/125s (8_000_000L)
        val state = CameraUiState(
            maxAutoIsoLimit = 800,
            antiBlurMinShutterSpeedNs = 8_000_000L,
            manualIso = 3200,                       // V manuále si používateľ môže nastaviť aj ISO 3200
            manualExposureTimeNs = 10_000_000_000L  // V manuále si môže nastaviť aj 10 sekúnd
        )

        // Manuálne hodnoty nie sú orezané nastavenými limitmi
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
