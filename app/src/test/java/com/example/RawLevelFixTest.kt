package com.example

import com.example.data.RawLevelFix
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** Prepočet RAW úrovní: iba dáta, ktoré naozaj nesedia k metadátam (10-bit hlásené ako 12-bit). */
class RawLevelFixTest {

    private fun noise(center: Int, spread: Int, count: Int, max: Int, seed: Int = 1): IntArray {
        val r = Random(seed)
        return IntArray(count) { (center + r.nextInt(-spread, spread + 1)).coerceIn(0, max) }
    }

    @Test
    fun huaweiTenBitDataReportedAsTwelveBitIsScaled() {
        // Ako P30: čierna okolo 64, svetlá do 1023, metadáta 256 / 4095
        val sample = noise(64, 8, 5000, 1023) + noise(400, 300, 15000, 1023, seed = 2)
        assertEquals(4, RawLevelFix.scaleFor(sample, 256, 4095))
    }

    @Test
    fun darkTwelveBitPhotoIsNotScaled() {
        // Skutočný 12-bitový snímač v tme: všetko okolo čiernej 256, nič vysoko
        val sample = noise(256, 20, 20000, 4095) + noise(500, 100, 2000, 4095, seed = 3)
        assertEquals(1, RawLevelFix.scaleFor(sample, 256, 4095))
    }

    @Test
    fun normalTwelveBitPhotoIsNotScaled() {
        val sample = noise(256, 20, 3000, 4095) + noise(2000, 1900, 17000, 4095, seed = 4)
        assertEquals(1, RawLevelFix.scaleFor(sample, 256, 4095))
    }

    @Test
    fun trueTenBitSensorIsNotScaled() {
        // S23 a pod.: čierna 64, biela 1023, aj tmavá fotka
        assertEquals(1, RawLevelFix.scaleFor(noise(64, 6, 20000, 1023), 64, 1023))
        assertEquals(1, RawLevelFix.scaleFor(noise(64, 6, 5000, 1023) + noise(600, 400, 15000, 1023, seed = 5), 64, 1023))
    }
}
