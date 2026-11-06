package com.example.ui.components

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
 * Simulácia expozície fotky v hľadáčiku aj v lupe: posun expozície v lineárnom svetle
 * (sRGB -> lineárne × 2^EV -> sRGB). Farby sa škálujú spolu (rovnaký pomer pre R, G, B) a pri stmavení pomer
 * nikdy neprekročí 1, takže tmavé pixely sa nezosilnia (inak by šum v modrom kanáli zafarbil čiernu) a nič sa
 * neoreže. Od Androidu 13 shaderom, na starších telefónoch približne násobením jasu.
 */
object ExposureSimulation {
    private const val SHADER = """
uniform shader content;
uniform float gain;
float toLinear1(float c) { return c <= 0.04045 ? c / 12.92 : pow((c + 0.055) / 1.055, 2.4); }
float toSrgb1(float l) { return l <= 0.0031308 ? l * 12.92 : 1.055 * pow(l, 1.0 / 2.4) - 0.055; }
half4 main(float2 p) {
    half4 c = content.eval(p);
    float3 lin = float3(toLinear1(c.r), toLinear1(c.g), toLinear1(c.b));
    float y0 = max(dot(lin, float3(0.2126, 0.7152, 0.0722)), 1e-5);
    float ratio = min(y0 * gain, 1.0) / y0;
    if (gain <= 1.0) ratio = min(ratio, 1.0);
    float3 o = lin * ratio;
    // Pri zosvetlení sa farba neoreže po kanáloch (zmena odtieňa), celý pixel sa zníži na maximum
    float m = max(max(o.r, o.g), o.b);
    if (m > 1.0) o = o / m;
    return half4(half(toSrgb1(o.r)), half(toSrgb1(o.g)), half(toSrgb1(o.b)), c.a);
}
"""

    /** Rozsah sily simulácie pre slider (1 = fyzikálne presne). */
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 3f

    /** Posun obrazu o odchýlku [evDiff]; pod nulou zosilnený o [scale] (telefón tmavý signál zobrazí svetlejší). */
    fun viewfinderEv(evDiff: Float, scale: Float): Float = if (evDiff < 0f) evDiff * scale else evDiff

    fun shiftEv(evDiff: Float, lens: CameraSensorInfo?): Float = viewfinderEv(evDiff, lens?.exposureSimScale ?: 1f)

    private fun isActive(ev: Float) = abs(ev) >= 0.05f

    /** Každý pohľad potrebuje vlastný shader: hodnoty sa zapisujú do inštancie. */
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

    /** Hľadáčik (TextureView): posun o [ev]. */
    fun applyToView(view: TextureView, ev: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            view.setRenderEffect(if (isActive(ev)) effect(ev) else null)
        } else {
            view.setLayerPaint(if (isActive(ev)) approximatePaint(ev) else null)
        }
    }

    /**
     * Lupa (Compose): rovnaký prepočet ako hľadáčik. Lupa sa prekresľuje každým snímkom, efekt sa preto pamätá
     * a vytvára iba pri zmene. Na starších Androidoch sa lupa nemení.
     */
    @Composable
    fun Modifier.exposureSimulation(ev: Float): Modifier {
        if (!isActive(ev) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
        val step = (ev * 50f).roundToInt()
        val composeEffect = remember(step) { effect(step / 50f).asComposeRenderEffect() }
        return this.graphicsLayer { renderEffect = composeEffect }
    }
}
