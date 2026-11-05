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
 * Telefón v automatike vyrovnáva aj stmavenie okrajov (vinetáciu), pri ručných hodnotách nie; simulácia preto okraje
 * stmaví navyše o [vignetteEv] × r² (r = 0 v strede, 1 v rohu). Od Androidu 13 shaderom, na starších telefónoch
 * približne násobením zakódovaného jasu 2^(EV/2,2) bez vinetácie.
 */
object ExposureSimulation {
    private const val SHADER = """
uniform shader content;
uniform float gain;
uniform float vignette;
uniform float2 center;
uniform float invRadius2;
half3 toLinear(half3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, half3(2.4)), step(half3(0.04045), c));
}
half3 toSrgb(half3 l) {
    return mix(l * 12.92, 1.055 * pow(l, half3(1.0 / 2.4)) - 0.055, step(half3(0.0031308), l));
}
half4 main(float2 p) {
    half4 c = content.eval(p);
    float2 d = p - center;
    float r2 = dot(d, d) * invRadius2;
    half g = half(gain * exp2(vignette * r2));
    half3 l = clamp(toLinear(c.rgb) * g, half3(0.0), half3(1.0));
    return half4(toSrgb(l), c.a);
}
"""

    /** Rozsah sily simulácie pre slider a kalibráciu (1 = fyzikálne presne). */
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 3f

    /**
     * O koľko EV posunúť stred obrazu v automatike, aby zodpovedal fotke s odchýlkou [evDiff] od merania tak, ako ju
     * telefón ukazuje pri ručných hodnotách (zámok). Automatika telefónu náhľad navyše zosvetľuje aj pri rovnakom ISO
     * a čase; tento stály posun [offsetEv] z kalibrácie platí vždy, aj pri ±0 EV. Sila [scale] udáva, ako rýchlo
     * náhľad tmavne s podexpozíciou. Preexpozícia sa posúva presne o EV.
     */
    fun viewfinderEv(evDiff: Float, scale: Float, offsetEv: Float): Float =
        (if (evDiff < 0f) evDiff * scale else evDiff) + offsetEv

    /** r² bodu (x, y) v obraze w × h: 0 v strede, 1 v rohu. */
    fun radius2(x: Float, y: Float, w: Float, h: Float): Float {
        val dx = x - w / 2f
        val dy = y - h / 2f
        val r2 = (w / 2f) * (w / 2f) + (h / 2f) * (h / 2f)
        return if (r2 > 0f) (dx * dx + dy * dy) / r2 else 0f
    }

    data class Calibration(val scale: Float, val offsetEv: Float, val vignetteEv: Float, val details: String = "")

    /**
     * Kalibrácia z troch náhľadov tej istej scény: [auto] v automatike, [atPhoto] pri zámku s hodnotami fotky
     * (odchýlka [photoEv] od merania) a [darker] o [stepEv] EV tmavšie (kladné číslo). Hľadá sa posun, pri ktorom sa
     * stredné tóny (25., 50. a 75. percentil jasu) zhodujú so zámkom: silu a stály posun určí stred obrazu, vinetáciu
     * rozdiel okrajov oproti stredu. Prepočet je monotónny, percentily sa preto prepočítajú priamo.
     */
    fun calibrate(auto: Bitmap, atPhoto: Bitmap, darker: Bitmap, photoEv: Float, stepEv: Float): Calibration {
        val centerAuto = regionPercentiles(auto, center = true)
        val centerPhoto = regionPercentiles(atPhoto, center = true)
        val centerDarker = regionPercentiles(darker, center = true)
        val edgeAuto = regionPercentiles(auto, center = false)
        val edgePhoto = regionPercentiles(atPhoto, center = false)

        val atPhotoShift = bestShift(centerAuto.values, centerPhoto.values)
        val atDarkerShift = bestShift(centerAuto.values, centerDarker.values)
        val scale = ((atPhotoShift - atDarkerShift) / stepEv).coerceIn(MIN_SCALE, MAX_SCALE)
        // posun pri fotke = sila × odchýlka (pod nulou) + stály posun
        val offset = atPhotoShift - (if (photoEv < 0f) photoEv * scale else photoEv)
        val edgeShift = bestShift(edgeAuto.values, edgePhoto.values)
        val vignette = if (edgePhoto.meanRadius2 > 0.05f) ((edgeShift - atPhotoShift) / edgePhoto.meanRadius2).coerceIn(-4f, 0.5f) else 0f

        fun f(a: FloatArray) = a.joinToString("/") { String.format(java.util.Locale.US, "%.3f", it) }
        val details = String.format(
            java.util.Locale.US,
            "center luma 25/50/75%%: auto %s, photo values (%+.1f EV) %s, -%.0f EV more %s; edges auto %s, photo values %s; " +
                "shifts center %.2f / %.2f EV, edges %.2f EV",
            f(centerAuto.values), photoEv, f(centerPhoto.values), stepEv, f(centerDarker.values),
            f(edgeAuto.values), f(edgePhoto.values), atPhotoShift, atDarkerShift, edgeShift
        )
        return Calibration(scale, offset.coerceIn(-3f, 1f), vignette, details)
    }

    private class Region(val values: FloatArray, val meanRadius2: Float)

    private val QUANTILES = floatArrayOf(0.25f, 0.5f, 0.75f)

    /** Percentily jasu stredu (r² < 0,16) alebo okrajov (r² > 0,45). */
    private fun regionPercentiles(bitmap: Bitmap, center: Boolean): Region {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = ArrayList<Float>(pixels.size)
        var r2Sum = 0f
        for (y in 0 until h) for (x in 0 until w) {
            val r2 = radius2(x + 0.5f, y + 0.5f, w.toFloat(), h.toFloat())
            if (if (center) r2 >= 0.16f else r2 <= 0.45f) continue
            val c = pixels[y * w + x]
            luma.add((0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f)
            r2Sum += r2
        }
        if (luma.isEmpty()) return Region(FloatArray(QUANTILES.size), 0f)
        luma.sort()
        return Region(FloatArray(QUANTILES.size) { luma[((luma.size - 1) * QUANTILES[it]).toInt()] }, r2Sum / luma.size)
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

    private fun isActive(ev: Float, vignetteEv: Float) = abs(ev) >= 0.05f || abs(vignetteEv) >= 0.05f

    /** Každý pohľad potrebuje vlastný shader: hodnoty sa zapisujú do inštancie. */
    @Suppress("NewApi")
    private fun effect(ev: Float, vignetteEv: Float, width: Float, height: Float): RenderEffect {
        val shader = RuntimeShader(SHADER)
        shader.setFloatUniform("gain", 2.0.pow(ev.toDouble()).toFloat())
        shader.setFloatUniform("vignette", vignetteEv)
        shader.setFloatUniform("center", width / 2f, height / 2f)
        val radius2 = (width / 2f) * (width / 2f) + (height / 2f) * (height / 2f)
        shader.setFloatUniform("invRadius2", if (radius2 > 0f) 1f / radius2 else 0f)
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }

    private fun approximatePaint(ev: Float): Paint {
        val gain = 2.0.pow(ev / 2.2).toFloat()
        return Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(gain, gain, gain, 1f) }) }
    }

    /** Hľadáčik (TextureView): posun [ev] v strede, okraje navyše o [vignetteEv] × r². */
    fun applyToView(view: TextureView, ev: Float, vignetteEv: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            view.setRenderEffect(
                if (isActive(ev, vignetteEv)) effect(ev, vignetteEv, view.width.toFloat(), view.height.toFloat()) else null
            )
        } else {
            view.setLayerPaint(if (abs(ev) >= 0.05f) approximatePaint(ev) else null)
        }
    }

    /**
     * Lupa (Compose): rovnaký prepočet ako hľadáčik, vinetácia podľa miesta lupy je už v [ev]. Lupa sa prekresľuje
     * každým snímkom, efekt sa preto pamätá a vytvára iba pri zmene EV. Na starších Androidoch sa lupa nemení.
     */
    @Composable
    fun Modifier.exposureSimulation(ev: Float): Modifier {
        if (abs(ev) < 0.05f || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
        val step = (ev * 50f).roundToInt()
        val composeEffect = remember(step) { effect(step / 50f, 0f, 0f, 0f).asComposeRenderEffect() }
        return this.graphicsLayer { renderEffect = composeEffect }
    }
}
