package com.vecolam.dngcamera

import com.vecolam.dngcamera.data.RawLevelFix
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** RAW level rescaling: only data that really doesn't match the metadata (10-bit reported as 12-bit). */
class RawLevelFixTest {

    private fun noise(center: Int, spread: Int, count: Int, max: Int, seed: Int = 1): IntArray {
        val r = Random(seed)
        return IntArray(count) { (center + r.nextInt(-spread, spread + 1)).coerceIn(0, max) }
    }

    @Test
    fun huaweiTenBitDataReportedAsTwelveBitIsScaled() {
        // As on the P30: black around 64, highlights up to 1023, metadata 256 / 4095
        val sample = noise(64, 8, 5000, 1023) + noise(400, 300, 15000, 1023, seed = 2)
        assertEquals(4, RawLevelFix.scaleFor(sample, 256, 4095))
    }

    @Test
    fun darkTwelveBitPhotoIsNotScaled() {
        // A real 12-bit sensor in the dark: everything around black 256, nothing high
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
        // S23 and similar: black 64, white 1023, even a dark photo
        assertEquals(1, RawLevelFix.scaleFor(noise(64, 6, 20000, 1023), 64, 1023))
        assertEquals(1, RawLevelFix.scaleFor(noise(64, 6, 5000, 1023) + noise(600, 400, 15000, 1023, seed = 5), 64, 1023))
    }
}
