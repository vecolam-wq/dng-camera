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
import kotlin.math.abs
import kotlin.math.min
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

    /**
     * Pri ručných hodnotách (zámok) telefón náhľad nezosvetľuje ako v automatike a stiahne stredné tóny a tiene viac,
     * takže skutočná fotka pôsobí tmavšie, než hovorí samotná odchýlka. Zmerané na S23 zhodou stredných tónov
     * (kvantily 25/50/75 % jasu) náhľadu so simuláciou a pri zámku: 0 EV -> −0,5, −3,2 EV -> −5,4, −4,3 EV -> −6,9.
     * Sedí posun 1,5 × odchýlka − 0,5 EV; −0,5 sa pridáva postupne v prvom EV, aby obraz neskočil.
     * Pre preexpozíciu meranie nie je, posun ostáva rovný odchýlke.
     */
    private const val UNDEREXPOSURE_SCALE = 1.5f
    private const val MANUAL_PREVIEW_OFFSET_EV = 0.5f

    /** O koľko EV posunúť obraz, aby zodpovedal fotke s odchýlkou [evDiff] od merania. */
    fun viewfinderEv(evDiff: Float): Float =
        if (evDiff < 0f) evDiff * UNDEREXPOSURE_SCALE - MANUAL_PREVIEW_OFFSET_EV * min(1f, -evDiff) else evDiff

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
