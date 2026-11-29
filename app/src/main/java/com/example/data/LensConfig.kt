package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Kalibračný bod vzdialenosti: čo hlásil telefón a skutočná vzdialenosť, oboje v dioptriách. [slot] je trvalé
 * číslo bodu (index v DISTANCE_CALIBRATION_TARGETS_CM: 0 = najbližšie ostrenie), aby sa dal prekalibrovať sám.
 */
data class FocusCalPoint(val reportedDpt: Float, val realDpt: Float, val slot: Int = -1)

/** Počet bodov kalibrácie vzdialeností a predvolené vzdialenosti bodov 2 až 4 (bod 1 je najbližšie ostrenie). */
const val DISTANCE_CALIBRATION_SLOTS = 4
private val SLOT_DEFAULT_CM = listOf(30f, 100f, 500f)

/** Jeden objektív v používateľskej zostave. Ukladá sa do preferencií, a tým aj do zálohy. */
data class LensEntry(
    val key: String,                // Stabilný kľúč, viažu sa naň limity a predvoľby
    val cameraId: String,           // Snímač
    val parentId: String? = null,   // Logická kamera, cez ktorú je snímač dostupný (null = otvára sa priamo)
    val label: String,
    val enabled: Boolean = true,
    val closeFocusCm: Int? = null,  // null = hodnota nahlásená snímačom
    val distanceCalibration: List<FocusCalPoint> = emptyList(),  // prázdne = údaje telefónu
    val exposureSimScale: Float? = null       // Sila simulácie expozície v hľadáčiku; null = 1 (fyzikálne presne)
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
        // Názvy (UW, 1x, 3x) podľa hlavného fotoaparátu telefónu, aj keď ten RAW nedáva: inak by sa jediný
        // objektív s RAW (napr. ultraširoký) volal 1x
        val phoneMain = sensors.filter { !it.isFront }.let { all -> all.firstOrNull { it.isPublic } ?: all.firstOrNull() }
        // Pri nekalibrovaných snímačoch dioptrie nie sú vzdialenosť, nedajú sa medzi objektívmi porovnávať
        val bestFocusDpt = back.filter { it.hasRealDistances }.maxOfOrNull { it.minFocusDpt } ?: 0f
        val entries = mutableListOf<LensEntry>()

        if (main != null) {
            val mainEq = phoneMain?.equivalentMm?.takeIf { it > 0f } ?: main.equivalentMm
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
                    points.put(
                        JSONObject().put("reportedDpt", it.reportedDpt.toDouble()).put("realDpt", it.realDpt.toDouble()).put("slot", it.slot)
                    )
                }
                obj.put("distanceCalibration", points)
            }
            e.exposureSimScale?.let { obj.put("exposureSimScale", it.toDouble()) }
            arr.put(obj)
        }
        return arr.toString()
    }

    /**
     * Staré kalibrácie čísla bodov nemali (preskočené body sa neuložili). Body zoradené od najbližšieho dostanú
     * rastúce čísla tak, aby čo najlepšie sedeli na predvolené vzdialenosti (bod 1 na najbližšie ostrenie).
     */
    fun assignSlots(points: List<FocusCalPoint>, closeFocusCm: Int?): List<FocusCalPoint> {
        if (points.isEmpty() || points.all { it.slot in 0 until DISTANCE_CALIBRATION_SLOTS }) return points
        val sorted = points.sortedByDescending { it.realDpt }
        if (sorted.size > DISTANCE_CALIBRATION_SLOTS) return sorted.mapIndexed { i, p -> p.copy(slot = i) }
        fun cost(p: FocusCalPoint, slot: Int): Float {
            val cm = if (p.realDpt > 0f) 100f / p.realDpt else 10_000f
            val wanted = if (slot == 0) (closeFocusCm ?: 10).toFloat() else SLOT_DEFAULT_CM[slot - 1]
            return abs(kotlin.math.ln(cm / wanted))
        }
        // Všetky rastúce priradenia (najviac 4 body do 4 čísel) a z nich to s najmenšou odchýlkou
        var best: List<Int> = sorted.indices.toList()
        var bestCost = Float.MAX_VALUE
        fun search(i: Int, from: Int, chosen: List<Int>, total: Float) {
            if (i == sorted.size) {
                if (total < bestCost) { bestCost = total; best = chosen }
                return
            }
            for (slot in from..(DISTANCE_CALIBRATION_SLOTS - (sorted.size - i))) {
                search(i + 1, slot + 1, chosen + slot, total + cost(sorted[i], slot))
            }
        }
        search(0, 0, emptyList(), 0f)
        return sorted.mapIndexed { i, p -> p.copy(slot = best[i]) }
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
                distanceCalibration = assignSlots(
                    o.optJSONArray("distanceCalibration")?.let { points ->
                        (0 until points.length()).map { j ->
                            val p = points.getJSONObject(j)
                            FocusCalPoint(p.getDouble("reportedDpt").toFloat(), p.getDouble("realDpt").toFloat(), p.optInt("slot", -1))
                        }
                    } ?: emptyList(),
                    if (o.has("closeFocusCm")) o.getInt("closeFocusCm") else null
                ),
                exposureSimScale = if (o.has("exposureSimScale")) o.getDouble("exposureSimScale").toFloat() else null,
            )
        }
    }
}
