package com.example.camera

import android.graphics.Rect
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.params.MeteringRectangle
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object CameraUtils {

    val STANDARD_ISO_VALUES = listOf(
        50, 64, 80, 100, 125, 160, 200, 250, 320, 400,
        500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200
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
    /** Časy po tretinách clony od 1/1000 s po 1 s, na zaokrúhlenie bezpečného času z ruky. */
    private val THIRD_STOP_TIMES_NS: List<Long> =
        listOf(1000, 800, 640, 500, 400, 320, 250, 200, 160, 125, 100, 80, 60, 50, 40, 30, 25, 20, 15, 13, 10, 8, 6, 5, 4, 3)
            .map { 1_000_000_000L / it } + listOf(400_000_000L, 500_000_000L, 600_000_000L, 800_000_000L, 1_000_000_000L)

    /**
     * Najdlhší čas, ktorý sa dá bezpečne udržať v ruke: pravidlo 1/ohnisko (prepočítané na kinofilm),
     * s optickou stabilizáciou o 1,5 EV dlhší, bez nej o 0,5 EV (telefón sa drží ľahšie než ťažký fotoaparát).
     * Tolerancia posúva čas po pol EV (záporná = prísnejšie). Výsledok je zaokrúhlený na bežný čas.
     */
    fun safeHandheldNs(equivalentMm: Float, hasOis: Boolean, toleranceHalfStops: Int = 0): Long {
        if (equivalentMm <= 0f) return 0L
        val stops = (if (hasOis) 1.5 else 0.5) + toleranceHalfStops / 2.0
        val ns = Math.pow(2.0, stops) / equivalentMm * 1e9
        return THIRD_STOP_TIMES_NS.minBy { abs(ln(it.toDouble()) - ln(ns)) }
    }

    /** Najvyššie ISO v celej aplikácii: v automatike, ručne, v sériách aj v náhľade. Vyššie ISO snímača sa nepoužije. */
    const val MAX_ISO = 3200

    /** Strop ISO v automatike, platí aj bez nastaveného limitu. */
    const val AUTO_ISO_CEILING = MAX_ISO

    fun autoIsoLimit(userLimit: Int, sensorMaxIso: Int): Int {
        val limit = if (userLimit > 0) minOf(userLimit, AUTO_ISO_CEILING) else AUTO_ISO_CEILING
        return minOf(limit, sensorMaxIso)
    }

    /** Hranica ISO platí, kým sú ISO aj čas automatické, teda aj po zámku expozície v Auto. */
    fun isLowLightShortcutNeeded(
        isEnabled: Boolean,
        evDiff: Double,
        evThreshold: Float,
        iso: Int?,
        isoThreshold: Int,
        isManualExposure: Boolean
    ): Boolean {
        if (!isEnabled) return false
        return evDiff <= evThreshold.toDouble() || (!isManualExposure && (iso ?: 0) >= isoThreshold)
    }

    /**
     * Vzdialenosť ostrenia: pod 10 cm v mm (tam sa ostrí pomaly a jemne), inak cm a m.
     * Odhad výrobcu má znak ~, nekalibrovaný snímač ≈ (len orientačný údaj).
     */
    fun formatFocusDistance(diopters: Float, calibration: Int): String {
        if (diopters <= 0.05f) return "∞"
        val meters = 1f / diopters
        val text = when {
            meters < 0.1f -> "${(meters * 1000).roundToInt()} mm"
            meters < 1f -> "${(meters * 100).roundToInt()} cm"
            else -> String.format(java.util.Locale.US, "%.2f m", meters)
        }
        val prefix = when (calibration) {
            CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED -> ""
            CameraMetadata.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE -> "~"
            else -> "≈"
        }
        return prefix + text
    }

    /** Polovica ostriaceho poľa ako zlomok snímača: ťuknutie cca 8 % záberu, lupa cca 3 % (jej stred). */
    const val TAP_AF_DIVISOR = 24
    const val LOUPE_AF_DIVISOR = 64

    fun calculateMeteringRectangle(
        touchX: Float,
        touchY: Float,
        viewWidth: Int,
        viewHeight: Int,
        activeArray: Rect,
        sensorOrientation: Int,
        displayRotationDegrees: Int = 0,
        isFrontFacing: Boolean = false,
        halfSizeDivisor: Int = TAP_AF_DIVISOR
    ): MeteringRectangle {
        if (viewWidth <= 0 || viewHeight <= 0) {
            return MeteringRectangle(activeArray, MeteringRectangle.METERING_WEIGHT_MAX)
        }

        // Normalizované súradnice (0.0 .. 1.0)
        val normX = (touchX / viewWidth).coerceIn(0f, 1f)
        val normY = (touchY / viewHeight).coerceIn(0f, 1f)

        // Otočenie snímača voči obrazu na displeji (závisí aj od toho, ako držíš telefón)
        val relativeRotation = if (isFrontFacing) {
            (sensorOrientation + displayRotationDegrees) % 360
        } else {
            (sensorOrientation - displayRotationDegrees + 360) % 360
        }
        val (sensorNormX, sensorNormY) = when (relativeRotation) {
            90 -> Pair(normY, 1f - normX)
            180 -> Pair(1f - normX, 1f - normY)
            270 -> Pair(1f - normY, normX)
            else -> Pair(normX, normY)
        }

        val centerX = (activeArray.left + sensorNormX * activeArray.width()).toInt()
        val centerY = (activeArray.top + sensorNormY * activeArray.height()).toInt()

        val boxHalfWidth = max(20, activeArray.width() / halfSizeDivisor)
        val boxHalfHeight = max(20, activeArray.height() / halfSizeDivisor)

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
    /** Krok krúžku 1:1: dioptrie na 30° otočenia pri širokom objektíve a blízkom ostrení. */
    const val MANUAL_FOCUS_STEP_DPT = 0.18f
    private const val MANUAL_FOCUS_REF_MM = 24f
    private const val MANUAL_FOCUS_FAR_DPT = 0.5f
    private const val MANUAL_FOCUS_FAR_MIN_SCALE = 0.3f

    /**
     * Zjemnenie krúžku: dlhé ohnisko má užšiu hĺbku ostrosti a v diaľke (za 2 m) by krok
     * preskočil celý rozsah po nekonečno príliš rýchlo.
     */
    fun manualFocusStepScale(equivalentMm: Float, currentDiopters: Float): Float {
        val lens = sqrt(MANUAL_FOCUS_REF_MM / equivalentMm.coerceAtLeast(1f)).coerceIn(0.5f, 1f)
        val far = (MANUAL_FOCUS_FAR_MIN_SCALE + (1f - MANUAL_FOCUS_FAR_MIN_SCALE) * currentDiopters / MANUAL_FOCUS_FAR_DPT)
            .coerceIn(MANUAL_FOCUS_FAR_MIN_SCALE, 1f)
        return lens * far
    }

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
