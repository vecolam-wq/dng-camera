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
import com.example.model.CameraSensorInfo
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Simulácia expozície fotky v hľadáčiku aj v lupe. Automatika telefónu náhľad zosvetľuje, stláča svetlá (HDR)
 * a vyrovnáva tmavé rohy; pri ručných hodnotách (zámok) a na fotke nič z toho nie je. Simulácia preto:
 *  1. posunie expozíciu v lineárnom svetle (sRGB -> lineárne × 2^EV -> sRGB),
 *  2. ak je objektív kalibrovaný, prevedie jas tónovou krivkou zmeranou zhodou histogramov náhľadu v automatike
 *     a pri zámku (kontrast, svetlá, tiene),
 *  3. stmaví rohy o [vignetteEv] × r² (r = 0 v strede, 1 v rohu).
 * Od Androidu 13 shaderom, na starších telefónoch približne násobením jasu bez krivky a rohov.
 */
object ExposureSimulation {
    /** Počet bodov tónovej krivky (rovnomerne v jase 0..1). */
    const val CURVE_POINTS = 33

    private const val SHADER = """
uniform shader content;
uniform float gain;
uniform float vignette;
uniform float2 center;
uniform float invRadius2;
uniform float useCurve;
uniform float curve[33];
float toLinear1(float c) { return c <= 0.04045 ? c / 12.92 : pow((c + 0.055) / 1.055, 2.4); }
float toSrgb1(float l) { return l <= 0.0031308 ? l * 12.92 : 1.055 * pow(l, 1.0 / 2.4) - 0.055; }
float curveAt(float x) {
    float p = clamp(x, 0.0, 1.0) * 32.0;
    float y = curve[32];
    for (int i = 0; i < 32; i++) {
        if (p < float(i + 1)) {
            y = mix(curve[i], curve[i + 1], p - float(i));
            break;
        }
    }
    return y;
}
half4 main(float2 p) {
    half4 c = content.eval(p);
    float3 lin = float3(toLinear1(c.r), toLinear1(c.g), toLinear1(c.b));
    float2 d = p - center;
    float r2 = dot(d, d) * invRadius2;
    float y0 = max(dot(lin, float3(0.2126, 0.7152, 0.0722)), 1e-5);
    // Takmer biele miesta sú v skutočnosti prepálené a rohy ich nestmavia (na fotke ostanú biele)
    float protect = smoothstep(0.75, 0.95, toSrgb1(y0));
    float g = gain * mix(exp2(vignette * r2), 1.0, protect);
    float yShift = min(y0 * g, 1.0);
    float yOut = yShift;
    if (useCurve > 0.5) yOut = toLinear1(curveAt(toSrgb1(yShift)));
    float3 o = clamp(lin * (yOut / y0), 0.0, 1.0);
    return half4(half(toSrgb1(o.r)), half(toSrgb1(o.g)), half(toSrgb1(o.b)), c.a);
}
"""

    /** Rozsah sily simulácie pre slider a kalibráciu (1 = fyzikálne presne). */
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 3f

    /** Bez kalibrácie: posun stredu o odchýlku [evDiff] (sila [scale] pod nulou, stály posun [offsetEv]). */
    fun viewfinderEv(evDiff: Float, scale: Float, offsetEv: Float): Float =
        (if (evDiff < 0f) evDiff * scale else evDiff) + offsetEv

    /**
     * Posun expozície pre objektív: s krivkou iba rozdiel od odchýlky pri kalibrácii (zvyšok obsahuje krivka),
     * bez nej posun podľa [viewfinderEv].
     */
    fun shiftEv(evDiff: Float, lens: CameraSensorInfo?): Float {
        if (lens == null) return evDiff
        val calEv = lens.exposureSimCalEv
        return if (lens.exposureSimCurve != null && calEv != null) {
            val delta = evDiff - calEv
            if (delta < 0f) delta * lens.exposureSimScale else delta
        } else {
            viewfinderEv(evDiff, lens.exposureSimScale, lens.exposureSimOffsetEv)
        }
    }

    /** r² bodu (x, y) v obraze w × h: 0 v strede, 1 v rohu. */
    fun radius2(x: Float, y: Float, w: Float, h: Float): Float {
        val dx = x - w / 2f
        val dy = y - h / 2f
        val r2 = (w / 2f) * (w / 2f) + (h / 2f) * (h / 2f)
        return if (r2 > 0f) (dx * dx + dy * dy) / r2 else 0f
    }

    data class Calibration(val scale: Float, val curve: FloatArray, val calEv: Float, val details: String = "")

    /**
     * Kalibrácia z troch náhľadov tej istej scény (stred obrazu, aby rohy neskreslili histogram): [auto]
     * v automatike, [atPhoto] pri zámku s hodnotami fotky (odchýlka [photoEv] od merania) a [darker] o [stepEv] EV
     * tmavšie. Tónová krivka vznikne zhodou histogramov (rovnaký percentil jasu v automatike -> pri zámku), sila
     * z kroku [darker].
     */
    fun calibrate(auto: Bitmap, atPhoto: Bitmap, darker: Bitmap, photoEv: Float, stepEv: Float): Calibration {
        val autoLuma = centerLuma(auto)
        val photoLuma = centerLuma(atPhoto)
        val darkerLuma = centerLuma(darker)
        val curve = matchHistograms(autoLuma, photoLuma)

        // Sila: krivka po posune o -stepEv × sila má dať histogram tmavšieho kroku
        val probe = floatArrayOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f)
        val autoPct = FloatArray(probe.size) { quantile(autoLuma, probe[it]) }
        val darkerPct = FloatArray(probe.size) { quantile(darkerLuma, probe[it]) }
        var bestScale = 1f
        var bestError = Float.MAX_VALUE
        var s = MIN_SCALE
        while (s <= MAX_SCALE + 1e-3f) {
            val gain = 2f.pow(-stepEv * s)
            var error = 0f
            for (k in probe.indices) {
                val shifted = toSrgb((toLinear(autoPct[k]) * gain).coerceIn(0f, 1f))
                error += abs(curveAt(curve, shifted) - darkerPct[k])
            }
            if (error < bestError) {
                bestError = error
                bestScale = s
            }
            s += 0.05f
        }
        fun f(a: FloatArray) = a.joinToString("/") { String.format(java.util.Locale.US, "%.2f", it) }
        val details = String.format(
            java.util.Locale.US, "luma 10/25/50/75/90%%: auto %s, photo values (%+.1f EV) %s, -%.0f EV more %s; curve %s",
            f(autoPct), photoEv, f(FloatArray(probe.size) { quantile(photoLuma, probe[it]) }), stepEv, f(darkerPct),
            f(FloatArray(9) { curve[it * 4] })
        )
        return Calibration(bestScale, curve, photoEv, details)
    }

    /** Krivka: jas v automatike -> jas pri zámku s rovnakým percentilom (monotónna). */
    private fun matchHistograms(from: FloatArray, to: FloatArray): FloatArray {
        val curve = FloatArray(CURVE_POINTS)
        var index = 0
        for (k in 0 until CURVE_POINTS) {
            val x = k / (CURVE_POINTS - 1f)
            while (index < from.size && from[index] <= x) index++
            val fraction = index / from.size.toFloat()
            curve[k] = quantile(to, fraction.coerceIn(0f, 1f))
        }
        for (k in 1 until CURVE_POINTS) if (curve[k] < curve[k - 1]) curve[k] = curve[k - 1]
        return curve
    }

    private fun curveAt(curve: FloatArray, x: Float): Float {
        val p = x.coerceIn(0f, 1f) * (CURVE_POINTS - 1)
        val i = p.toInt().coerceAtMost(CURVE_POINTS - 2)
        return curve[i] + (curve[i + 1] - curve[i]) * (p - i)
    }

    /** Zoradený jas stredu obrazu (r² < 0,25). */
    private fun centerLuma(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = ArrayList<Float>(pixels.size)
        for (y in 0 until h) for (x in 0 until w) {
            if (radius2(x + 0.5f, y + 0.5f, w.toFloat(), h.toFloat()) >= 0.25f) continue
            val c = pixels[y * w + x]
            luma.add((0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f)
        }
        val sorted = luma.toFloatArray()
        sorted.sort()
        return sorted
    }

    private fun quantile(sorted: FloatArray, q: Float): Float =
        if (sorted.isEmpty()) q else sorted[((sorted.size - 1) * q.coerceIn(0f, 1f)).roundToInt()]

    private fun toLinear(c: Float) = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    private fun toSrgb(l: Float) = if (l <= 0.0031308f) l * 12.92f else 1.055f * l.pow(1f / 2.4f) - 0.055f

    private fun isActive(ev: Float, vignetteEv: Float, curve: FloatArray?) =
        abs(ev) >= 0.05f || abs(vignetteEv) >= 0.05f || curve != null

    /** Každý pohľad potrebuje vlastný shader: hodnoty sa zapisujú do inštancie. */
    @Suppress("NewApi")
    private fun effect(ev: Float, vignetteEv: Float, width: Float, height: Float, curve: FloatArray?): RenderEffect {
        val shader = RuntimeShader(SHADER)
        shader.setFloatUniform("gain", 2.0.pow(ev.toDouble()).toFloat())
        shader.setFloatUniform("vignette", vignetteEv)
        shader.setFloatUniform("center", width / 2f, height / 2f)
        val radius2 = (width / 2f) * (width / 2f) + (height / 2f) * (height / 2f)
        shader.setFloatUniform("invRadius2", if (radius2 > 0f) 1f / radius2 else 0f)
        shader.setFloatUniform("useCurve", if (curve != null) 1f else 0f)
        shader.setFloatUniform("curve", curve ?: FloatArray(CURVE_POINTS) { it / (CURVE_POINTS - 1f) })
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }

    private fun approximatePaint(ev: Float): Paint {
        val gain = 2.0.pow(ev / 2.2).toFloat()
        return Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(gain, gain, gain, 1f) }) }
    }

    /** Hľadáčik (TextureView): posun [ev], rohy [vignetteEv] × r², tónová krivka [curve] (null = bez nej). */
    fun applyToView(view: TextureView, ev: Float, vignetteEv: Float, curve: FloatArray?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            view.setRenderEffect(
                if (isActive(ev, vignetteEv, curve)) effect(ev, vignetteEv, view.width.toFloat(), view.height.toFloat(), curve) else null
            )
        } else {
            view.setLayerPaint(if (abs(ev) >= 0.05f) approximatePaint(ev) else null)
        }
    }

    /**
     * Lupa (Compose): rovnaký prepočet ako hľadáčik, rohy podľa miesta lupy sú už v [ev]. Lupa sa prekresľuje
     * každým snímkom, efekt sa preto pamätá a vytvára iba pri zmene. Na starších Androidoch sa lupa nemení.
     */
    @Composable
    fun Modifier.exposureSimulation(ev: Float, curve: FloatArray?): Modifier {
        if (!isActive(ev, 0f, curve) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
        val step = (ev * 50f).roundToInt()
        val composeEffect = remember(step, curve) { effect(step / 50f, 0f, 0f, 0f, curve).asComposeRenderEffect() }
        return this.graphicsLayer { renderEffect = composeEffect }
    }
}
