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
 *     a pri zámku (kontrast). Krivka iba stmavuje: čiernu nezdvihne a svetlá nezosvetlí.
 * Farby sa škálujú spolu (rovnaký pomer pre R, G, B) a pri stmavení pomer nikdy neprekročí 1, takže tmavé pixely
 * sa nezosilnia (inak by šum v modrom kanáli zafarbil čiernu) a nič sa neoreže.
 * Od Androidu 13 shaderom, na starších telefónoch približne násobením jasu bez krivky.
 */
object ExposureSimulation {
    /** Počet bodov tónovej krivky (rovnomerne v jase 0..1). */
    const val CURVE_POINTS = 33

    private const val SHADER = """
uniform shader content;
uniform float gain;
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
    float y0 = max(dot(lin, float3(0.2126, 0.7152, 0.0722)), 1e-5);
    float yOut = min(y0 * gain, 1.0);
    if (useCurve > 0.5) {
        float x = toSrgb1(yOut);
        yOut = toLinear1(min(curveAt(x), x));
    }
    float ratio = yOut / y0;
    if (gain <= 1.0) ratio = min(ratio, 1.0);
    float3 o = lin * ratio;
    // Pri zosvetlení sa farba neoreže po kanáloch (zmena odtieňa), celý pixel sa zníži na maximum
    float m = max(max(o.r, o.g), o.b);
    if (m > 1.0) o = o / m;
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
        // Mimo jasov, ktoré automatika v scéne mala, sa krivka nedá zmerať: predĺži sa rovnakým posunom v EV ako
        // na okraji nameraného rozsahu (plochá krivka by zdvihla čiernu na najtmavšiu hodnotu zo zámku)
        val step = 1f / (CURVE_POINTS - 1f)
        val first = (0 until CURVE_POINTS).firstOrNull { it * step >= from.first() }
        val last = (CURVE_POINTS - 1 downTo 0).firstOrNull { it * step <= from.last() }
        if (first != null && last != null && first <= last) {
            fun ratioAt(k: Int) = if (k == 0) 1f else toLinear(curve[k]) / toLinear(k * step)
            val low = ratioAt(first)
            for (k in 0 until first) curve[k] = toSrgb((toLinear(k * step) * low).coerceIn(0f, 1f))
            val high = ratioAt(last)
            for (k in last + 1 until CURVE_POINTS) curve[k] = toSrgb((toLinear(k * step) * high).coerceIn(0f, 1f))
        }
        for (k in 1 until CURVE_POINTS) if (curve[k] < curve[k - 1]) curve[k] = curve[k - 1]
        // Krivka iba stmavuje: zdvihnutá čierna alebo zosvetlené svetlá ničili farby a orezávali svetlá
        for (k in 0 until CURVE_POINTS) curve[k] = minOf(curve[k], k / (CURVE_POINTS - 1f))
        return curve
    }

    /** r² bodu (x, y) v obraze w × h: 0 v strede, 1 v rohu. */
    private fun radius2(x: Float, y: Float, w: Float, h: Float): Float {
        val dx = x - w / 2f
        val dy = y - h / 2f
        val r2 = (w / 2f) * (w / 2f) + (h / 2f) * (h / 2f)
        return if (r2 > 0f) (dx * dx + dy * dy) / r2 else 0f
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

    private fun isActive(ev: Float, curve: FloatArray?) = abs(ev) >= 0.05f || curve != null

    /** Každý pohľad potrebuje vlastný shader: hodnoty sa zapisujú do inštancie. */
    @Suppress("NewApi")
    private fun effect(ev: Float, curve: FloatArray?): RenderEffect {
        val shader = RuntimeShader(SHADER)
        shader.setFloatUniform("gain", 2.0.pow(ev.toDouble()).toFloat())
        shader.setFloatUniform("useCurve", if (curve != null) 1f else 0f)
        shader.setFloatUniform("curve", curve ?: FloatArray(CURVE_POINTS) { it / (CURVE_POINTS - 1f) })
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }

    private fun approximatePaint(ev: Float): Paint {
        val gain = 2.0.pow(ev / 2.2).toFloat()
        return Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(gain, gain, gain, 1f) }) }
    }

    /** Hľadáčik (TextureView): posun [ev] a tónová krivka [curve] (null = bez nej). */
    fun applyToView(view: TextureView, ev: Float, curve: FloatArray?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            view.setRenderEffect(if (isActive(ev, curve)) effect(ev, curve) else null)
        } else {
            view.setLayerPaint(if (abs(ev) >= 0.05f) approximatePaint(ev) else null)
        }
    }

    /**
     * Lupa (Compose): rovnaký prepočet ako hľadáčik. Lupa sa prekresľuje
     * každým snímkom, efekt sa preto pamätá a vytvára iba pri zmene. Na starších Androidoch sa lupa nemení.
     */
    @Composable
    fun Modifier.exposureSimulation(ev: Float, curve: FloatArray?): Modifier {
        if (!isActive(ev, curve) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
        val step = (ev * 50f).roundToInt()
        val composeEffect = remember(step, curve) { effect(step / 50f, curve).asComposeRenderEffect() }
        return this.graphicsLayer { renderEffect = composeEffect }
    }
}
