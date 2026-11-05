package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Simulácia expozície fotky v hľadáčiku aj v lupe: obraz sa prevedie zo sRGB do lineárneho svetla, vynásobí 2^EV
 * a vráti do sRGB, pre každý bod zvlášť. Tak sa správa expozícia (tiene sčernejú, svetlá sa prepália), nie iba jas.
 * Od Androidu 13 shaderom, na starších telefónoch približne násobením zakódovaného jasu 2^(EV/2,2).
 */
object ExposureSimulation {
    private const val SHADER = """
uniform shader content;
uniform float gain;
half3 toLinear(half3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, half3(2.4)), step(half3(0.04045), c));
}
half3 toSrgb(half3 l) {
    return mix(l * 12.92, 1.055 * pow(l, half3(1.0 / 2.4)) - 0.055, step(half3(0.0031308), l));
}
half4 main(float2 p) {
    half4 c = content.eval(p);
    half3 l = clamp(toLinear(c.rgb) * half(gain), half3(0.0), half3(1.0));
    return half4(toSrgb(l), c.a);
}
"""

    /** Rozsah sily simulácie pre slider a kalibráciu (1 = fyzikálne presne). */
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 3f

    /**
     * O koľko EV posunúť obraz v automatike, aby zodpovedal fotke s odchýlkou [evDiff] od merania tak, ako ju telefón
     * ukazuje pri ručných hodnotách (zámok). Automatika telefónu náhľad navyše zosvetľuje aj pri rovnakom ISO a čase;
     * tento stály posun [offsetEv] z kalibrácie platí vždy, aj pri ±0 EV. Sila [scale] udáva, ako rýchlo náhľad tmavne
     * s podexpozíciou. Preexpozícia sa posúva presne o EV.
     */
    fun viewfinderEv(evDiff: Float, scale: Float, offsetEv: Float): Float =
        (if (evDiff < 0f) evDiff * scale else evDiff) + offsetEv

    data class Calibration(val scale: Float, val offsetEv: Float, val details: String = "")

    /**
     * Kalibrácia z troch náhľadov tej istej scény: [auto] v automatike, [atMeter] s ručnou expozíciou podľa merania
     * a [shifted] o [shiftEv] EV tmavšie (kladné číslo). Hľadá sa posun simulácie, pri ktorom sa stredné tóny (25., 50. a 75. percentil
     * jasu) zhodujú s ručným náhľadom. Prepočet je monotónny, percentily sa preto prepočítajú priamo.
     */
    fun calibrate(auto: Bitmap, atMeter: Bitmap, shifted: Bitmap, shiftEv: Float): Calibration {
        val base = percentiles(auto)
        val meterPct = percentiles(atMeter)
        val shiftedPct = percentiles(shifted)
        val offset = bestShift(base, meterPct)
        val atShift = bestShift(base, shiftedPct)
        val scale = ((offset - atShift) / shiftEv).coerceIn(MIN_SCALE, MAX_SCALE)
        fun f(a: FloatArray) = a.joinToString("/") { String.format(java.util.Locale.US, "%.3f", it) }
        val details = String.format(
            java.util.Locale.US, "luma 25/50/75%%: auto %s, at meter %s, -%.0f EV %s; fitted shifts %.2f and %.2f EV",
            f(base), f(meterPct), shiftEv, f(shiftedPct), offset, atShift
        )
        return Calibration(scale, offset.coerceIn(-1.5f, 1f), details)
    }

    private val QUANTILES = floatArrayOf(0.25f, 0.5f, 0.75f)

    private fun percentiles(bitmap: Bitmap): FloatArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val luma = FloatArray(pixels.size) { i ->
            val c = pixels[i]
            (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f
        }
        luma.sort()
        return FloatArray(QUANTILES.size) { luma[((luma.size - 1) * QUANTILES[it]).toInt()] }
    }

    private fun toLinear(c: Float) = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    private fun toSrgb(l: Float) = if (l <= 0.0031308f) l * 12.92f else 1.055f * l.pow(1f / 2.4f) - 0.055f

    private fun bestShift(base: FloatArray, target: FloatArray): Float {
        var best = 0f
        var bestError = Float.MAX_VALUE
        var shift = -12f
        while (shift <= 2f) {
            val gain = 2f.pow(shift)
            var error = 0f
            for (k in base.indices) error += abs(toSrgb((toLinear(base[k]) * gain).coerceIn(0f, 1f)) - target[k])
            if (error < bestError) {
                bestError = error
                best = shift
            }
            shift += 0.05f
        }
        return best
    }

    private fun isActive(ev: Float) = abs(ev) >= 0.05f

    /** Každý pohľad potrebuje vlastný shader: hodnota zisku sa zapisuje do inštancie. */
    @Suppress("NewApi")
    private fun effect(ev: Float): RenderEffect {
        val shader = RuntimeShader(SHADER)
        shader.setFloatUniform("gain", 2.0.pow(ev.toDouble()).toFloat())
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }

    private fun approximatePaint(ev: Float): Paint {
        val gain = 2.0.pow(ev / 2.2).toFloat()
        return Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(gain, gain, gain, 1f) }) }
    }

    /** Hľadáčik (TextureView). */
    fun applyToView(view: TextureView, ev: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            view.setRenderEffect(if (isActive(ev)) effect(ev) else null)
        } else {
            view.setLayerPaint(if (isActive(ev)) approximatePaint(ev) else null)
        }
    }

    /**
     * Lupa (Compose): rovnaký prepočet ako hľadáčik. Lupa sa prekresľuje každým snímkom, efekt sa preto pamätá
     * a vytvára iba pri zmene EV. Na starších Androidoch sa lupa nemení.
     */
    @Composable
    fun Modifier.exposureSimulation(ev: Float): Modifier {
        if (!isActive(ev) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
        val step = (ev * 50f).roundToInt()
        val composeEffect = remember(step) { effect(step / 50f).asComposeRenderEffect() }
        return this.graphicsLayer { renderEffect = composeEffect }
    }
}
