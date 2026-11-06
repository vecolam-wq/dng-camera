package com.example

import android.graphics.Bitmap
import com.example.ui.components.ExposureSimulation
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.pow

/** Kalibrácia simulácie expozície musí z umelých náhľadov vrátiť známu silu a posun. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExposureSimulationTest {

    private fun toLinear(c: Float) = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    private fun toSrgb(l: Float) = if (l <= 0.0031308f) l * 12.92f else 1.055f * l.pow(1f / 2.4f) - 0.055f

    /** Šedý prechod od tmavej po svetlú, posunutý o [ev] v lineárnom svetle. */
    private fun gradient(ev: Float): Bitmap {
        val w = 100
        val h = 10
        val pixels = IntArray(w * h) { i ->
            val base = 0.05f + 0.9f * (i % w) / (w - 1f)
            val v = (toSrgb((toLinear(base) * 2f.pow(ev)).coerceIn(0f, 1f)) * 255f).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    @Test
    fun calibrationRecoversScaleAndOffset() {
        // Zámok: pri 0 EV o 0,5 EV tmavší, pri -2 EV o 2 × 1,5 + 0,5 = 3,5 EV tmavší
        // Zámok o 0,5 EV tmavší, o 2 EV menej ďalších 3 EV -> sila 1,5; krivka posunie stred o -0,5 EV
        val result = ExposureSimulation.calibrate(gradient(0f), gradient(-0.5f), gradient(-3.5f), 0f, 2f)
        assertEquals(1.5f, result.scale, 0.15f)
        val mid = result.curve[16]
        assertEquals(toSrgb(toLinear(0.5f) * 2f.pow(-0.5f)), mid, 0.03f)
    }

    @Test
    fun curveNeverLiftsBlackOrBrightensHighlights() {
        // Zámok svetlejší ako automatika v svetlách: krivka aj tak iba stmavuje, čierna ostane čierna
        val result = ExposureSimulation.calibrate(gradient(0f), gradient(0.5f), gradient(-1.5f), 0f, 2f)
        assertEquals(0f, result.curve[0], 0.001f)
        result.curve.forEachIndexed { k, y -> assert(y <= k / (result.curve.size - 1f) + 1e-4f) }
    }

    @Test
    fun calibrationAtUnderexposedPhotoValues() {
        // Fotka -1 EV: náhľad pri jej hodnotách 1 × 1,5 + 0,5 = 2 EV tmavší, o 2 EV menej ďalších 3 EV
        // (stred obrazu je stredne šedý, pri väčšej podexpozícii by 8-bitové hodnoty stratili presnosť)
        val result = ExposureSimulation.calibrate(gradient(0f), gradient(-2f), gradient(-5f), -1f, 2f)
        assertEquals(1.5f, result.scale, 0.15f)
        assertEquals(-1f, result.calEv, 0.001f)
    }

    @Test
    fun physicalViewIsExactShift() {
        val result = ExposureSimulation.calibrate(gradient(0f), gradient(0f), gradient(-2f), 0f, 2f)
        assertEquals(1f, result.scale, 0.1f)
        assertEquals(0.5f, result.curve[16], 0.03f)
        assertEquals(-3f, ExposureSimulation.viewfinderEv(-3f, 1f, 0f), 0.001f)
        assertEquals(-5f, ExposureSimulation.viewfinderEv(-3f, 1.5f, -0.5f), 0.001f)
    }
}
