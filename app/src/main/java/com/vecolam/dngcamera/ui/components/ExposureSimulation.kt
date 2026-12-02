package com.vecolam.dngcamera.ui.components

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
import com.vecolam.dngcamera.model.CameraSensorInfo
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Simulation of the photo's exposure in the viewfinder and the loupe: exposure shift in linear light
 * (sRGB -> linear × 2^EV -> sRGB). Colors are scaled together (the same ratio for R, G, B) and when darkening the ratio
 * never exceeds 1, so dark pixels are not amplified (otherwise noise in the blue channel would tint the black) and nothing is
 * clipped. From Android 13 with a shader, on older phones approximately by multiplying brightness.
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
    // When brightening, the color is not clipped per channel (hue shift); the whole pixel is lowered to the maximum
    float m = max(max(o.r, o.g), o.b);
    if (m > 1.0) o = o / m;
    return half4(half(toSrgb1(o.r)), half(toSrgb1(o.g)), half(toSrgb1(o.b)), c.a);
}
"""

    /** Range of the simulation strength for the slider (1 = physically exact). */
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 3f

    /** Shifts the image by the deviation [evDiff]; below zero amplified by [scale] (the phone shows a dark signal brighter). */
    fun viewfinderEv(evDiff: Float, scale: Float): Float = if (evDiff < 0f) evDiff * scale else evDiff

    fun shiftEv(evDiff: Float, lens: CameraSensorInfo?): Float = viewfinderEv(evDiff, lens?.exposureSimScale ?: 1f)

    private fun isActive(ev: Float) = abs(ev) >= 0.05f

    /** Each view needs its own shader: values are written into the instance. */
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

    /** Viewfinder (TextureView): shift by [ev]. */
    fun applyToView(view: TextureView, ev: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            view.setRenderEffect(if (isActive(ev)) effect(ev) else null)
        } else {
            view.setLayerPaint(if (isActive(ev)) approximatePaint(ev) else null)
        }
    }

    /**
     * Loupe (Compose): the same conversion as the viewfinder. The loupe redraws every frame, so the effect is remembered
     * and created only when it changes. On older Androids the loupe is unchanged.
     */
    @Composable
    fun Modifier.exposureSimulation(ev: Float): Modifier {
        if (!isActive(ev) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
        val step = (ev * 50f).roundToInt()
        val composeEffect = remember(step) { effect(step / 50f).asComposeRenderEffect() }
        return this.graphicsLayer { renderEffect = composeEffect }
    }
}
