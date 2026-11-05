package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Kalibračný bod vzdialenosti: čo hlásil telefón a skutočná vzdialenosť, oboje v dioptriách. */
data class FocusCalPoint(val reportedDpt: Float, val realDpt: Float)

/** Jeden objektív v používateľskej zostave. Ukladá sa do preferencií, a tým aj do zálohy. */
data class LensEntry(
    val key: String,                // Stabilný kľúč, viažu sa naň limity a predvoľby
    val cameraId: String,           // Snímač
    val parentId: String? = null,   // Logická kamera, cez ktorú je snímač dostupný (null = otvára sa priamo)
    val label: String,
    val enabled: Boolean = true,
    val closeFocusCm: Int? = null,  // null = hodnota nahlásená snímačom
    val distanceCalibration: List<FocusCalPoint> = emptyList(),  // prázdne = údaje telefónu
    val exposureSimScale: Float? = null,      // Sila simulácie expozície v hľadáčiku; null = 1 (fyzikálne presne)
    val exposureSimOffsetEv: Float? = null,   // Posun náhľadu pri zámku oproti automatike; null = 0
    val exposureSimVignetteEv: Float? = null, // Stmavenie rohov pri zámku navyše (EV v rohu); null = 0
    val exposureSimCurve: List<Float>? = null, // Tónová krivka náhľadu (automatika -> zámok) z kalibrácie
    val exposureSimCalEv: Float? = null       // Odchýlka fotky od merania pri kalibrácii krivky
)

/** Údaje o snímači zistené skenovaním. */
data class SensorSpec(
    val id: String,
    val parentId: String? = null,
    val focalMm: Float,
    val equivalentMm: Float,
    val isFront: Boolean,
    val isLogical: Boolean,
    val isPublic: Boolean,
    val minFocusDpt: Float,
    val rawWidth: Int,
    val rawHeight: Int,
    val hasRealDistances: Boolean = true   // false = nekalibrované: hodnoty sú len poloha motorčeka
) {
    val hasRaw: Boolean get() = rawWidth > 0
    val hasFocus: Boolean get() = minFocusDpt > 0f
    /** AUTO: telefón môže sám prepnúť na iný objektív. */
    val switchesLenses: Boolean get() = isLogical
}

object LensConfig {
    /** Snímače v tomto rozsahu ohniska sa považujú za ten istý objektív (rovnaký snímač pod rôznymi ID). */
    private const val SAME_LENS_TOLERANCE = 0.12f
    private const val FULL_FRAME_DIAGONAL_MM = 43.27f

    /** Ohnisko prepočítané na kinofilm: umožní porovnať objektívy nezávisle od veľkosti snímača. */
    fun equivalentFocalMm(focalMm: Float, sensorWidthMm: Float, sensorHeightMm: Float): Float {
        val diagonal = kotlin.math.sqrt(sensorWidthMm * sensorWidthMm + sensorHeightMm * sensorHeightMm)
        return if (diagonal > 0f) focalMm * FULL_FRAME_DIAGONAL_MM / diagonal else focalMm
    }

    private fun sameLens(a: Float, b: Float): Boolean =
        a > 0f && b > 0f && abs(a - b) / maxOf(a, b) <= SAME_LENS_TOLERANCE

    fun labelForRatio(ratio: Float): String = when {
        ratio < 0.8f -> "UW"
        ratio < 1.3f -> "1x"
        else -> "${ratio.roundToInt()}x"
    }

    /** Kľúč v tvare, aký používali staršie verzie, aby limity a predvoľby ostali platné. */
    fun keyFor(id: String, label: String, isFront: Boolean): String = when {
        isFront -> "cam_${id}_selfie"
        label == "UW" -> "cam_${id}_uw"
        label == "1x" -> "cam_${id}_wide_1x"
        else -> "cam_${id}_tele_$label"
    }

    /** Čím menšie číslo, tým lepší kandidát: priamy verejný snímač, skrytý priamy, stream cez logickú, logická. */
    private fun preference(s: SensorSpec): Int = when {
        s.isPublic && !s.isLogical -> 0
        s.parentId == null && !s.isLogical -> 1
        s.parentId != null -> 2
        else -> 3
    }

    /**
     * Navrhne zostavu objektívov bez znalosti značky: zgrupuje snímače podľa ohniska a z každej skupiny
     * vyberie najlepší. Hlavný objektív je prvá verejná zadná kamera (konvencia Androidu).
     */
    fun autoAssign(sensors: List<SensorSpec>, hiddenKeys: Set<String> = emptySet()): List<LensEntry> {
        val usable = sensors.filter { it.hasRaw }
        val back = usable.filter { !it.isFront }
        val main = back.firstOrNull { it.isPublic } ?: back.firstOrNull()
        // Pri nekalibrovaných snímačoch dioptrie nie sú vzdialenosť, nedajú sa medzi objektívmi porovnávať
        val bestFocusDpt = back.filter { it.hasRealDistances }.maxOfOrNull { it.minFocusDpt } ?: 0f
        val entries = mutableListOf<LensEntry>()

        if (main != null) {
            val mainEq = main.equivalentMm
            val groups = mutableListOf<MutableList<SensorSpec>>()
            for (s in back.sortedBy { it.equivalentMm }) {
                val group = groups.lastOrNull()?.takeIf { sameLens(it.first().equivalentMm, s.equivalentMm) }
                if (group != null) group.add(s) else groups.add(mutableListOf(s))
            }
            for (group in groups) {
                val chosen = if (group.any { it.id == main.id }) main else group.minBy { preference(it) }
                val label = labelForRatio(chosen.equivalentMm / mainEq)
                entries.add(entryFor(chosen, label, hiddenKeys, bestFocusDpt))
            }
        }

        val front = usable.filter { it.isFront }.let { list -> list.firstOrNull { it.isPublic } ?: list.firstOrNull() }
        if (front != null) entries.add(entryFor(front, "Selfie", hiddenKeys, front.minFocusDpt))
        return entries
    }

    private fun entryFor(s: SensorSpec, label: String, hiddenKeys: Set<String>, bestFocusDpt: Float): LensEntry {
        val key = keyFor(s.id, label, s.isFront)
        // Snímače hlásia najbližšie ostrenie často opatrne (tele 40 cm, hoci doostrí bližšie),
        // preto sa predvolene použije najbližšia hodnota, akú hlási telefón na zadných snímačoch.
        val closeFocus = if (s.hasFocus && s.hasRealDistances && s.minFocusDpt < bestFocusDpt) {
            (100f / bestFocusDpt).roundToInt()
        } else {
            null
        }
        return LensEntry(key, s.id, s.parentId, label, enabled = key !in hiddenKeys, closeFocusCm = closeFocus)
    }

    /** Najbližšie ostrenie v dioptriách: vlastná hodnota má prednosť pred údajom snímača. */
    fun closeFocusDiopters(closeFocusCm: Int?, sensorMinDpt: Float): Float =
        if (closeFocusCm != null && closeFocusCm > 0) 100f / closeFocusCm else sensorMinDpt

    /**
     * Hodnota telefónu prepočítaná na skutočnú vzdialenosť (dpt). Za najvzdialenejším bodom smeruje prepočet
     * k nekonečnu telefónu (0 = 0): predĺžiť blízky úsek až po nekonečno by v diaľke dalo nezmysly.
     * Bližšie než najbližší bod pokračuje krajný úsek.
     */
    fun calibratedDiopters(points: List<FocusCalPoint>, reportedDpt: Float): Float =
        interpolate(withInfinity(points).map { it.reportedDpt to it.realDpt }, reportedDpt)

    /** Opačný prepočet: skutočná vzdialenosť (dpt) na hodnotu, ktorú treba poslať telefónu. */
    fun reportedDiopters(points: List<FocusCalPoint>, realDpt: Float): Float =
        interpolate(withInfinity(points).map { it.realDpt to it.reportedDpt }, realDpt)

    private fun withInfinity(points: List<FocusCalPoint>): List<FocusCalPoint> =
        if (points.isEmpty() || points.any { it.realDpt <= 0f || it.reportedDpt <= 0f }) points
        else points + FocusCalPoint(reportedDpt = 0f, realDpt = 0f)

    /** Bližšia skutočná vzdialenosť musí dať vyššiu hodnotu telefónu, inak body nepatria k sebe. */
    fun isCalibrationConsistent(points: List<FocusCalPoint>): Boolean =
        points.sortedBy { it.realDpt }.zipWithNext().all { (a, b) -> b.realDpt > a.realDpt && b.reportedDpt > a.reportedDpt }

    private fun interpolate(pairs: List<Pair<Float, Float>>, x: Float): Float {
        if (pairs.isEmpty()) return x
        val sorted = pairs.sortedBy { it.first }
        if (sorted.size == 1) {
            val (px, py) = sorted[0]
            return if (px > 0f) (x * py / px).coerceAtLeast(0f) else x
        }
        val i = sorted.indexOfLast { it.first <= x }.coerceIn(0, sorted.size - 2)
        val (x0, y0) = sorted[i]
        val (x1, y1) = sorted[i + 1]
        val y = if (x1 - x0 > 1e-6f) y0 + (x - x0) * (y1 - y0) / (x1 - x0) else y0
        return y.coerceAtLeast(0f)
    }

    fun describe(s: SensorSpec): String =
        String.format(Locale.US, "%.1f mm · RAW %dx%d", s.focalMm, s.rawWidth, s.rawHeight)

    fun toJson(entries: List<LensEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            val obj = JSONObject()
                .put("key", e.key)
                .put("cameraId", e.cameraId)
                .put("label", e.label)
                .put("enabled", e.enabled)
            e.parentId?.let { obj.put("parentId", it) }
            e.closeFocusCm?.let { obj.put("closeFocusCm", it) }
            if (e.distanceCalibration.isNotEmpty()) {
                val points = JSONArray()
                e.distanceCalibration.forEach {
                    points.put(JSONObject().put("reportedDpt", it.reportedDpt.toDouble()).put("realDpt", it.realDpt.toDouble()))
                }
                obj.put("distanceCalibration", points)
            }
            e.exposureSimScale?.let { obj.put("exposureSimScale", it.toDouble()) }
            e.exposureSimOffsetEv?.let { obj.put("exposureSimOffsetEv", it.toDouble()) }
            e.exposureSimVignetteEv?.let { obj.put("exposureSimVignetteEv", it.toDouble()) }
            e.exposureSimCurve?.let { curve -> obj.put("exposureSimCurve", JSONArray().apply { curve.forEach { put(it.toDouble()) } }) }
            e.exposureSimCalEv?.let { obj.put("exposureSimCalEv", it.toDouble()) }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun fromJson(json: String): List<LensEntry> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LensEntry(
                key = o.getString("key"),
                cameraId = o.getString("cameraId"),
                parentId = if (o.has("parentId")) o.getString("parentId") else null,
                label = o.getString("label"),
                enabled = o.optBoolean("enabled", true),
                closeFocusCm = if (o.has("closeFocusCm")) o.getInt("closeFocusCm") else null,
                distanceCalibration = o.optJSONArray("distanceCalibration")?.let { points ->
                    (0 until points.length()).map { j ->
                        val p = points.getJSONObject(j)
                        FocusCalPoint(p.getDouble("reportedDpt").toFloat(), p.getDouble("realDpt").toFloat())
                    }
                } ?: emptyList(),
                exposureSimScale = if (o.has("exposureSimScale")) o.getDouble("exposureSimScale").toFloat() else null,
                exposureSimOffsetEv = if (o.has("exposureSimOffsetEv")) o.getDouble("exposureSimOffsetEv").toFloat() else null,
                exposureSimVignetteEv = if (o.has("exposureSimVignetteEv")) o.getDouble("exposureSimVignetteEv").toFloat() else null,
                exposureSimCurve = o.optJSONArray("exposureSimCurve")?.let { arr -> (0 until arr.length()).map { arr.getDouble(it).toFloat() } },
                exposureSimCalEv = if (o.has("exposureSimCalEv")) o.getDouble("exposureSimCalEv").toFloat() else null
            )
        }
    }
}
