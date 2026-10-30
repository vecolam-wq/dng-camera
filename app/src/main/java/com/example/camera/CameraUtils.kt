package com.example.camera

import android.graphics.Rect
import android.hardware.camera2.params.MeteringRectangle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object CameraUtils {

    val STANDARD_ISO_VALUES = listOf(
        50, 64, 80, 100, 125, 160, 200, 250, 320, 400,
        500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200, 6400
    )

    val STANDARD_EXPOSURE_TIMES_NS = listOf(
        125_000L,       // 1/8000s
        250_000L,       // 1/4000s
        500_000L,       // 1/2000s
        1_000_000L,     // 1/1000s
        2_000_000L,     // 1/500s
        4_000_000L,     // 1/250s
        8_000_000L,     // 1/125s
        16_666_667L,    // 1/60s
        33_333_333L,    // 1/30s
        66_666_667L,    // 1/15s
        125_000_000L,   // 1/8s
        250_000_000L,   // 1/4s
        500_000_000L,   // 1/2s
        700_000_000L,   // 0.7s
        1_000_000_000L, // 1s
        2_000_000_000L, // 2s
        5_000_000_000L, // 5s
        10_000_000_000L,// 10s
        30_000_000_000L // 30s
    )

    /**
     * Prepočíta súradnice dotyku z obrazovky (View) na aktívnu maticu snímača (Active Array),
     * berúc do úvahy rotáciu snímača v portrétnom režime telefónu.
     */
    fun calculateMeteringRectangle(
        touchX: Float,
        touchY: Float,
        viewWidth: Int,
        viewHeight: Int,
        activeArray: Rect,
        sensorOrientation: Int
    ): MeteringRectangle {
        if (viewWidth <= 0 || viewHeight <= 0) {
            return MeteringRectangle(activeArray, MeteringRectangle.METERING_WEIGHT_MAX)
        }

        // Normalizované súradnice (0.0 .. 1.0)
        val normX = (touchX / viewWidth).coerceIn(0f, 1f)
        val normY = (touchY / viewHeight).coerceIn(0f, 1f)

        // Prepočet podľa natočenia snímača (portrét je typicky 90° na Android zariadeniach)
        val (sensorNormX, sensorNormY) = when (sensorOrientation) {
            90 -> Pair(normY, 1f - normX)
            180 -> Pair(1f - normX, 1f - normY)
            270 -> Pair(1f - normY, normX)
            else -> Pair(normX, normY)
        }

        val centerX = (activeArray.left + sensorNormX * activeArray.width()).toInt()
        val centerY = (activeArray.top + sensorNormY * activeArray.height()).toInt()

        // Veľkosť zaostrovacieho poľa (cca 10 % z rozmerov snímača)
        val boxHalfWidth = max(20, activeArray.width() / 12)
        val boxHalfHeight = max(20, activeArray.height() / 12)

        val left = max(activeArray.left, centerX - boxHalfWidth)
        val right = min(activeArray.right, centerX + boxHalfWidth)
        val top = max(activeArray.top, centerY - boxHalfHeight)
        val bottom = min(activeArray.bottom, centerY + boxHalfHeight)

        val rect = Rect(left, top, right, bottom)
        return MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX)
    }

    /**
     * Sformátuje expozičný čas v sekundách do fotografického formátu (napr. 1/250s, 1/30s, 0.7s, 2s alebo 10s).
     */
    /** Základný krok Focus bracketingu v dioptriách (teleobjektív má užšiu hĺbku ostrosti). */
    const val FOCUS_STEP_TELE_DPT = 0.10f
    const val FOCUS_STEP_DEFAULT_DPT = 0.30f

    /**
     * Tri vzdialenosti ostrenia pre Focus bracketing: bližšie, stred, ďalej (v dioptriách).
     * Bližšia je obmedzená najbližším ostrením objektívu, ďalšia nekonečnom (0 dpt).
     */
    fun focusBracketDistances(center: Float, step: Float, maxDiopters: Float): Triple<Float, Float, Float> {
        val c = center.coerceIn(0f, maxDiopters)
        return Triple((c + step).coerceAtMost(maxDiopters), c, (c - step).coerceAtLeast(0f))
    }

    fun formatExposureSeconds(nanoseconds: Long): String {
        if (nanoseconds <= 0) return "--"
        val seconds = nanoseconds / 1_000_000_000.0
        return when {
            seconds >= 1.0 -> {
                val roundSec = seconds.roundToInt()
                if (kotlin.math.abs(seconds - roundSec) < 0.05) {
                    "${roundSec}s"
                } else {
                    String.format(java.util.Locale.US, "%.1fs", seconds)
                }
            }
            seconds >= 0.5 -> {
                String.format(java.util.Locale.US, "%.1fs", seconds)
            }
            else -> {
                val fraction = (1.0 / seconds).roundToInt()
                "1/${fraction}s"
            }
        }
    }
}
