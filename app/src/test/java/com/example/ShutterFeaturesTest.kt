package com.example

import com.example.camera.CameraUtils
import com.example.camera.SelfTimer
import org.junit.Assert.assertEquals
import org.junit.Test

class ShutterFeaturesTest {

    @Test
    fun selfTimerCyclesThroughAllValues() {
        val seen = mutableListOf(SelfTimer.OFF)
        repeat(5) { seen.add(seen.last().next()) }
        assertEquals(
            listOf(SelfTimer.OFF, SelfTimer.CUSTOM, SelfTimer.S2, SelfTimer.S5, SelfTimer.S10, SelfTimer.OFF),
            seen
        )
    }

    @Test
    fun selfTimerSeconds() {
        assertEquals(0, SelfTimer.OFF.seconds(12))
        assertEquals(12, SelfTimer.CUSTOM.seconds(12))
        assertEquals(60, SelfTimer.CUSTOM.seconds(99))
        assertEquals(2, SelfTimer.S2.seconds(12))
        assertEquals(5, SelfTimer.S5.seconds(12))
        assertEquals(10, SelfTimer.S10.seconds(12))
    }

    @Test
    fun focusDistanceFormatting() {
        // Kalibrácia: 0 = nekalibrovaný, 1 = odhad, 2 = kalibrovaný
        assertEquals("80 mm", CameraUtils.formatFocusDistance(12.5f, 2))
        assertEquals("~45 cm", CameraUtils.formatFocusDistance(1f / 0.45f, 1))
        assertEquals("≈85 mm", CameraUtils.formatFocusDistance(1f / 0.085f, 0))
        assertEquals("≈16 cm", CameraUtils.formatFocusDistance(1f / 0.16f, 0))
        assertEquals("≈2.00 m", CameraUtils.formatFocusDistance(0.5f, 0))
        assertEquals("∞", CameraUtils.formatFocusDistance(0f, 0))
    }

    @Test
    fun focusBracketMainLens() {
        // 1x: stred 1 dpt (1 m), krok 0.30 dpt, najbližšie ostrenie 10 dpt
        val (near, mid, far) = CameraUtils.focusBracketDistances(1.0f, 0.30f, 10f)
        assertEquals(1.30f, near, 0.0001f)
        assertEquals(1.00f, mid, 0.0001f)
        assertEquals(0.70f, far, 0.0001f)
    }

    @Test
    fun focusBracketTeleStopsAtMinimumDistance() {
        // 3x: stred tesne pri limite 40,1 cm (2.494 dpt) – bližšia snímka sa nesmie dostať pod limit
        val max = 1f / 0.401f
        val (near, mid, far) = CameraUtils.focusBracketDistances(2.45f, 0.10f, max)
        assertEquals(max, near, 0.0001f)
        assertEquals(2.45f, mid, 0.0001f)
        assertEquals(2.35f, far, 0.0001f)
    }

    @Test
    fun focusBracketFarStopsAtInfinity() {
        val (near, mid, far) = CameraUtils.focusBracketDistances(0.05f, 0.30f, 10f)
        assertEquals(0.35f, near, 0.0001f)
        assertEquals(0.05f, mid, 0.0001f)
        assertEquals(0f, far, 0.0001f)
    }

    @Test
    fun manualFocusRingIsFinerOnTeleAndFarAway() {
        // Široký objektív nablízku: pôvodný krok
        assertEquals(1f, CameraUtils.manualFocusStepScale(23f, 3f), 0.0001f)
        // Tele 66 mm nablízku: jemnejší podľa ohniska
        assertEquals(0.603f, CameraUtils.manualFocusStepScale(66f, 3f), 0.001f)
        // Nekonečno: 30 % kroku, tele ešte menej
        assertEquals(0.3f, CameraUtils.manualFocusStepScale(23f, 0f), 0.0001f)
        assertEquals(0.181f, CameraUtils.manualFocusStepScale(66f, 0f), 0.001f)
        // Ultraširoký nemá krok väčší než pôvodný
        assertEquals(1f, CameraUtils.manualFocusStepScale(14f, 3f), 0.0001f)
    }

    private fun shortcut(
        iso: Int?,
        evDiff: Double = 0.0,
        isManualExposure: Boolean = false,
        isEnabled: Boolean = true
    ) = CameraUtils.isLowLightShortcutNeeded(isEnabled, evDiff, -2.5f, iso, 800, isManualExposure)

    @Test
    fun lowLightShortcutFollowsIsoThresholdInAuto() {
        // Zámok expozície v Auto sa do pravidla nezapočítava, zamknuté ISO je stále v uiState.iso
        assertEquals(true, shortcut(iso = 800))
        assertEquals(true, shortcut(iso = 3200))
        assertEquals(false, shortcut(iso = 640))
        assertEquals(false, shortcut(iso = null))
    }

    @Test
    fun lowLightShortcutIgnoresIsoThresholdWithManualExposure() {
        assertEquals(false, shortcut(iso = 3200, isManualExposure = true))
        assertEquals(true, shortcut(iso = 100, evDiff = -2.5, isManualExposure = true))
    }

    @Test
    fun lowLightShortcutFollowsEvThresholdAndSwitch() {
        assertEquals(true, shortcut(iso = 100, evDiff = -3.0))
        assertEquals(false, shortcut(iso = 100, evDiff = -2.4))
        assertEquals(false, shortcut(iso = 3200, evDiff = -3.0, isEnabled = false))
    }
}
